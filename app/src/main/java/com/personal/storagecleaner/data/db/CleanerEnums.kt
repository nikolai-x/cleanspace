package com.personal.storagecleaner.data.db

/**
 * Per-file review state stored in Room (never per month), so newly restored or
 * newly downloaded files with older timestamps are still detected.
 */
enum class ReviewedState {
    UNSEEN,
    KEEP,
    PROTECTED,
    STAGED,
    TRASHED
}

enum class FileCategory {
    PHOTO,
    VIDEO,
    SCREENSHOT,
    WHATSAPP_SENT,
    DOWNLOAD,
    OTHER
}

enum class TrashLayer {
    MEDIA_STORE,
    HOLDING_FOLDER
}
