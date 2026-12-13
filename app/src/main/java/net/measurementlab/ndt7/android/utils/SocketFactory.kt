// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.utils

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener

internal object SocketFactory {
    fun establishSocketConnection(url: String, client: OkHttpClient?, listener: WebSocketListener): WebSocket {
        val request = Request.Builder()
            .url(url)
            .addHeader("Sec-WebSocket-Protocol", "net.measurementlab.ndt.v7")
            .addHeader("User-Agent", "NETRADAR/1.0.0 (Android; M-Lab NDT7)")
            .build()
        return requireNotNull(client).newWebSocket(request, listener)
    }
}
