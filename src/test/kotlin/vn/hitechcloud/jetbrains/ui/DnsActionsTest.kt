package vn.hitechcloud.jetbrains.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.hitechcloud.jetbrains.api.DnsRecord
import vn.hitechcloud.jetbrains.api.DnsZone

class DnsActionsTest {
    @Test
    fun pathsMatchUserApi() {
        val zone = DnsZone("5", "example.vn", "9")
        assertEquals("/service/9/dns/5", DnsActions.recordsPath(zone))
        assertEquals("/service/9/dns/5/records/r%2F1", DnsActions.recordPath(zone, DnsRecord("r/1", null, "A", "", null, null)))
    }

    @Test
    fun priorityOnlyForMxAndSrv() {
        assertEquals(mapOf("name" to "@", "type" to "A", "content" to "192.0.2.4", "ttl" to 300), DnsActions.recordBody("A", " @ ", " 192.0.2.4 ", 300, 10))
        assertEquals(10, DnsActions.recordBody("MX", "@", "mail.example.vn", 300, 10)["priority"])
    }
}
