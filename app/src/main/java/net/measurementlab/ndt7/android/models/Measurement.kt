// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.models

import com.google.gson.annotations.SerializedName

data class Measurement(
    @SerializedName("AppInfo") val appInfo: AppInfo?,
    @SerializedName("Origin") val origin: String?,
    @SerializedName("Test") val test: String?,
    @SerializedName("TCPInfo") val tcpInfo: TcpInfo?
)

data class AppInfo(
    @SerializedName("ElapsedTime") val elapsedTime: Long?,
    @SerializedName("NumBytes") val numBytes: Long?
)

data class TcpInfo(
    @SerializedName("BytesReceived") val bytesReceived: Long?,
    @SerializedName("BytesSent") val bytesSent: Long?,
    @SerializedName("BytesRetrans") val bytesRetrans: Long?,
    @SerializedName("ElapsedTime") val elapsedTime: Long?,
    @SerializedName("RTT") val rtt: Long?,
    @SerializedName("MinRTT") val minRtt: Long?
)
