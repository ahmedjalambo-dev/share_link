package com.example.share_link

/** What the Quick Settings tile shows, derived from the sharing state. */
enum class TileStatus(val isActive: Boolean) {
    OFF(false),
    STARTING(true),
    SHARING(true),

    /** The last start failed; tapping opens the app, which shows the problem. */
    ERROR(false),
}

/** Pure mapping, so it can be unit-tested. */
fun tileStatus(share: ShareStatus): TileStatus = when (share) {
    ShareStatus.STOPPED -> TileStatus.OFF
    ShareStatus.STARTING -> TileStatus.STARTING
    ShareStatus.RUNNING -> TileStatus.SHARING
    ShareStatus.ERROR -> TileStatus.ERROR
}
