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
