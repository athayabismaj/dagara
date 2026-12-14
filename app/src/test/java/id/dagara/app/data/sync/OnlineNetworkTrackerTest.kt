package id.dagara.app.data.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineNetworkTrackerTest {

    @Test
    fun airplaneMode_losingEveryNetworkGoesOffline_evenIfLostArrivesOneByOne() {
        val tracker = OnlineNetworkTracker<String>()
        assertTrue(tracker.onCapabilitiesChanged("wifi", hasInternet = true))
        assertTrue(tracker.onCapabilitiesChanged("cell", hasInternet = true))

        assertTrue(tracker.onLost("wifi"))
        assertFalse(tracker.onLost("cell"))
    }

    @Test
    fun reconnect_andCapabilityLossOnOneNetwork_doesNotDependOnOtherNetworks() {
        val tracker = OnlineNetworkTracker<String>()
        assertFalse(tracker.onLost("unknown"))
        assertTrue(tracker.onCapabilitiesChanged("wifi", hasInternet = true))
        assertTrue(tracker.onCapabilitiesChanged("cell", hasInternet = true))
        // Satu jaringan kehilangan internet: jaringan lain masih online.
        assertTrue(tracker.onCapabilitiesChanged("wifi", hasInternet = false))
        assertFalse(tracker.onCapabilitiesChanged("cell", hasInternet = false))
    }
}
