package net.grandou.rappels.ui

/**
 * The value of a field that a helper (photo, database) fills, when it fills the form again: what it gives now
 * ([next]); failing that, nothing of what it had [filled] the time before stays, while what the user put does.
 */
fun <T> refill(current: T, filled: T?, next: T?, default: T): T =
    next ?: if (filled != null && current == filled) default else current
