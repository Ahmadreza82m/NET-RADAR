// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.models

import com.google.gson.annotations.SerializedName

data class Measurement(@SerializedName("TCPInfo") val tcpInfo: TcpInfo?)
data class TcpInfo(
    @SerializedName("RTT") val rtt: Long?,
    @SerializedName("MinRTT") val minRtt: Long?
)
