package com.netradar.app

import com.netradar.app.data.LinkKind
import com.netradar.app.data.NetworkSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkSnapshotTest {
    @Test fun defaultSnapshotIsOffline() {
        val state = NetworkSnapshot()
        assertFalse(state.connected)
        assertFalse(state.validated)
        assertEquals(LinkKind.OFFLINE, state.kind)
    }
}
