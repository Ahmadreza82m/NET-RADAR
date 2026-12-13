// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.models

import net.measurementlab.ndt7.android.NDTTest

data class CallbackRegistry(
    val speedtestProgressCbk: (ClientResponse) -> Unit,
    val measurementProgressCbk: (Measurement) -> Unit,
    val onFinishedCbk: (ClientResponse?, Throwable?, NDTTest.TestType) -> Unit
)
