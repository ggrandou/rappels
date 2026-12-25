package net.grandou.rappels.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import net.grandou.rappels.reminders.LateReminders
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import net.grandou.rappels.ThemeMode

private enum class SubPage { BACKUP, RESTORE, DAY_START, SNOOZE, APPEARANCE, PERMISSIONS, ABOUT, ADVANCED, ONE_OFF, DELETED }

/**
 * Screens of the "Rappels" tab, encoded as text so that they survive rotation:
 * "detail/<item>" ("detail/<item>/new" right after its creation), "item/<item or 0>", "schedule/<item>/<schedule or 0>". Empty = the list.
 */
private fun backOf(route: String): String {
    val p = route.split("/")
    return when {
        p[0] == "schedule" -> "detail/${p[1]}"
        p[0] == "item" && p[1] != "0" -> "detail/${p[1]}"
        else -> ""
    }
}

/** UI root: bottom tabs, the "Rappels" screens, and screens opened from "Plus" (More). */
@Composable
fun Root(
    appVersion: String,
    theme: ThemeMode, onTheme: (ThemeMode) -> Unit,
    persistent: Boolean, onPersistent: (Boolean) -> Unit,
    onReplayOnboarding: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    // Kept here: "Plus" leaves the composition when a sub-screen opens
    val moreScroll = androidx.compose.foundation.rememberScrollState()
    // A short message with "Annuler" after an action that is easy to regret
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify = { message: String, undo: () -> Unit ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(message, actionLabel = "Annuler", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) undo()
        }
        Unit
    }
    var subPage by rememberSaveable { mutableStateOf<SubPage?>(null) }
    var route by rememberSaveable { mutableStateOf("") }
    val vm: AppViewModel = viewModel()
    val dayStart by vm.dayStart.collectAsStateWithLifecycle()
    val snooze by vm.snoozeMinutes.collectAsStateWithLifecycle()
    val backupVm: BackupViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val late by remember { LateReminders.observe(context) }.collectAsStateWithLifecycle()
    val lines = state?.lines
    val actions = EntryActions(vm::markDone, vm::skip, vm::postpone, vm::undo, vm::cancelOneOff, vm::addOneOff, vm::setContainerFinished,
        { occurrenceId -> state?.finishedCards?.contains(occurrenceId) == true }, { id -> lines?.firstOrNull { it.item.id == id }?.stock ?: 0.0 })

    BackHandler(enabled = subPage != null) { subPage = null }
    BackHandler(enabled = subPage == null && route.isNotEmpty()) { route = backOf(route) }
    BackHandler(enabled = subPage == null && route.isEmpty() && tab != AppTab.TODAY) { tab = AppTab.TODAY }

    if (subPage == null && route.isNotEmpty()) {
        CompositionLocalProvider(LocalDayStart provides dayStart) { RemindersRoute(route, lines, state?.withHistory.orEmpty(), vm, notify) { route = it } }
        return
    }

    CompositionLocalProvider(LocalDayStart provides dayStart) {
        when (subPage) {
            SubPage.BACKUP -> BackupScreen(backupVm) { subPage = null }
            SubPage.RESTORE -> RestoreScreen(backupVm) { subPage = null }
            SubPage.DAY_START -> DayStartScreen(dayStart, { vm.setDayStart(it); subPage = null }) { subPage = null }
            SubPage.SNOOZE -> SnoozeScreen(snooze, vm::setSnoozeMinutes) { subPage = null }
            SubPage.APPEARANCE -> AppearanceScreen(theme, onTheme) { subPage = null }
            SubPage.PERMISSIONS -> PermissionsScreen { subPage = null }
            SubPage.ABOUT -> AboutScreen(appVersion) { subPage = null }
            SubPage.ADVANCED -> AdvancedScreen { subPage = null }
            SubPage.DELETED -> DeletedScreen(
                state?.archived.orEmpty(), state?.archivedStats.orEmpty(), state?.withHistory.orEmpty(),
                // Its page, which offers to give it a rhythm again
                onRecover = { item -> vm.recoverItem(item.id) { tab = AppTab.REMINDERS; subPage = null; route = "detail/${item.id}/new" } },
                onDelete = { vm.deleteItem(it) },
            ) { subPage = null }
            SubPage.ONE_OFF -> OneOffScreen(
                lines.orEmpty(), state?.day ?: java.time.LocalDate.now(),
                { id, q, at ->
                    vm.addOneOff(id, q, at) { row -> notify("Ajout enregistré") { vm.cancelOneOffRow(row) } }
                    subPage = null
                },
            ) { subPage = null }
            null -> Scaffold(bottomBar = { BottomBar(tab) { tab = it } }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
                androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
                    when (tab) {
                        AppTab.TODAY -> TodayScreen(
                            state, actions,
                            onOpenReminders = { tab = AppTab.REMINDERS },
                            onOpenItem = { route = "detail/$it" },
                            onAddOneOff = { subPage = SubPage.ONE_OFF },
                            late = late,
                            onOpenPermissions = { subPage = SubPage.PERMISSIONS },
                            onDismissLate = { LateReminders.dismiss(context) },
                        )
                        AppTab.HISTORY -> HistoryScreen(
                            state, vm::rowsBetween, vm::oneOffsBetween, actions,
                        )
                        AppTab.REMINDERS -> RemindersScreen(
                            lines, { route = "item/0" }, { route = "detail/${it.item.id}" },
                        )
                        AppTab.MORE -> MoreScreen(
                            theme, persistent, onPersistent, onDayStart = { subPage = SubPage.DAY_START },
                            snooze = snooze, onSnooze = { subPage = SubPage.SNOOZE },
                            onBackup = { backupVm.resetExport(); backupVm.refreshCurrent(); subPage = SubPage.BACKUP },
                            onRestore = { backupVm.resetRestore(); backupVm.refreshCurrent(); subPage = SubPage.RESTORE },
                            onAppearance = { subPage = SubPage.APPEARANCE },
                            onPermissions = { subPage = SubPage.PERMISSIONS }, onIntro = onReplayOnboarding, onAbout = { subPage = SubPage.ABOUT },
                            onAdvanced = { subPage = SubPage.ADVANCED }, scroll = moreScroll,
                            deleted = state?.archived?.size ?: 0, onDeleted = { subPage = SubPage.DELETED },
                        )
                    }
                }
            }
        }
    }
}

/** Full-screen pages of the "Rappels" tab: item detail, item form, schedule form. */
@Composable
private fun RemindersRoute(route: String, lines: List<ItemLine>?, withHistory: Set<Long>, vm: AppViewModel, notify: (String, () -> Unit) -> Unit, go: (String) -> Unit) {
    val p = route.split("/")
    val itemId = p[1].toLong()
    val line = lines?.firstOrNull { it.item.id == itemId }

    // The item was deleted (or is not loaded yet): back to the list once the data is there.
    if (itemId != 0L && line == null) {
        if (lines != null) androidx.compose.runtime.LaunchedEffect(route) { go("") }
        return
    }

    when (p[0]) {
        "item" -> ItemFormScreen(
            existing = line?.item,
            existingNames = lines?.map { it.item.name }?.toSet().orEmpty(),
            onCreateList = { vm.createReminders(it) {} }, // created with the item, which then opens
            onBack = { go(backOf(route)) },
            onSave = { item, stock ->
                if (line == null) vm.createItem(item, stock) { go("detail/$it/new") }
                else { vm.updateItem(item); go(backOf(route)) }
            },
        )
        "schedule" -> {
            val scheduleId = p[2].toLong()
            ScheduleFormScreen(
                item = line!!.item,
                existing = line.schedules.firstOrNull { it.schedule.id == scheduleId },
                onBack = { go(backOf(route)) },
                onSave = { schedule, times -> vm.saveSchedule(schedule, times); go(backOf(route)) },
                onDelete = { vm.deleteSchedule(it); go(backOf(route)) },
            )
        }
        else -> ItemDetailScreen(
            line = line!!,
            onBack = { go("") },
            onEdit = { go("item/$itemId") },
            onDelete = {
                val id = line.item.id
                vm.archiveItem(id, true); go("")
                notify("« ${line.item.name} » supprimé") { vm.archiveItem(id, false) }
            },
            hasHistory = itemId in withHistory,
            onDeleteForever = { go(""); vm.deleteItem(line.item) },
            onAddSchedule = { go("schedule/$itemId/0") },
            onEditSchedule = { go("schedule/$itemId/${it.schedule.id}") },
            onToggleSchedule = { sw, on -> vm.setScheduleActive(sw, on) },
            onPurchase = { vm.purchase(itemId, it) },
            onAddPackage = { vm.addPackage(itemId) },
            onCorrectStock = { vm.correctStock(itemId, it) },
            justCreated = p.getOrNull(2) == "new",
        )
    }
}
