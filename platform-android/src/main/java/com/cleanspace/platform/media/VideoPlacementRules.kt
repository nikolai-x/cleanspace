package com.cleanspace.platform.media

/**
 * Publishes a pending row through [update], which receives the "date added" to set (or null for none) and
 * returns the number of rows changed. Falls back to publishing without the date if Android refuses it.
 */
internal fun publishKeepingDateAdded(dateAddedSeconds: Long?, update: (Long?) -> Int): Boolean {
    if (dateAddedSeconds != null && runCatching { update(dateAddedSeconds) == 1 }.getOrDefault(false)) return true
    return update(null) == 1
}

/** Why a smaller copy may not replace its original yet, or null when it is safe. */
internal fun placementProblem(
    inOriginalFolder: Boolean,
    isPending: Boolean?,
    isTrashed: Boolean,
    fileBytes: Long?,
    indexedBytes: Long,
    expectedBytes: Long
): String? = when {
    !inOriginalFolder -> "Android could not place the smaller copy in the original folder."
    // A pending row is hidden and Android eventually deletes it, so it must never replace the original.
    isPending != false -> "The smaller copy is not published yet."
    isTrashed || expectedBytes <= 0L || fileBytes != expectedBytes || indexedBytes != expectedBytes ->
        "The smaller copy did not pass verification in the original folder."
    else -> null
}

/**
 * Describes which dates (in seconds) Android did not take over from the original, or null when the copy
 * should keep its place in galleries that sort by date.
 */
internal fun positionProblem(
    expectedAdded: Long?,
    actualAdded: Long?,
    expectedModified: Long?,
    actualModified: Long?
): String? = listOfNotNull(
    "date added is $actualAdded instead of $expectedAdded".takeIf { expectedAdded != null && actualAdded != expectedAdded },
    "date modified is $actualModified instead of $expectedModified"
        .takeIf { expectedModified != null && actualModified != expectedModified }
).takeIf { it.isNotEmpty() }?.joinToString("; ")
