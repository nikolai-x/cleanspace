package com.cleanspace.core.rules

import com.cleanspace.core.model.PreventClutterItem

object PreventClutterDefaults {
    val ITEMS: List<PreventClutterItem> = listOf(
        PreventClutterItem(
            id = "camera_heif_hevc",
            title = "Camera: turn on high-efficiency photos (HEIF) and video (HEVC)",
            description = "Cuts future photo and video file sizes roughly in half with the same visual quality.",
            targetAction = "CAMERA_SETTINGS"
        ),
        PreventClutterItem(
            id = "camera_video_res",
            title = "Camera: set a lower default video resolution than 4K or 8K",
            description = "1080p at 30fps or 60fps uses far less storage for everyday clips.",
            targetAction = "CAMERA_SETTINGS"
        ),
        PreventClutterItem(
            id = "whatsapp_autodownload",
            title = "WhatsApp: turn off auto-download of videos",
            description = "Stops group chats from silently filling your phone with videos.",
            targetAction = "APP_WHATSAPP"
        ),
        PreventClutterItem(
            id = "telegram_keep_media",
            title = "Telegram: set \"Keep media\" to one week",
            description = "Automatically clears cached chat media while keeping it in Telegram's cloud.",
            targetAction = "APP_TELEGRAM"
        ),
        PreventClutterItem(
            id = "play_store_archive",
            title = "Play Store: turn on automatic archiving of unused apps",
            description = "Frees space from rarely opened apps without losing your app data.",
            targetAction = "APP_PLAY_STORE"
        ),
        PreventClutterItem(
            id = "streaming_offline",
            title = "Streaming apps: remove offline downloads you have already played",
            description = "Check Spotify, YouTube, Netflix, and podcasts for old offline files.",
            targetAction = "STORAGE_SETTINGS"
        ),
        PreventClutterItem(
            id = "backup_confirm",
            title = "Google Photos or other backup: confirm backup is on",
            description = "Ensures your keepers are safely backed up before any big cleanup.",
            targetAction = "APP_PHOTOS"
        )
    )
}
