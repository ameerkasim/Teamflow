package com.example.update

object VersionComparator {

    data class ParsedVersion(
        val parts: List<Int>,
        val isPrerelease: Boolean
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            val maxLen = maxOf(parts.size, other.parts.size)
            for (i in 0 until maxLen) {
                val a = parts.getOrElse(i) { 0 }
                val b = other.parts.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return when {
                isPrerelease == other.isPrerelease -> 0
                isPrerelease -> -1
                else -> 1
            }
        }
    }

    fun normalizeTag(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("v", ignoreCase = true)) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
    }

    fun formatDisplayVersion(raw: String): String {
        val normalized = normalizeTag(raw)
        return if (normalized.isBlank()) raw.trim() else "v$normalized"
    }

    fun parseVersion(raw: String): ParsedVersion? {
        val normalized = normalizeTag(raw)
        if (normalized.isEmpty()) return null
        val noBuildMeta = normalized.substringBefore('+')
        val dashIdx = noBuildMeta.indexOf('-')
        val corePart = if (dashIdx >= 0) noBuildMeta.substring(0, dashIdx) else noBuildMeta
        val isPrerelease = dashIdx >= 0
        if (corePart.isEmpty()) return null
        val segments = corePart.split('.')
        if (segments.isEmpty()) return null
        val numericParts = segments.map { segment ->
            segment.toIntOrNull()?.takeIf { it >= 0 } ?: return null
        }
        return ParsedVersion(parts = numericParts, isPrerelease = isPrerelease)
    }

    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val latest = parseVersion(latestTag) ?: return false
        val current = parseVersion(currentVersion) ?: return false
        return latest > current
    }
}
