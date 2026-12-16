package com.massbim.masspdf.update

object ReleaseNotesParser {

    private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
    private val DETAILS_BLOCK_REGEX = Regex("""<details\b[^>]*>[\s\S]*?</details>""", RegexOption.IGNORE_CASE)
    private val HTML_COMMENT_REGEX = Regex("<!--[\\s\\S]*?-->")
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val FENCED_CODE_REGEX = Regex("```[\\s\\S]*?```")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)\]\([^)]+\)""")
    private val HR_REGEX = Regex("^[-*_]{3,}$")
    private val TRAILING_PR_REF_REGEX = Regex("""\s+by\s+@\S+\s+in\s+https?://\S+$""", RegexOption.IGNORE_CASE)
    private val TRAILING_URL_REGEX = Regex("""\s+https?://\S+$""", RegexOption.IGNORE_CASE)
    private val SAFE_RELEASE_TAG_REGEX = Regex("^[A-Za-z0-9._-]+$")

    fun extractChangelogSection(changelogMarkdown: String, versionTag: String): String? {
        val cleanVersion = versionTag.trim().removePrefix("v").removePrefix("V")
        if (cleanVersion.isBlank()) return null
        val lines = changelogMarkdown.lines()
        val headerRegex = Regex("""^##\s+\[v?${Regex.escape(cleanVersion)}\].*$""", RegexOption.IGNORE_CASE)
        var collecting = false
        val collected = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (!collecting) {
                if (headerRegex.matches(trimmed)) {
                    collecting = true
                }
            } else {
                if (trimmed.startsWith("## [") || trimmed == "---") {
                    break
                }
                collected.add(line)
            }
        }
        return collected.joinToString("\n").trim().takeIf { it.isNotBlank() }
    }

    fun isLegacyAutoNotes(rawBody: String?): Boolean = rawBody?.lineSequence()?.any { raw ->
        val trimmed = raw.trim()
        trimmed.startsWith("## What's Changed", ignoreCase = true) ||
            trimmed.startsWith("### What's Changed", ignoreCase = true) ||
            trimmed.equals("What's Changed", ignoreCase = true)
    } == true

    fun formatReleaseNotes(rawBody: String?): String? {
        val source = rawBody?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val withoutBoilerplateBlocks = source
            .replace(HTML_COMMENT_REGEX, "")
            .replace(DETAILS_BLOCK_REGEX, "")
            .replace(FENCED_CODE_REGEX, "")
            .replace(HTML_TAG_REGEX, "")

        val cleanedLines = mutableListOf<String>()
        for (rawLine in withoutBoilerplateBlocks.lines()) {
            val formatted = processReleaseLine(rawLine, cleanedLines)
            if (formatted == LineAction.ADD_BLANK) {
                if (cleanedLines.isNotEmpty() && cleanedLines.last().isNotEmpty()) {
                    cleanedLines.add("")
                }
            }
        }

        while (cleanedLines.isNotEmpty() && cleanedLines.last().isEmpty()) {
            cleanedLines.removeAt(cleanedLines.lastIndex)
        }
        return cleanedLines.joinToString("\n").trim().takeIf { it.isNotBlank() }
    }

    private enum class LineAction { HANDLED, ADD_BLANK }

    private fun processReleaseLine(rawLine: String, out: MutableList<String>): LineAction {
        var line = rawLine.trim()
        if (line.isBlank() || HR_REGEX.matches(line)) return LineAction.ADD_BLANK
        if (line.startsWith(">")) {
            line = line.removePrefix(">").trim()
            if (line.isBlank()) return LineAction.HANDLED
        }
        if (isBoilerplateLine(line)) return LineAction.HANDLED

        line = cleanInlineMarkdown(line)
        if (line.isBlank()) return LineAction.HANDLED

        if (line.startsWith("### ") || line.startsWith("## ")) {
            val heading = line.removePrefix("### ").removePrefix("## ").trim().trimEnd(':')
            if (heading.isNotBlank()) {
                if (out.isNotEmpty() && out.last().isNotEmpty()) out.add("")
                out.add("$heading:")
            }
        } else if (line.startsWith("- ") || line.startsWith("* ")) {
            val bulletText = line.substring(2).trim()
            if (bulletText.isNotBlank()) out.add("• $bulletText")
        } else {
            out.add(line)
        }
        return LineAction.HANDLED
    }

    private fun isBoilerplateLine(line: String): Boolean {
        val isBullet = line.startsWith("- ") || line.startsWith("* ")
        val isChecksumHeading = !isBullet &&
            (line.contains("SHA-256", ignoreCase = true) || line.contains("Checksum", ignoreCase = true))
        return line.startsWith("Rilis resmi", ignoreCase = true) ||
            line.contains("Verifikasi Keamanan", ignoreCase = true) ||
            isChecksumHeading ||
            line.equals("Mass-PDF-Terbaru.apk:", ignoreCase = true) ||
            line.equals("`Mass-PDF-Terbaru.apk`:", ignoreCase = true) ||
            line.equals("Mass-PDF-Terbaru.apk", ignoreCase = true) ||
            SHA256_REGEX.matches(line) ||
            line.startsWith("**Full Changelog**", ignoreCase = true) ||
            line.startsWith("Full Changelog:", ignoreCase = true) ||
            line.contains("What's Changed", ignoreCase = true) ||
            line.contains("New Contributors", ignoreCase = true) ||
            line.startsWith("https://", ignoreCase = true) ||
            line.startsWith("http://", ignoreCase = true)
    }

    private fun cleanInlineMarkdown(line: String): String = line
        .replace(MARKDOWN_LINK_REGEX, "$1")
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .replace(TRAILING_PR_REF_REGEX, "")
        .replace(TRAILING_URL_REGEX, "")
        .trim()

    fun isSafeReleaseTag(tag: String?): Boolean {
        val trimmed = tag?.trim().orEmpty()
        return trimmed.isNotEmpty() &&
            trimmed != "." &&
            trimmed != ".." &&
            SAFE_RELEASE_TAG_REGEX.matches(trimmed)
    }

    fun extractTagFromReleaseUrl(locationOrUrl: String): String? {
        val marker = "/releases/tag/"
        val idx = locationOrUrl.indexOf(marker)
        if (idx < 0) return null
        val tail = locationOrUrl.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
        return tail.takeIf { isSafeReleaseTag(it) }
    }

    /**
     * Compares semantic versions numerically so e.g. 1.10.0 > 1.2.0.
     */
    fun isVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseNumericVersion(remoteVersion)
        val currentParts = parseNumericVersion(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseNumericVersion(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        if (clean.isBlank()) return listOf(0)
        return clean.split(".").map { part ->
            part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }
}
