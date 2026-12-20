package net.grandou.rappels.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Bump to show the carousel again after a major change. */
const val ONBOARDING_VERSION = 2

/** Bump to ask users to accept the warning again after its wording changes materially. */
const val WARNING_VERSION = 2

/** Shown by the onboarding and by "À propos". */
internal const val WARNING_TEXT =
    "L'application est un aide-mémoire, pas un dispositif médical. Elle ne donne aucun conseil de santé et ne vérifie " +
        "ni les doses, ni les interactions, ni les contre-indications : pour cela, voyez un médecin ou un pharmacien.\n\n" +
        "Elle vous rappelle ce que vous avez vous-même programmé. Un rappel peut arriver en retard ou ne pas arriver : " +
        "ne comptez pas sur lui seul si un oubli peut être grave."

private const val PAGE_COUNT = 5
private const val WARNING_PAGE = 3

/**
 * Start-up carousel: presentation, first steps, tips, warning (must be accepted), settings that make reminders reliable.
 * @param replay true when the user reopened it from "Plus": it can be closed at any time.
 */
@Composable
fun Onboarding(
    replay: Boolean,
    warningAccepted: Boolean,
    appVersion: String,
    onAcceptWarning: () -> Unit,
    onFinish: () -> Unit,
) {
    val pager = rememberPagerState(pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val last = page == PAGE_COUNT - 1
    val blocked = !warningAccepted && page == WARNING_PAGE

    // Nobody gets past the warning without accepting it (swiping included)
    LaunchedEffect(page, warningAccepted) {
        if (!warningAccepted && page > WARNING_PAGE) pager.scrollToPage(WARNING_PAGE)
    }
    BackHandler(enabled = page > 0 || replay) {
        if (page > 0) scope.launch { pager.animateScrollToPage(page - 1) } else onFinish()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                if (replay) TextButton(onClick = onFinish) { Text("Fermer") } else Box(Modifier.size(48.dp))
            }
            HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = !blocked) { n ->
                val scroll = rememberScrollState()
                val fade = MaterialTheme.colorScheme.background
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 8.dp)) {
                        when (n) {
                            0 -> PageIntro()
                            1 -> PageFirstSteps()
                            2 -> PageTips()
                            3 -> PageWarning(warningAccepted, appVersion)
                            else -> PageSettings()
                        }
                    }
                    // Something more below: a soft edge says the page goes on
                    if (scroll.canScrollForward) Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, fade))),
                    )
                }
            }
            // Dots are decorative for TalkBack, which reads the "Étape X sur N" text instead
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.Center) {
                repeat(PAGE_COUNT) { i ->
                    Box(
                        Modifier.padding(4.dp).size(if (i == page) 12.dp else 8.dp).clip(CircleShape)
                            .background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
            Text(
                "Étape ${page + 1} sur $PAGE_COUNT", Modifier.fillMaxWidth().padding(top = 4.dp),
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (page > 0) OutlinedButton(onClick = { scope.launch { pager.animateScrollToPage(page - 1) } }) { Text("Précédent") }
                when {
                    blocked -> Button(onClick = { onAcceptWarning(); scope.launch { pager.animateScrollToPage(page + 1) } }) {
                        Text("J'ai compris et j'accepte")
                    }
                    last -> Button(onClick = onFinish) { Text(if (replay) "Fermer" else "Commencer") }
                    else -> Button(onClick = { scope.launch { pager.animateScrollToPage(page + 1) } }) { Text("Suivant") }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, Modifier.semantics { heading() }.padding(bottom = 8.dp), style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun Point(title: String, text: String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun PageIntro() {
    Illustration(Drawing.APP_ICON)
    Title("Bienvenue dans T'as pensé à ?")
    Paragraph("Changer le filtre de la cafetière, nourrir les poissons, changer ses lentilles, prendre un comprimé : l'application est là pour vous le rappeler.")
    Paragraph("Si vous le souhaitez, elle compte aussi ce qu'il vous reste et vous prévient avant la panne sèche. Un calendrier permet de retrouver ce qui a été fait ou oublié.")
    Paragraph("Pas de compte, pas d'accès à internet : tout reste sur ce téléphone.")
}

@Composable
private fun PageFirstSteps() {
    Illustration(Drawing.EMPTY_BOX)
    Title("Premiers pas")
    Point("1. Ajoutez un rappel", "Dans l'onglet Rappels : saisissez son nom, ou choisissez « Ajouter automatiquement avec la caméra ». Pour suivre le stock, indiquez ce qu'il vous reste.")
    Point(
        "Avec la photo",
        "Filmez l'objet ou son code-barres : l'application essaie de l'identifier et remplit le nom, une icône et la quantité. " +
            "Vous gardez la main sur chaque champ. Rien ne quitte le téléphone et aucune image n'est conservée.",
    )
    Point("2. Choisissez quand", "Les jours, les heures et les quantités. Un même rappel peut avoir plusieurs rythmes.")
    Point("3. Répondez", "« Fait », « Reporter » ou « Ignorer », depuis la notification ou l'onglet Aujourd'hui. La notification reste affichée tant que vous n'avez pas répondu.")
}

@Composable
private fun PageTips() {
    Illustration(Drawing.FREE_DAY)
    Title("Quelques conseils")
    Point("Indiquez votre stock", "Sans lui, l'application ne peut pas vous prévenir à temps.")
    Point("Quelque chose d'imprévu ?", "Notez-le avec « Ajout ponctuel », dans l'onglet Aujourd'hui.")
    Point("Une réponse oubliée ?", "L'onglet Historique permet de corriger n'importe quel jour.")
    Point("Pensez à sauvegarder", "Dans « Plus ». C'est le seul moyen de retrouver vos données sur un autre téléphone.")
}

@Composable
private fun PageWarning(accepted: Boolean, appVersion: String) {
    Illustration(Drawing.ALL_DONE)
    Title("Avant d'aller plus loin")
    Text(WARNING_TEXT, style = MaterialTheme.typography.bodyLarge)
    Text("Version $appVersion", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
        if (accepted) "Vous avez déjà accepté cet avertissement." else "Pour continuer, touchez « J'ai compris et j'accepte ».",
        Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun PageSettings() {
    Title("Pour que les rappels sonnent à l'heure")
    PermissionsPanel()
    Text("Retrouvez cette présentation à tout moment dans « Plus ».", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyMedium)
}
