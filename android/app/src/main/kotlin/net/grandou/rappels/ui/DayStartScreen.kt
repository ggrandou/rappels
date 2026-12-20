package net.grandou.rappels.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import net.grandou.rappels.R
import java.time.LocalDateTime
import java.time.LocalTime

/** Time at which the user's day starts, for every screen below [Root]. */
val LocalDayStart = compositionLocalOf { LocalTime.MIDNIGHT }

/**
 * On a card listed with the day before its real date: says when it really is (moon at night, calendar later in the
 * day). Nothing for a card on its real date.
 */
@Composable
fun NextDayLine(moment: LocalDateTime, color: Color, modifier: Modifier = Modifier) {
    val label = nextDayLabel(moment, LocalDayStart.current) ?: return
    StatusLine(label, if (isNight(moment.toLocalTime())) R.drawable.ic_night else R.drawable.ic_event, color, modifier)
}

/**
 * Choice of the day start, opened from "Plus". Saved by the button only: applying each move on the clock would
 * mark reminders missed or bring them back on the way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayStartScreen(current: LocalTime, onSave: (LocalTime) -> Unit, onBack: () -> Unit) {
    val state = rememberTimePickerState(current.hour, current.minute, is24Hour = true)
    val chosen = LocalTime.of(state.hour, state.minute)
    FormScaffold("Début de journée", onBack, saveLabel = "Enregistrer", saveEnabled = true, onSave = { onSave(chosen) }, dirty = chosen != current) {
        Text(
            "Un rappel placé avant cette heure est classé avec la veille. Il sonne toujours à son heure. Le changement s'applique quand vous touchez Enregistrer.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // The example follows the choice, so that its effect shows before saving; above the clock to stay on screen
        Text(dayStartExample(chosen), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { TimePicker(state) }
    }
}
