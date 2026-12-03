package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.PackQuantity

/** What was found on one picture by the three readers. */
data class Recognition(
    val code: ScannedCode? = null,
    val icons: List<IconGuess> = emptyList(),
    val name: String? = null,
    val quantity: PackQuantity? = null,
) {
    val isEmpty get() = code == null && icons.isEmpty() && name == null && quantity == null

    /** This recognition (of the photo), completed with what only [earlier] (the preview) had seen. */
    fun completedBy(earlier: Recognition) = Recognition(
        code ?: earlier.code, icons.ifEmpty { earlier.icons }, name ?: earlier.name, quantity ?: earlier.quantity,
    )

    /** Icons to offer: what the box says it holds comes first, then what the picture looks like. */
    val offeredIcons: List<String>
        get() = (listOfNotNull(quantity?.iconKey) + icons.map { it.key }).distinct().take(3)

    /** The icon chosen in advance, if one is reliable enough. */
    val chosenIcon: String?
        get() = quantity?.iconKey ?: icons.firstOrNull()?.takeIf { it.score >= IconScores.LIKELY }?.key
}

/**
 * Decides when the live preview has seen enough to take the photo by itself. A code is certain as soon as it is
 * read. Text and image recognition always see something somewhere, so they must be confident, agree on two
 * pictures in a row, and wait for the user to have had time to aim.
 */
class AutoCapture(private val aimingMillis: Long = 1500) {
    private var lastName: String? = null
    private var lastIcon: String? = null

    fun onCode(): Boolean = true

    fun onIcons(icons: List<IconGuess>, sinceOpened: Long): Boolean {
        val sure = icons.firstOrNull()?.takeIf { it.score >= IconScores.SURE }?.key
        val agreed = sure != null && sure == lastIcon
        lastIcon = sure
        return agreed && sinceOpened >= aimingMillis
    }

    /** [sureName]: a name read with high confidence on this picture, or null. */
    fun onText(sureName: String?, sinceOpened: Long): Boolean {
        val agreed = sureName != null && sureName.equals(lastName, ignoreCase = true)
        lastName = sureName
        return agreed && sinceOpened >= aimingMillis
    }
}
