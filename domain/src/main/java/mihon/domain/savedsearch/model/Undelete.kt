package mihon.domain.savedsearch.model

/**
 * This deleted saved search as it can come back: no longer the default when its source has another, and named by
 * [alternativeName] for the first attempt, counting from 1, whose name none of [takenNames] has, compared as the database
 * does, when its own is taken.
 */
fun SavedSearch.undeleted(
    takenNames: Collection<String>,
    hasDefault: Boolean,
    alternativeName: (attempt: Int) -> String,
): SavedSearch {
    fun isTaken(candidate: String) = takenNames.any { it.equalsIgnoreAsciiCase(candidate) }
    val freeName = if (isTaken(name)) {
        generateSequence(1) { it + 1 }.map(alternativeName).first { !isTaken(it) }
    } else {
        name
    }
    return copy(name = freeName, isDefault = isDefault && !hasDefault)
}

// Like the name column's NOCASE collation, which folds only ASCII letters
private fun String.equalsIgnoreAsciiCase(other: String): Boolean {
    return length == other.length && indices.all { this[it].lowercaseAscii() == other[it].lowercaseAscii() }
}

private fun Char.lowercaseAscii(): Char = if (this in 'A'..'Z') this + ('a' - 'A') else this
