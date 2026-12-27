package vn.hitechcloud.jetbrains.api

/** Loose shapes of the User API responses used by the plugin. Unknown fields are ignored. */

data class ClientDetails(val id: String?, val email: String?, val firstname: String?, val lastname: String?, val companyname: String?) {
    val fullName: String get() = listOfNotNull(firstname, lastname).filter { it.isNotBlank() }.joinToString(" ")
}

data class Service(
    val id: String,
    val name: String?,
    val domain: String?,
    val status: String?,
    val billingCycle: String?,
    val nextDue: String?,
    val total: String?,
    val category: String?,
    val categoryUrl: String?,
) {
    val portalUrl: String
        get() = if (!categoryUrl.isNullOrEmpty()) {
            "${Endpoints.PORTAL_URL}/clientarea/services/${BaseUrl.enc(categoryUrl)}/${BaseUrl.enc(id)}/"
        } else {
            "${Endpoints.PORTAL_URL}/clientarea/services/"
        }
}

data class Domain(val id: String, val name: String?, val status: String?, val expires: String?, val nextDue: String?) {
    val displayName: String get() = name ?: "#$id"
    val portalUrl: String get() = "${Endpoints.PORTAL_URL}/clientarea/domains/${BaseUrl.enc(id)}/${BaseUrl.enc(displayName)}/"
}

data class Invoice(val id: String, val number: String?, val date: String?, val dueDate: String?, val total: String?, val currency: String?, val status: String?) {
    val displayNumber: String get() = number?.takeIf { it.isNotEmpty() } ?: "#$id"
    val portalUrl: String get() = "${Endpoints.PORTAL_URL}/clientarea/invoice/${BaseUrl.enc(id)}/"
}

data class Ticket(val number: String, val subject: String?, val status: String?, val department: String?, val date: String?, val lastReply: String?) {
    val portalUrl: String get() = "${Endpoints.PORTAL_URL}/tickets/view/${BaseUrl.enc(number)}/"
}

data class DnsZone(val domainId: String, val name: String?, val serviceId: String) {
    val displayName: String get() = name ?: "#$domainId"
}

data class DnsRecord(val id: String, val name: String?, val type: String?, val content: String, val ttl: String?, val priority: String?)

data class Balance(val currency: String?, val balance: String?, val credit: String?)

object Models {
    const val NEW_TICKET_URL = "${Endpoints.PORTAL_URL}/tickets/new/"
    const val CLIENT_AREA_URL = "${Endpoints.PORTAL_URL}/clientarea/"

    private fun record(value: Any?): Map<*, *> = value as? Map<*, *> ?: emptyMap<String, Any?>()

    private fun objects(value: Any?): List<Map<*, *>> = (value as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()

    /** Normalizes string/number ids; returns null for missing/empty ids. */
    fun idOf(value: Any?): String? = when (value) {
        is String -> value.ifEmpty { null }
        is Long, is Int -> value.toString()
        is Double -> if (value == Math.rint(value)) value.toLong().toString() else value.toString()
        else -> null
    }

    private fun str(map: Map<*, *>, key: String): String? = when (val v = map[key]) {
        null -> null
        is String -> v
        is Number, is Boolean -> idOf(v) ?: v.toString()
        else -> null
    }

    fun parseDetails(body: Any?): ClientDetails {
        val c = record(record(body)["client"])
        return ClientDetails(idOf(c["id"]), str(c, "email"), str(c, "firstname"), str(c, "lastname"), str(c, "companyname"))
    }

    fun parseServices(body: Any?): List<Service> = objects(record(body)["services"]).mapNotNull { s ->
        val id = idOf(s["id"]) ?: return@mapNotNull null
        Service(id, str(s, "name"), str(s, "domain"), str(s, "status"), str(s, "billingcycle"), str(s, "next_due"), str(s, "total"), str(s, "category"), str(s, "category_url"))
    }

    fun parseDomains(body: Any?): List<Domain> = objects(record(body)["domains"]).mapNotNull { d ->
        val id = idOf(d["id"]) ?: return@mapNotNull null
        Domain(id, str(d, "name") ?: str(d, "domain"), str(d, "status"), str(d, "expires"), str(d, "next_due"))
    }

    fun parseInvoices(body: Any?): List<Invoice> = objects(record(body)["invoices"]).mapNotNull { i ->
        val id = idOf(i["id"]) ?: return@mapNotNull null
        Invoice(id, str(i, "number"), str(i, "date"), str(i, "duedate"), str(i, "total"), str(i, "currency"), str(i, "status"))
    }

    fun parseTickets(body: Any?): List<Ticket> = objects(record(body)["tickets"]).mapNotNull { t ->
        val number = idOf(t["ticket_number"]) ?: return@mapNotNull null
        Ticket(number, str(t, "subject"), str(t, "status"), str(t, "deptname"), str(t, "date"), str(t, "lastreply"))
    }

    fun parseDnsZones(body: Any?): List<DnsZone> = objects(record(body)["zones"]).mapNotNull { z ->
        val domainId = idOf(z["domain_id"]) ?: return@mapNotNull null
        val serviceId = idOf(z["service_id"]) ?: return@mapNotNull null
        DnsZone(domainId, str(z, "name"), serviceId)
    }

    fun parseDnsRecords(body: Any?): List<DnsRecord> = objects(record(body)["records"]).mapNotNull { r ->
        val id = idOf(r["id"]) ?: return@mapNotNull null
        DnsRecord(id, str(r, "name"), str(r, "type"), formatRecordContent(r["content"]), str(r, "ttl"), str(r, "priority"))
    }

    fun parseBalance(body: Any?): Balance {
        val d = record(record(body)["details"])
        return Balance(str(d, "currency"), str(d, "acc_balance"), str(d, "acc_credit"))
    }

    /** Nameservers come back either as an array or as ns1..ns4 fields. */
    fun parseNameservers(body: Any?): List<String> {
        val r = record(body)
        for (candidate in listOf(r["nameservers"], r["ns"], record(r["domain"])["nameservers"])) {
            if (candidate is List<*>) return candidate.filterIsInstance<String>().filter { it.isNotEmpty() }
        }
        val nsKey = Regex("^ns\\d+$")
        val source = if (r.keys.any { nsKey.matches(it.toString()) }) r else record(r["nameservers"])
        return source.keys.map { it.toString() }.filter { nsKey.matches(it) }.sortedBy { it.removePrefix("ns").toInt() }
            .mapNotNull { (source[it] as? String)?.takeIf { s -> s.isNotEmpty() } }
    }

    fun formatRecordContent(content: Any?): String = when (content) {
        null -> ""
        is List<*> -> content.joinToString(" ") { if (it is String || it is Number) idOf(it) ?: it.toString() else Json.stringify(it) }
        is String -> content
        is Number -> idOf(content) ?: content.toString()
        else -> Json.stringify(content)
    }
}
