// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android

import com.google.gson.Gson
import net.measurementlab.ndt7.android.models.CallbackRegistry
import net.measurementlab.ndt7.android.models.HostnameResponse
import net.measurementlab.ndt7.android.models.NdtUrls
import net.measurementlab.ndt7.android.models.NdtResult
import net.measurementlab.ndt7.android.utils.HttpClientFactory
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

abstract class NDTTest(private val httpClient: OkHttpClient = HttpClientFactory.createHttpClient()) : DataPublisher {
    private val runLock = Semaphore(1)
    private val activeRunRelease = AtomicReference<AtomicBoolean?>(null)
    @Volatile private var downloader: Downloader? = null
    @Volatile private var uploader: Uploader? = null
    @Volatile private var executor: ExecutorService? = null
    @Volatile private var locateCall: Call? = null
    @Volatile private var activeTransferFinished: ((net.measurementlab.ndt7.android.models.ClientResponse?, Throwable?, TestType) -> Unit)? = null

    open fun onServerSelected(result: NdtResult) {}

    fun startTest(testType: TestType) {
        if (!runLock.tryAcquire()) {
            onFinished(null, IllegalStateException("A test is already running."), testType)
            return
        }

        // Each run owns its release token. Late callbacks from a cancelled run
        // cannot release the semaphore belonging to a newer run.
        val released = AtomicBoolean(false)
        activeRunRelease.set(released)
        activeTransferFinished = null
        downloader = null
        uploader = null
        locateCall = null
        val runExecutor = Executors.newSingleThreadExecutor()
        executor = runExecutor
        val transferLock = Semaphore(1)
        val locate = try {
            getHostname()
        } catch (e: Exception) {
            try {
                onFinished(null, e, testType)
            } finally {
                runExecutor.shutdownNow()
                releaseRunLock(released)
            }
            return
        }
        locateCall = locate

        try {
            locate.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (released.get()) return
                try {
                    onFinished(null, error, testType)
                } finally {
                    runExecutor.shutdownNow()
                    releaseRunLock(released)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    if (released.get()) return
                    if (response.code == 204) error("M-Lab reports that no test server is currently available.")
                    if (!response.isSuccessful) error("M-Lab Locate returned HTTP ${response.code}")
                    val json = response.body?.string() ?: error("M-Lab Locate returned an empty response.")
                    val results = Gson().fromJson(json, HostnameResponse::class.java).results.orEmpty()
                    val chosen = results.firstOrNull {
                        it.urls.downloadWss.isNotBlank() && it.urls.uploadWss.isNotBlank()
                    } ?: error("No NDT7 server is currently available.")
                    onServerSelected(chosen)
                    selectTestType(testType, chosen.urls, transferLock, runExecutor, released)
                } catch (e: Exception) {
                    try {
                        onFinished(null, e, testType)
                    } finally {
                        runExecutor.shutdownNow()
                        releaseRunLock(released)
                    }
                } finally {
                    response.close()
                }
            }
            })
        } catch (e: Exception) {
            try {
                onFinished(null, e, testType)
            } finally {
                runExecutor.shutdownNow()
                releaseRunLock(released)
            }
        }
    }

    fun stopTest() {
        locateCall?.cancel()
        downloader?.cancel()
        uploader?.cancel()
        executor?.shutdownNow()
        activeRunRelease.get()?.let(::releaseRunLock)
    }

    private fun releaseRunLock(token: AtomicBoolean) {
        if (token.compareAndSet(false, true)) {
            runLock.release()
            activeRunRelease.compareAndSet(token, null)
        }
    }

    private fun selectTestType(
        testType: TestType,
        urls: NdtUrls,
        transferLock: Semaphore,
        runExecutor: ExecutorService,
        released: AtomicBoolean
    ) {
        val expectedTransfers = if (testType == TestType.DOWNLOAD_AND_UPLOAD) 2 else 1
        val finishedTransfers = AtomicInteger(0)
        activeTransferFinished = { response, error, completedType ->
            try {
                onFinished(response, error, completedType)
            } finally {
                if (completedType != TestType.DOWNLOAD_AND_UPLOAD &&
                    finishedTransfers.incrementAndGet() >= expectedTransfers
                ) {
                    releaseRunLock(released)
                }
            }
        }

        fun submitTransfer(block: () -> Unit) {
            runExecutor.submit {
                try {
                    block()
                } catch (e: Exception) {
                    try {
                        onFinished(
                            null,
                            e,
                            if (testType == TestType.DOWNLOAD_AND_UPLOAD) TestType.DOWNLOAD_AND_UPLOAD else testType
                        )
                    } finally {
                        downloader?.cancel()
                        uploader?.cancel()
                        runExecutor.shutdownNow()
                        releaseRunLock(released)
                    }
                }
            }
        }

        when (testType) {
            TestType.DOWNLOAD -> submitTransfer { startDownload(urls.downloadWss, runExecutor, transferLock) }
            TestType.UPLOAD -> submitTransfer { startUpload(urls.uploadWss, runExecutor, transferLock) }
            TestType.DOWNLOAD_AND_UPLOAD -> {
                submitTransfer { startDownload(urls.downloadWss, runExecutor, transferLock) }
                submitTransfer { startUpload(urls.uploadWss, runExecutor, transferLock) }
            }
        }
        runExecutor.shutdown()
        val completed = runExecutor.awaitTermination(45, TimeUnit.SECONDS)
        if (!completed) {
            downloader?.cancel()
            uploader?.cancel()
            runExecutor.shutdownNow()
            try {
                onFinished(
                    null,
                    TimeoutException("NDT7 transfer did not finish within 45 seconds."),
                    if (testType == TestType.DOWNLOAD_AND_UPLOAD) TestType.DOWNLOAD_AND_UPLOAD else testType
                )
            } finally {
                releaseRunLock(released)
            }
        }
    }

    private fun startDownload(url: String, service: ExecutorService, lock: Semaphore) {
        if (!lock.tryAcquire(20, TimeUnit.SECONDS)) error("Timed out waiting to start download.")
        val registry = CallbackRegistry(this::onDownloadProgress, this::onMeasurementDownloadProgress, activeTransferFinished ?: this::onFinished)
        val separator = if (url.contains("?")) "&" else "?"
        val cappedUrl = url + separator + "early_exit=250"
        downloader = Downloader(registry, service, lock).also { it.beginDownload(cappedUrl, httpClient) }
    }

    private fun startUpload(url: String, service: ExecutorService, lock: Semaphore) {
        if (!lock.tryAcquire(20, TimeUnit.SECONDS)) error("Timed out waiting to start upload.")
        val registry = CallbackRegistry(this::onUploadProgress, this::onMeasurementUploadProgress, activeTransferFinished ?: this::onFinished)
        uploader = Uploader(registry, service, lock)
        uploader?.beginUpload(url, httpClient)
    }

    private fun getHostname(): Call {
        val url = "https://locate.measurementlab.net/v2/nearest/ndt/ndt7?client_name=NETRADAR&client_version=1.0.0"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NETRADAR/1.0.0 (Android; M-Lab NDT7)")
            .get()
            .build()
        return httpClient.newCall(request)
    }

    enum class TestType(val value: String) {
        UPLOAD("upload"),
        DOWNLOAD("download"),
        DOWNLOAD_AND_UPLOAD("download_and_upload")
    }
}
