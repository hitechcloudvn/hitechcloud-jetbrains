package vn.hitechcloud.jetbrains.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    @Test
    fun parsesListsAndNormalizesIds() {
        val services = Models.parseServices(Json.parse("""{"services":[{"id":12,"name":"VPS","category_url":"cloud vps","status":"Active"},{"name":"no id"}]}"""))
        assertEquals(1, services.size)
        assertEquals("12", services[0].id)
        assertEquals("https://my.hitechcloud.vn/clientarea/services/cloud%20vps/12/", services[0].portalUrl)

        val zones = Models.parseDnsZones(Json.parse("""{"zones":[{"domain_id":"5","name":"example.vn","service_id":9},{"domain_id":"6"}]}"""))
        assertEquals(listOf(DnsZone("5", "example.vn", "9")), zones)

        val tickets = Models.parseTickets(Json.parse("""{"tickets":[{"ticket_number":123456,"subject":"Help"}]}"""))
        assertEquals("https://my.hitechcloud.vn/tickets/view/123456/", tickets[0].portalUrl)
    }

    @Test
    fun toleratesUnexpectedShapes() {
        assertTrue(Models.parseServices(Json.parse("""{"services":{"a":1}}""")).isEmpty())
        assertTrue(Models.parseInvoices("oops").isEmpty())
        assertEquals(ClientDetails(null, null, null, null, null), Models.parseDetails(null))
    }

    @Test
    fun formatsRecordContent() {
        assertEquals("10 mail.example.vn", Models.formatRecordContent(listOf(10L, "mail.example.vn")))
        assertEquals("192.0.2.4", Models.formatRecordContent("192.0.2.4"))
        assertEquals("{\"a\":1}", Models.formatRecordContent(mapOf("a" to 1)))
        val record = Models.parseDnsRecords(Json.parse("""{"records":[{"id":1,"name":"www","type":"A","content":"192.0.2.4","ttl":3600}]}""")).single()
        assertEquals("3600", record.ttl)
    }

    @Test
    fun parsesNameserversInEitherShape() {
        assertEquals(listOf("ns1.a", "ns2.a"), Models.parseNameservers(mapOf("nameservers" to listOf("ns1.a", "", "ns2.a"))))
        assertEquals(listOf("a", "b", "c"), Models.parseNameservers(mapOf("ns10" to "c", "ns2" to "b", "ns1" to "a")))
        assertEquals(listOf("x"), Models.parseNameservers(mapOf("nameservers" to mapOf("ns1" to "x"))))
    }

    @Test
    fun extractsErrorMessages() {
        assertEquals("a; b", ErrorMessages.extract(mapOf("error" to listOf("a", "b")), "f"))
        assertEquals("deep", ErrorMessages.extract(mapOf("error" to mapOf("message" to "deep")), "f"))
        assertEquals("f", ErrorMessages.extract(mapOf("x" to 1), "f"))
    }
}
