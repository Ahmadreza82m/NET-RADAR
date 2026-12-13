// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.models

import com.google.gson.annotations.SerializedName

data class ClientResponse(
    @SerializedName("AppInfo") val appInfo: ClientAppInfo,
    @SerializedName("Origin") val origin: String = "client",
    @SerializedName("Test") val test: String
)

data class ClientAppInfo(
    @SerializedName("ElapsedTime") val elapsedTime: Long,
    @SerializedName("NumBytes") val numBytes: Double
)
