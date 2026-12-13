// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.models

import com.google.gson.annotations.SerializedName

data class HostnameResponse(@SerializedName("results") val results: List<NdtResult>?)
data class NdtResult(
    @SerializedName("location") val location: NdtLocation?,
    @SerializedName("machine") val machine: String?,
    @SerializedName("urls") val urls: NdtUrls
)
data class NdtLocation(
    @SerializedName("city") val city: String?,
    @SerializedName("country") val country: String?
)
data class NdtUrls(
    @SerializedName("wss:///ndt/v7/download") val downloadWss: String,
    @SerializedName("wss:///ndt/v7/upload") val uploadWss: String
)
