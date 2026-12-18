package com.cleanspace.platform.trash

import java.util.Locale

/** What the phone's own media trash says about a photo or video that CleanSpace lists as trashed. */
internal enum class MediaTrashState {
    IN_TRASH,

    /** Restored elsewhere, for example in the gallery. It must never be deleted as "trash". */
    RESTORED,

    /** Deleted by Android after 30 days, or by the user in another app. */
    GONE,

    /** Not enough access, or its storage is not mounted. Leave the entry alone. */
    UNKNOWN
}

/** [isTrashed] is null when no row was found; [canSeeAllMedia] is false when a missing row proves nothing. */
internal fun mediaTrashState(
    isTrashed: Boolean?,
    canSeeAllMedia: Boolean,
    volumeMounted: Boolean
): MediaTrashState = when {
    isTrashed == true -> MediaTrashState.IN_TRASH
    isTrashed == false -> MediaTrashState.RESTORED
    canSeeAllMedia && volumeMounted -> MediaTrashState.GONE
    else -> MediaTrashState.UNKNOWN
}

/** Maps a file path to its MediaStore volume name, or null when the path does not say. */
internal fun mediaVolumeOf(path: String): String? {
    val name = path.removePrefix("/storage/").takeIf { it != path }?.substringBefore('/') ?: return null
    return if (name == "emulated" || name == "self") "external_primary" else name.lowercase(Locale.ROOT)
}
