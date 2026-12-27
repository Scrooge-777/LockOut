package com.lockout.app.domain

object DomainMatcher {
    fun parseDomains(csv: String): List<String> {
        return csv.split(",", "\n", " ")
            .map { it.trim().lowercase().removePrefix("http://").removePrefix("https://").removePrefix("www.").substringBefore("/") }
            .filter { it.isNotEmpty() && "." in it }
            .distinct()
    }

    fun extractHost(rawUrlOrText: String): String? {
        val cleaned = rawUrlOrText.trim().lowercase()
        if (cleaned.isEmpty() || " " in cleaned) return null
        val noScheme = cleaned.removePrefix("https://").removePrefix("http://")
        val host = noScheme.substringBefore("/").substringBefore("?").substringBefore("#").substringBefore(":")
        return if ("." in host && !host.startsWith(".") && !host.endsWith(".")) {
            host.removePrefix("www.")
        } else {
            null
        }
    }

    fun matchesAny(rawUrlOrText: String, domainsCsv: String): Boolean {
        val host = extractHost(rawUrlOrText) ?: return false
        val domains = parseDomains(domainsCsv)
        return domains.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }
}
