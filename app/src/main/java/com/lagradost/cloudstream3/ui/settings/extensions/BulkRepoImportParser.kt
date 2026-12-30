package com.lagradost.cloudstream3.ui.settings.extensions

/**
 * Pure Kotlin parser for bulk repository imports (one URL per line, comma/space separated).
 * Normalizes `cloudstreamrepo://`, `https://cs.repo/?...`, and GitHub blob URLs to raw URLs,
 * deduplicates case-insensitively, and separates invalid lines for clear user feedback.
 */
object BulkRepoImportParser {

    data class ParsedBulkRepos(
        val validUrls: List<String>,
        val invalidEntries: List<String>,
    )

    private val repoSchemeRegex = Regex("^(cloudstreamrepo://|https://cs\\.repo/\\??)", RegexOption.IGNORE_CASE)
    private val httpRegex = Regex("^https?://", RegexOption.IGNORE_CASE)
    private val githubBlobRegex = Regex("^https://github\\.com/([A-Za-z0-9-]+)/([A-Za-z0-9_.-]+)/blob/(.*)$")
    private val shortcodeRegex = Regex("^[a-zA-Z0-9!_-]{3,40}$")

    fun parse(rawInput: String): ParsedBulkRepos {
        val tokens = rawInput
            .split('\n', '\r', ',', ';')
            .flatMap { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("http", ignoreCase = true) || trimmed.startsWith("cloudstreamrepo://", ignoreCase = true)) {
                    trimmed.split(Regex("\\s+"))
                } else {
                    listOf(trimmed)
                }
            }
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val seen = linkedSetOf<String>()
        val valid = mutableListOf<String>()
        val invalid = mutableListOf<String>()

        for (token in tokens) {
            val normalized = normalizeCandidate(token)
            if (normalized == null) {
                invalid += token
                continue
            }
            if (seen.add(normalized.lowercase())) {
                valid += normalized
            }
        }
        return ParsedBulkRepos(validUrls = valid, invalidEntries = invalid)
    }

    fun normalizeCandidate(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val candidate = when {
            repoSchemeRegex.containsMatchIn(trimmed) -> {
                val stripped = trimmed.replace(repoSchemeRegex, "").trim()
                when {
                    stripped.isEmpty() -> return null
                    httpRegex.containsMatchIn(stripped) -> stripped
                    stripped.contains('.') -> "https://$stripped"
                    shortcodeRegex.matches(stripped) -> stripped
                    else -> return null
                }
            }
            httpRegex.containsMatchIn(trimmed) -> {
                val host = runCatching { java.net.URI(trimmed).host }.getOrNull()
                if (host.isNullOrBlank() || !host.contains('.')) return null
                trimmed
            }
            shortcodeRegex.matches(trimmed) -> trimmed
            else -> return null
        }

        return githubBlobRegex.matchEntire(candidate)?.let { m ->
            val (owner, repo, rest) = m.destructured
            "https://raw.githubusercontent.com/$owner/$repo/$rest"
        } ?: candidate
    }
}
