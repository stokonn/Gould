package com.opus.piano.update

/**
 * Semantic version used only for the manual update check. Pre-1.0 published releases are GitHub
 * pre-releases, and the installed `-dev` build ranks below every pre-release of the same base.
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: List<String> = emptyList(),
) : Comparable<SemanticVersion> {
    val isPrerelease: Boolean get() = prerelease.isNotEmpty()
    val isDevBuild: Boolean get() = prerelease == listOf("dev")

    override fun compareTo(other: SemanticVersion): Int {
        compareValues(major, other.major).takeIf { it != 0 }?.let { return it }
        compareValues(minor, other.minor).takeIf { it != 0 }?.let { return it }
        compareValues(patch, other.patch).takeIf { it != 0 }?.let { return it }
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0
        if (prerelease.isEmpty()) return 1
        if (other.prerelease.isEmpty()) return -1
        // An installed -dev build is older than every ordinary pre-release of the same base.
        if (isDevBuild != other.isDevBuild) return if (isDevBuild) -1 else 1
        val limit = maxOf(prerelease.size, other.prerelease.size)
        for (index in 0 until limit) {
            val left = prerelease.getOrNull(index) ?: return -1
            val right = other.prerelease.getOrNull(index) ?: return 1
            val leftNumber = left.toIntOrNull()
            val rightNumber = right.toIntOrNull()
            val compared = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> -1
                rightNumber != null -> 1
                else -> left.compareTo(right)
            }
            if (compared != 0) return compared
        }
        return 0
    }
}

private val VERSION_PATTERN = Regex(
    "^[vV]?(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})" +
        "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$"
)

/** Parse a strict three-part version; malformed values never compare as zero. */
fun parseSemanticVersion(raw: String): SemanticVersion? {
    val value = raw.trim()
    if (value.isEmpty() || value.length > 100) return null
    val match = VERSION_PATTERN.matchEntire(value) ?: return null
    val major = match.groupValues[1].toIntOrNull() ?: return null
    val minor = match.groupValues[2].toIntOrNull() ?: return null
    val patch = match.groupValues[3].toIntOrNull() ?: return null
    val prerelease = match.groupValues[4].takeIf { it.isNotEmpty() }?.split('.')?.also { ids ->
        if (ids.any { id -> id.isEmpty() || (id.length > 1 && id.all(Char::isDigit) && id.startsWith('0')) }) return null
    }.orEmpty()
    return SemanticVersion(major, minor, patch, prerelease)
}
