package net.grandou.rappels.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import net.grandou.rappels.recognize.LiveFindings

/**
 * What the photo screen holds, kept when the activity is recreated (the phone is turned): in memory only, and
 * dropped when the screen is closed.
 */
class PhotoSession : ViewModel() {
    var open by mutableStateOf(false)
        private set
    var live by mutableStateOf(true)
    var findings by mutableStateOf(LiveFindings())
    /** Last picture read; the frozen one once stopped. */
    var frame by mutableStateOf<Shot?>(null)
    var torch by mutableStateOf(false)
    /** Null: the recognition fills the name. */
    var typedName by mutableStateOf<String?>(null)
    /** Chosen in the database: not searched again. */
    var pickedName by mutableStateOf<String?>(null)
    var iconTouched by mutableStateOf(false)
    var touchedIcon by mutableStateOf<String?>(null)
    var keepQuantity by mutableStateOf(true)
    var picking by mutableStateOf(false)

    fun start() {
        reset()
        open = true
    }

    fun close() {
        open = false
        reset()
    }

    private fun reset() {
        live = true
        findings = LiveFindings()
        frame = null
        torch = false
        typedName = null
        pickedName = null
        iconTouched = false
        touchedIcon = null
        keepQuantity = true
        picking = false
    }
}
