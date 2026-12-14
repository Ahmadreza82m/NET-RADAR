package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectivityEventClassifierTest {
    @Test fun detectsNetworkConnectionAndDisconnection() {
        assertEquals(
            NetworkEventType.CONNECTED,
            detectConnectivityEvent(NetworkSnapshot(), NetworkSnapshot(connected = true, kind = LinkKind.WIFI))
        )
        assertEquals(
            NetworkEventType.DISCONNECTED,
            detectConnectivityEvent(
                NetworkSnapshot(connected = true, validated = true, kind = LinkKind.WIFI),
                NetworkSnapshot()
            )
        )
    }

    @Test fun detectsInternetValidationChangesSeparatelyFromLinkChanges() {
        val connectedButUnvalidated = NetworkSnapshot(connected = true, kind = LinkKind.WIFI)
        val validated = connectedButUnvalidated.copy(validated = true)
        assertEquals(NetworkEventType.INTERNET_RESTORED, detectConnectivityEvent(connectedButUnvalidated, validated))
        assertEquals(NetworkEventType.INTERNET_LOST, detectConnectivityEvent(validated, connectedButUnvalidated))
    }

    @Test fun detectsTransportChangesWithoutInventingConnectivityTransitions() {
        val wifi = NetworkSnapshot(connected = true, validated = true, kind = LinkKind.WIFI)
        val cellular = wifi.copy(kind = LinkKind.CELLULAR, label = "داده همراه")
        assertEquals(NetworkEventType.NETWORK_CHANGED, detectConnectivityEvent(wifi, cellular))
        assertNull(detectConnectivityEvent(wifi, wifi))
    }

    @Test fun prioritizesLinkTransitionsWhenSeveralFieldsChangeTogether() {
        val offline = NetworkSnapshot()
        val online = NetworkSnapshot(connected = true, validated = true, kind = LinkKind.WIFI)
        assertEquals(NetworkEventType.CONNECTED, detectConnectivityEvent(offline, online))
        assertEquals(NetworkEventType.DISCONNECTED, detectConnectivityEvent(online, offline))
    }
}
