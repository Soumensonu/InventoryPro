package com.soumen.inventorypro.core.util

import kotlin.math.min

/**
 * Lightweight Levenshtein fuzzy matcher for typo-tolerant inventory and item lookup.
 */
object FuzzySearch {

    fun distance(a: String, b: String): Int {
        val s = a.lowercase()
        val t = b.lowercase()
        if (s == t) return 0
        if (s.isEmpty()) return t.length
        if (t.isEmpty()) return s.length

        var prev = IntArray(t.length + 1) { it }
        var curr = IntArray(t.length + 1)

        for (i in s.indices) {
            curr[0] = i + 1
            for (j in t.indices) {
                val cost = if (s[i] == t[j]) 0 else 1
                curr[j + 1] = min(
                    min(curr[j] + 1, prev[j + 1] + 1),
                    prev[j] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[t.length]
    }

    /**
     * Returns true when [query] matches any candidate field via substring match
     * or within a proportional Levenshtein edit distance tolerance.
     */
    fun matches(query: String, vararg fields: String): Boolean {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return true

        val maxAllowedDist = when {
            trimmed.length <= 2 -> 0
            trimmed.length <= 4 -> 1
            trimmed.length <= 7 -> 2
            else -> 3
        }

        for (rawField in fields) {
            val field = rawField.trim().lowercase()
            if (field.isEmpty()) continue
            if (field.contains(trimmed)) return true
            if (maxAllowedDist > 0) {
                // Check whole field and individual tokens so multi-word names fuzzy-match accurately
                if (distance(trimmed, field) <= maxAllowedDist) return true
                val tokens = field.split(" ", "-", "_", "/")
                if (tokens.any { token ->
                        token.isNotEmpty() && (
                            token.startsWith(trimmed) ||
                                (token.length >= trimmed.length - maxAllowedDist &&
                                    distance(trimmed, token) <= maxAllowedDist)
                            )
                    }
                ) {
                    return true
                }
            }
        }
        return false
    }

    fun score(query: String, name: String, sku: String, barcode: String, category: String): Int {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 0
        val n = name.lowercase()
        return when {
            n == q || sku.lowercase() == q || barcode.lowercase() == q -> 0
            n.startsWith(q) -> 1
            n.contains(q) -> 2
            sku.lowercase().contains(q) || barcode.lowercase().contains(q) -> 3
            category.lowercase().contains(q) -> 4
            else -> 10 + distance(q, n)
        }
    }
}
