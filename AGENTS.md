# AGENTS.md

What to know about the app before touching it. The app UI, the end-user docs and the conversations with the maintainer are in **French** (with proper accents); commits and this file are in English. French UI strings are quoted as-is.

## The app in short

**T'as pensé à ?** ("Did you remember?"): an Android app for recurring reminders with confirmation ("done / postpone / skip"), stock tracking with a running-out alert, and a calendar history. First use case: medication. Other cited uses: contact lenses, pet food, filters, vitamins, pet dewormer.

- Promise: reminders that ask whether it's done, and that watch what is running out.
- Offline, no account, no analytics: no data leaves the phone.
- Free, no ads, **GPLv3 or later**. Copyright © 2026 Gilles Grandou, public contact `gilles.apps@grandou.net`, source at <https://github.com/ggrandou/rappels> (all three shown in "À propos" and `README.md`). Whoever gets an APK must be able to get its exact source: tag every published version.
- Package id: **`net.grandou.rappels`**. It becomes final at first publication: Android would treat another id as a different app, with no data transfer. Never change it afterwards.
- Dev builds: on any git branch but `main`, `app/build.gradle.kts` adds the `.dev` suffix (`net.grandou.rappels.dev`), the label "[dev] T'as pensé à ?" and a yellow icon background `#FFD600` (`src/devBranch/res`, outside the graphic charter on purpose), so both versions can be installed on one phone, each with its own data, permissions and reminders. A detached HEAD or a build without git gets the real id. Rebuild after switching branches.

### Why this name and positioning

The previous version ("Mes Médocs", `net.grandou.medocs`) was rejected by Google Play because it was declared in the "Medical" category (reserved for organization accounts; the developer account is individual and can't be converted). The function did not change; only the presentation became generic. Chosen Play category: **Tools**.

**Name**: "T'as pensé à ?" (`@string/app_name`): memorable, warm, it describes the service (it is the question the reminder asks) and contains nothing medical. Play title (30 characters max, sober punctuation): **"T'as pensé à ? Rappels"**, the word "Rappels" providing the keyword. Rejected: "J'ai pensé à", "Pas d'oubli", "Pense-bête", "Nœud au mouchoir", "Rappel & Stock". Known reservation: the informal "tu" suits an older audience less, yet they are a natural target; the descriptions compensate by staying neutral.

**Target and pitch** (maintainer's decision): the app is presented and published as a general reminder app (category Tools), **without a focus on medication**: it is one example among others (home, car, pets, contact lenses…). What sets the app apart: reminders with confirmation, stock tracking, no data leaves the phone, history calendar, encrypted backup chosen by the user.

**Honesty rule**: the app keeps a search in the public drug database (BDPM), a box scanner and a medical warning. The listing and the texts must not hide this: a mismatch between the listing and the content falls under Play's "misleading metadata" policy (risk of account suspension, far worse than a rejection).

### Out of scope, do not add

Medical advice, analysis of the type of drug, interactions, dosage or posology: this would push the app into medical-device qualification. A warning must remain displayed in the app (onboarding and "À propos").

## Current state

Rebuilt from a new start: tracking, reminders, history, backup and the helps to add a reminder all work. Not in production yet: a Play closed test is running (started by 2026-12-14), with 0.9.3 (`versionCode` 4, tag `v0.9.3`, first under our own signing key) published to it; 0.9.4 (`versionCode` 5, tag `v0.9.4`, reworded onboarding and listing) followed; 0.9.5 (`versionCode` 6, tag `v0.9.5`, camera first when adding a reminder, captioned icons on the photo screen) followed; 0.9.6 (`versionCode` 7, the "Ajouter" button kept when every reminder is archived) is the next upload (0.9.1 has the same content as 0.9.2 but Play added its license check to it: not to be released). Listing in `play/` (see "Planned next steps").


- 4 bottom tabs: **Aujourd'hui**, **Historique**, **Rappels**, **Plus** ("Rappels" is the chosen name for the former "Médicaments" tab: the list of what is tracked).
- **Archiving first, deletion only from the archive**: the detail screen's trash button ("Archiver") sets `item.archived` (no ringing or alerts, hidden from the list). "Rappels" has an "Afficher les archivés (n)" button, hidden by default; each archived row shows its number of intakes with first and last day (`intakeStats`, "done" answers only), and touching it offers "Restaurer" or "Supprimer définitivement" (confirmation spelling out that history and stock go too). What an archived item took stays in "Historique" and "Aujourd'hui": only days with a journal row show up (`buildHistoryDay`), its schedules plan nothing. Maintainer's rule: what was taken was taken, so deleting is never the default path. An archived item's cards are read-only (no "Modifier", no "Annuler"): restore it to change them.
- **Rappels** works end to end and stays generic (no assumption on what is tracked): list (items running low first, in amber), item detail (next reminder, stock card with add / correct, rhythms with pause switch), item form (name, free unit, stock tracking, lot size, alert thresholds), schedule form (4 rhythm kinds, times with quantities, period, live summary). Navigation is a text route in `ui/Root.kt`; data comes from `AppViewModel`.
- **Aujourd'hui** works: today's planned occurrences and one-off entries in a single time-ordered list (no grouping by state: an answered card keeps its place), with Fait / Reporter (30 min by default, "Durée du report" in "Plus", `Settings.snoozeMinutes`) / Ignorer, then Modifier on an answered card (drops the answer so it can be given again), and an amber card for items running low (no date or progress header; a drawing marks a day fully answered). An unanswered occurrence stays "En retard" (orange) all day and only becomes "Manqué" the next day (days start at the day start, 04:00 by default); the alarm engine writes the `MISSED` rows at day change. A floating "Entrée hors planning" button records a one-off ("extra") entry (item, quantity, time; `Repository.recordOneOff`, rows with no schedule time and no scheduled date): listed at their time among the planned ones, cancellable, consuming stock like a dose.
- **Historique** works: month calendar in a frame (swipe or arrows to change month: a `HorizontalPager` that follows the finger, neighbouring months composed ahead, always six weeks high; no ring is drawn before the journal is read). Each day is a ring with one slice per planned reminder, colored by its state (status tones; neutral for upcoming), then one blue slice per one-off intake. Dashed ring = upcoming day the stock will not cover (`lacksStock`, from `ItemLine.coverage`). Today is circled, the selected day is a filled disc inside the ring. Below: the day's list and a "Modifier ce jour" screen with the same cards and answers as "Aujourd'hui" (shared in `ui/EntryCards.kt`; "Reporter" only for today) plus adding a one-off on a past day. `buildDay` (pure, in `ui/TodayModel`) gives the state of any date: on a past day an unanswered occurrence counts as missed; the history is derived from the current schedules, so editing a rhythm changes the past planning.
- **Alarm engine** (`reminders/`, pure part in `engine/AlarmPlanner`): `ReminderEngine.sync` is idempotent and driven by the database state, not by events. It (0) deletes the `MISSED` rows of today and later (written while the clock was set forward, then back), (1) writes `MISSED` for past occurrences left unanswered (window: since the last run, 31 days max), (2) posts or removes the notification of every occurrence waiting for an answer, (3) raises one low-stock alert per item per day, (4) arms the single alarm (next occurrence, end of a postponement, or the day change, see "Day start" below). Called by the alarm, by `ReminderReceiver` (boot, `TIME_SET`, `TIMEZONE_CHANGED`, app update, exact-alarm permission change), after every data change (`AppViewModel.write`, restore) and in `MainActivity.onResume`. Notification buttons Fait / Reporter / Ignorer go through `NotificationActionReceiver`, same `Repository` as the screens. **Persistent reminders** (setting in "Plus", on by default, `Settings.persistentReminders`): ongoing notification put back by `deleteIntent` + sync if swiped away; off: ordinary notification, shown once (`notified` set in the `engine` prefs) and dismissed for good when swiped. Validated on the Galaxy S8 (Android 9, API 28): reboot (alarm re-armed and notifications reposted, but only about 2 minutes after boot, `BOOT_COMPLETED` being late on this slow phone), and a real alarm firing in forced deep Doze with the process dead and the screen off (fired on time, ongoing notification with 3 actions). Observed, unexplained: in Doze, the alarm armed right after one that just fired was pushed from midnight to 00:03:13 (back to 00:00:00 outside Doze). Also validated on the S8 (clock and time zone set from adb with `service call alarm`): time zone change (Paris, London, Tokyo: alarm re-armed at the same wall-clock time), clock jumps (alarm fires at 08:30 after a jump to 08:29:30; jump to the next day marks the day's occurrences `MISSED`, though the stale notification took about a minute to disappear) and battery saver (`settings put global low_power 1`: alarm fires on time). Validated on the Galaxy S23 Ultra (Android 17, API 37; adb needs `screencap -d <display id>` because an external display is attached): alarms firing in forced deep Doze with the process killed and the screen off (01:26 and 01:28 on time, ongoing notifications, next alarm re-armed at midnight), the end of a postponement firing in forced deep Doze with the process dead (notification reposted at 01:59:39), the three notification buttons (Fait: stock -1; Reporter: `SNOOZED` for 30 min with the alarm re-armed; Ignorer: `SKIPPED`, no stock change; notification removed each time), the low-stock alert, a one-off entry (stock -1, blue slice) and the "Historique" screen (missed days, ring colors, dashed days). Not yet validated: vendor battery management (Samsung "deep sleeping apps", a manual setting that acts over several days and cannot be simulated from adb). Swiping away a persistent notification was tested by hand on the S23: it comes back (an adb swipe did not dismiss it).
- **Late reminder warning**: every sync stores the next expected reminder (possibly days ahead, not just the armed alarm) and, at its start, reports it if overdue by more than 15 min (`engine/LateDetector`, pure; `reminders/LateReminders`). Both the wall clock and `elapsedRealtime` must agree (clock changes) within the same boot (`BOOT_COUNT`); nothing is watched without notifications or exact alarms. An amber card on "Aujourd'hui" then leads to "Autorisations", where the battery row stops being optional, until "Fermer" or the exemption. A switch in "Autorisations" ("Ignorer les retards", off by default, hidden once exempted and in the onboarding) stops the warnings. A force stop is reported too. Detected only after the fact. Card, link, "Fermer" and clearing by the exemption checked on the S8 with an overdue expected reminder written into the prefs; **a real vendor delay is not validated** (cannot be triggered from adb).
- Pure, JVM-tested logic: `engine/RecurrenceEngine` (occurrences, next occurrence), `engine/StockCalculator` (coverage, stock level), `ui/TodayModel` (state of today's occurrences), `ui/Format` (French display).
- **Day start** ("Début de journée" in "Plus"; `Settings.dayStart`, any time to the minute, 04:00 by default; pure rule in `engine/LogicalDay`): times before it are listed with the day before, after its evening ones, and that day is only over at the day start (late until then, then "Manqué"; postponements cross midnight; low-stock alert, stock coverage, calendar and one-off entries follow the same days). **Stored dates and times, schedule entry and ringing times stay the real ones** ("Mondays at 02:00" rings in the night from Sunday to Monday and is listed on Sunday): journal rows are keyed by the real date, so a day's rows may carry two dates, and anything filtering rows by date must go through `LogicalDay` (e.g. `AlarmPlanner.notOver`). "Prochain rappel" texts use real dates. Cards on their next real date say so (`nextDayLabel`: moon and "Nuit de dimanche à lundi" before 06:00, otherwise "Le lendemain (lundi)", for night workers). The setting has its own full screen like the others (`DayStartScreen`): standard time picker, an example sentence that follows the choice, saved by "Enregistrer" only (intermediate values must not reach the engine). The setting is not part of the backup. Unit-tested (`LogicalDayTest`). Day change at 04:00 validated overnight on the S8 (real clock, forced Doze with a simulated unplug, process killed): nothing missed at midnight, a reminder postponed across midnight came back, unanswered ones stayed late until 04:00, then became `MISSED` and lost their notifications, stock unchanged; the next day's 04:20 was then notified. In that run, after the end of the postponement (on time), the 4 following alarms (02:00, 03:40, day change, 04:20) all started the app 3 min 14 s late, and `dumpsys alarm` showed the shifted time although the code asks for the exact one (an alarm re-armed from the foreground in the morning, out of Doze, showed the exact time). Same kind of shift as the 00:03:13 noted in "Alarm engine", seen before this feature; cause unknown, not compared with `main`, not tried really unplugged without forced Doze.
- **Autorisations**: notifications and exact alarms are required; the battery exemption is **optional** (`Permission.optional`: neutral row, not counted as left to do). The maintainer's S23 missed no reminder in over two weeks without it; an app left unopened for days (vendor sleeping apps) is still not validated.
- **Plus**: Sauvegarder and Restaurer (encrypted file chosen by the user; restore previews the content, asks confirmation, and also reads v1 "Mes Médocs" files, see `docs/schema.md`, which no user-facing text mentions (maintainer's choice; only two people used v1); an optional "Mémoriser le mot de passe" switch on both screens, off by default, keeps the password in clear in the app settings, a deliberate choice since the database is not encrypted either: saved only once it has worked, forgotten as soon as the switch is turned off; code in `data/Backup*.kt`, `ui/Backup*.kt`), Apparence (system / light / dark, stored in `SharedPreferences`), Autorisations and À propos (placeholder text).
- **Stock modes** (`Item.stockMode`, database version 4, backup format 3; `ui/StockText.kt`): a user's idea (a cream or drops cannot be measured, counting tubes is easier). `UNITS` (default): stock in the item's unit, and **boxes derived from it, never stored** (boxes = stock ÷ lot rounded up, so an opened box counts: "3 boîtes, dont 1 entamée (14 comprimés) · 74 comprimés en tout", `stockText`, pure and tested; needs "Quantité par lot"). `CONTAINERS`: the unit is the container itself (tube, flacon, pot…), a reminder takes nothing from the stock (`Repository.align`, `StockCalculator`: no coverage, only `thresholdUnits`, proposed as 2 so that one left warns), no quantity asked in rhythms or one-off entries, and the stock card and the **today's cards** of such an item have an "Un tube terminé" button (`Repository.finishContainer`, never below zero; independent of "Fait", which answers the reminder; not shown on other days of "Historique"). The mode is chosen in the item form's "Comment compter ?" step (also when editing; switching moves the unit and threshold to the new way if untouched, the stock number is not converted). The drug database proposes it: `scripts/build_bdpm.py` adds a last field (tube, flacon or pot) when a box holds a measure of one such container (2 583 boxes of 17 220: Multicrom, econazole cream and powder…), and choosing the product fills the form in `CONTAINERS` mode, one per box. Boxes counted in units (tablets, sachets, syringes, ampoules) are unchanged. Gender of "entamée" / "terminée" follows the name's ending (`StockText`). Drops are not counted one by one even if the notice allows an estimate (Multicrom: about 32 drops per ml, 0.031 ml). Checked on the S8 (Multicrom typed, created by container, button, amber "Stock bas"); not checked: switching mode when editing, the S23.
- **Icon library** (`ui/ItemIcons.kt`, `ui/IconPicker.kt`): the user can pick one of 143 drawings in 8 categories (medication forms, health, pets, home appliances, food, outdoors, vehicles, misc) from the item form (creation: first step); the initial stays the default. Shown in the "Rappels" list, the item detail and the day cards (only when chosen there). Stored in `item.icon` as a stable key (never rename or reuse one; an unknown key shows the initial). An icon is only proposed from a photo or from a drug database product the user chooses, and can always be changed; nothing else guesses one, and `form` (v1 restores) is not mapped to one. Drawings are `drawable/ic_item_<key>.xml`: Material Design Icons (Pictogrammers, `@mdi/svg` 7.4.47, Apache 2.0, notice in `assets/licenses/` and credit in "À propos"), except seven of our own for medication forms (tablet, sachet, oral stick, vial, inhaler, tube, suppository), solid 24 dp like the others. Picker and screens checked on the S8.
- Adaptive icon, monochrome variant (Android 13+ themed icons), notification icon.
- Graphic charter and dark theme, with a contrast test.

- **Adding from a photo** (`recognize/`, `ocr/`, `ui/CaptureScreen.kt`, `ui/BoxPhoto.kt`): the first step of "Nouveau rappel" has a large "Ajouter automatiquement avec la caméra" button on top, then an "Ajouter manuellement" section (name and icon). A CameraX preview (`CAMERA` permission, asked at that moment; manual entry always possible) runs three offline readers: barcodes / QR / Datamatrix (ZXing, every frame; a linear barcode counts only once read twice within a few pictures (on a photo, once more on a reduced copy), and UPC-E is not read, after an unexplained 8-digit code appeared on the S23 with no barcode in view: `CodeConfirmation`), image recognition against the icon library (TinyCLIP ViT-40M/32, ONNX Runtime) and OCR (Tesseract). **One screen** (`PhotoScreen`), where **recognizing never stops the camera** (maintainer's rule: only a user action does): the live view on top (icon buttons for the lamp and the camera) fills the fields below as it reads (`LiveFindings`, pure: a name must be sure, confidence ≥ 80, or read twice in a row; every icon seen piles up for as long as the view is live, in the order seen; an empty reading erases nothing). Touching the name, an icon, the quantity or "Choisir les mots sur la photo" freezes the last picture read; the camera button takes a sharper photo instead; frozen, it brings the live view back with a fresh reading, keeping nothing of the previous try but the name the user gave (icon choice, quantity and code are dropped; maintainer's report). Fields: name (biggest words, `ocr/BoxGuess`), proposed icons (captioned as in the icon picker; the best one preselected from score 0.45, or the one of the written contents), quantity per lot and unit ("30 comprimés"; **strengths and posology are never read as contents**), code (stored in `item.reference`, shown in the form with "Retirer", replaced or cleared by the next photo used; looked up in the drug database for French drug boxes (see below)), then "Annuler" / "Utiliser". Pictures stay in memory only, nothing is written to disk. The screen's state is held by `PhotoSession` (a `ViewModel`), so turning the phone keeps what was recognized; put any new state there, not in `remember`.
  - **Frames over the live picture** (`ui/Detections.kt`): each engine shows where it has just seen something (`Marks`, areas as fractions of the upright picture, `recognize/Area`): amber around a code ("Code", or the product name), thin white around the words read with confidence ≥ 60, amber "Nom" around those that fill the name field. Image recognition **does not locate** objects (whole-picture classification): white corners show the center square it looks at, labelled with its best guess. A frame goes when its engine stops confirming it (0.7 s for codes, 4 s for the others), and only the code stays framed once a product is found. No frames on the frozen photo. Overlay and analysis rely on preview and analysis both being 4:3. Validated by the maintainer on the S8 and the S23.
  - **Datamatrix on drug boxes** is often printed as separate light dots on a dark flap: ZXing's local threshold (`HybridBinarizer`) missed a real one that `GlobalHistogramBinarizer` read, and only one way up. `BarcodeReader` therefore retries 2D codes with the global threshold in the four orientations (checked on a screen capture of that box from the S23; `src/testBarcode` reproduces it with blurred, grainy dots).
  - **Drug database** (`Engine.DRUGS`, key `bdpm`; the extract's last field names the container counted instead of the amount, see "Stock modes"): **an engine of its own, not tied to the barcode reader** (maintainer's requirement), with three entry points. Text ones only **propose** products (`ui/DrugSuggestions.kt`, five at most, pure search in `recognize/DrugIndex`, the file being loaded in memory at the first search); choosing one identifies the item as a code would (`LiveFindings.picked`). (1) Typed name, on the first step of "Nouveau rappel" (not when editing) and in the photo screen: every word typed must start a word of the name or form. (2) Words read by OCR: the first word of a product name must have been read, and the products agreeing with the most other words and with the contents are kept; exact words only, no correction of reading errors. (3) Code: a 13-digit code (CIP13, the EAN-13 or the Datamatrix GTIN of a French drug box) is looked up in `app/build/generated/bdpm/assets/bdpm/presentations.tsv` (17 220 marketed boxes, 1.8 MB on 2026-12-03, sorted, read linearly). A `Product` (name without the form, amount per box, drawing from the form) found by code or chosen **erases what OCR and image recognition suggested**, earlier and later (maintainer's rule: `Recognition.settled`; the camera keeps running, and the words stay available to pick); amounts read from volumes or ambiguous labels are marked "À vérifier". Only the name, quantity, unit, drawing and code are copied into the item: no strength analysis, substances or advice. The extract is **generated, never committed** (maintainer's rule): the Gradle task `drugDatabase` runs `python3 -I scripts/build_bdpm.py` before the build when it is missing, more than a week old (date in `version.json`), when the script changed, or with `-Prappels.bdpm.update=true`; a failed automatic refresh keeps the existing one with a warning, a requested one fails. Unlike the image model, a same commit therefore does not give the same database. Script tests: `python3 -m unittest discover -s scripts`. Source and date are shown in "Avancé" and "À propos" (Licence Ouverte).
  - **Reminder lists** (`Engine.LISTS`, key `lists`; `lists/`, content in `src/lists/.../Catalog.kt`, UI `ui/ReminderListDialog.kt`): for an object known by its drawing (chosen in the form, or offered on the photo screen) or by its name, "Rappels proposés : …" opens a list of maintenance reminders and stocks (15 objects: coffee maker, water jug, pets, car, contact lenses…). **Nothing is checked in advance**, rhythms are indicative and editable, the first time is one period away, ringing at 09:00. Stock is counted only if the user says how much is left (required for stock-only entries: a tracked item at zero would alert at once). The reminders are created together and stay **independent, not grouped** (maintainer's choice for now). **No entry about taking or giving a medication** (that would be posology), pets included. The catalog is hand-written Kotlin, checked by `ReminderListsTest`. Checked on the S8 from a typed name (three coffee maker reminders created); the maintainer then confirmed it works.
  - **Licences**: what is shipped carries its licence or notice in `assets/licenses/` (one file per component, first line = its title), listed by "À propos" > "Textes des licences" (`ui/LicensesDialog.kt`); the texts of an engine sit in `src/{barcode,ocr,vision}/assets` and follow it. Copied from the upstream repositories at the versions embedded: **refresh them when a library or the model changes**, and add one for any new dependency.
  - **Everything generated or downloaded for the app goes under `app/build/`** (maintainer's rule: `clean` removes it all, including the 340 MB model download; only the shared Gradle and uv caches stay). Never write build products under `src/`.
  - **Engines are optional, at build and run time** (maintainer's requirement; all built and on by default). Interfaces in `recognize/Engines.kt`; each engine's code (and data) lives in `app/src/{barcode,bdpm,vision,ocr,lists}`, replaced by an empty factory from `src/no{Barcode,Bdpm,Vision,Ocr,Lists}` with `-Prappels.<key>=false`, which also drops its library. At run time "Plus" > "Avancé" shows each engine's version under its switch (library versions come from the `val`s in `build.gradle.kts`) and turns them off (`Settings.disabledEngines`, not in the backup); with no picture reader left (the drug database and the lists are not), "Ajouter automatiquement avec la caméra" is hidden. CameraX and the `CAMERA` permission stay even in a build without engines. Debug APK sizes: 108 MB with all, 30 MB without the image model, 16 MB with none. A new engine call must go through these interfaces, or the other builds break.
  - **The image model is generated, never committed** (maintainer's rule: no model binary in git), yet a same commit must give the same model. The Gradle task `visionModel` runs `uv run --locked scripts/build_vision_model.py` before the build whenever an input (`scripts/vision_model.json` pinning the Hugging Face revision, `vision_prompts.json` with English prompts per icon key plus "nothing" prompts, the script, its `.lock`) or a generated file changed; output in `app/build/generated/vision/`, download in `app/build/downloads/`. Needs `uv`, and the network for what is not cached (model about 340 MB). `--update` records the published revision: commit `vision_model.json`. Identical bytes were only observed on the maintainer's PC; elsewhere expect an equivalent model, not necessarily identical. F-Droid will need this step to be examined. Only the image encoder ships; MatMul weights are 8-bit. TinyCLIP 8M (9 MB) was tried and is much less accurate. Coffee makers and cluttered pictures are weak.
  - **ONNX Runtime is pinned to 1.28.0**: the 1.29.0+ Android packages add `INTERNET`, `ACCESS_NETWORK_STATE` and a telemetry initializer. The manifest removes both permissions (CameraX's dependencies ask for the network state) and the Gradle task `check<Variant>Offline` fails the build if they or any "telemetry" come back. Check the AAR before any upgrade.
  - Native libraries are limited to `arm64-v8a` and `armeabi-v7a`; the debug APK is about 108 MB (release with R8: APK 98 MB, bundle 66 MB).
  - Validated: on the S8, the three readers on known pictures through a temporary instrumented test (image scores close to the PC ones, about 0.25 s per frame once warm; OCR about 1.3 s; barcode and QR under 0.1 s), and the screens (permission, preview, torch, manual shutter, retake, cancel). **Not validated: continuous filling with real objects**; the thresholds are untuned.
- **Onboarding** (`ui/Onboarding.kt`): start-up carousel of 5 pages (presentation, first steps, tips, medical warning that must be accepted, settings that make reminders reliable). `ONBOARDING_VERSION` shows it again after a major change, `WARNING_VERSION` asks to accept the warning again after a material rewording; it can be replayed from "Plus". Its texts are still to be reworded (next steps).

Everything else (databases behind other barcodes) remains to be done. The **complete v1** is on the `v1_medocs` branch: use it as an example, without copying everything verbatim (`git show v1_medocs:<path>`). Its `CLAUDE.md` details its decisions.

## Repository layout

```
android/                  Gradle project (app module), gradlew wrapper
  app/src/main/kotlin/net/grandou/rappels/   code: data/ (Room, backup), engine/ (pure rules), reminders/ (alarms,
                                             notifications), recognize/, ocr/, lists/ (helps to add), ui/
  app/src/{barcode,bdpm,vision,ocr,lists}/   the optional engines (src/no<Engine>/: their empty replacements)
  app/src/main/res/                          icons, themes, strings
  app/src/test/, app/src/testBarcode/        JVM tests
docs/confidentialite.md   privacy policy (published with docs/index.md)
docs/schema.md            user database schema (tables, recurrence types); keep it in sync with the Room entities
play/fiche-fr.md          Play listing texts (French)
scripts/build_bdpm.py     downloads the drug database extract (run by the build)
scripts/build_vision_model.py  generates the image recognition model (run by the build)
scripts/install-deps.sh   installs JDK 21 and the Android SDK without Android Studio
README.md                 description and build commands
```

Local files never committed: `android/local.properties` (SDK path), `android/keystore.properties`, `*.jks`, `*.keystore`, `build/` directories.

## Build

Details in `README.md`. The essentials, from `android/`:

- `./gradlew assembleDebug`: debug APK; `./gradlew testDebugUnitTest`: tests; `./gradlew clean`.
- **`installDebug` installs on every connected device.** To target one: `ANDROID_SERIAL=<serial> ./gradlew installDebug`. It does not launch the app.
- Pinned versions: Gradle 8.13, AGP 8.13.2, Kotlin 2.2.10, JDK 21 (code compiled for Java 17), `compileSdk` and `targetSdk` 36, `minSdk` 26. The Compose BOM is pinned to `2025.12.00`: newer versions require platform 37 (not installed) and a newer AGP.
- `./gradlew assembleRelease` (APK) and `bundleRelease` (Play) are signed when `android/keystore.properties` exists, unsigned otherwise. Release builds go through R8 (shrinking, obfuscation, resource shrinking): Play requires at least 25 % of each for apps with more than 10 MB of DEX, from 15 February 2027 (0.9.0, built without it, was flagged; DEX went from 31.7 to 4.4 MB). `app/proguard-rules.pro` keeps the ONNX Runtime and Tesseract classes, which their native code looks up by name and which ship no rules: **a new library with native code or reflection may break in release only**, and engine failures are silent (logcat tag `Recognize`), so test a release build on a phone. The signing key belongs to the user: never generate it, never commit it. **One key of our own** (`rappels.jks`, RSA 4096, certificate SHA-256 `F3:4C:93:DD…`) is both the Play app signing key and the upload key (given to Play on 2026-12-14, replacing Google's app key and the v1 upload key; maintainer's decision, so that a GitHub APK and the Play version can update each other). Versions up to 0.9.2 were delivered signed with Google's key: whoever has one must back up, uninstall, reinstall and restore. Play refuses an upload key **reset** to the app signing certificate, so a lost or separate upload key needs another one. Checked on the universal APK of 0.9.3 downloaded from Play: signed by our key only (schemes v2 and v3, RSA 4096; nothing shows a hybrid post-quantum signature), no license check added, same permissions as the local build. **Keep Play's automatic protection off**: it injects a proprietary license check (`com.pairip`, `CHECK_LICENSE`) into the app; check the APK downloaded from the App bundle explorer after a change in the console.

## Graphic charter

Single source of colors: the icon, i.e. five colors defined in `ui/Palette.kt` (`IconColors`). Every UI color is one of these five or a derived shade (darker or lighter, same family) when contrast requires it; no other brand hue.

| Name | Value | In the icon |
|---|---|---|
| Blue | `#1F6F8B` | background |
| Amber | `#FFB300` | box text, badge ring |
| White | `#FFFFFF` | front face, bubble |
| Top | `#D9E8EE` | top of the box |
| Side | `#B9D2DC` | side of the box |

### Roles

| Role | Light | Dark | Use |
|---|---|---|---|
| Primary | Blue | `#7FC3DD` | buttons, active tab, section titles |
| Primary container | Top | Blue | icon badges, tab indicator |
| Secondary container | Side | `#2F4753` | emphasized neutral elements |
| Accent (tertiary) | `#825500` (dark amber) | Amber | stock alerts, things to look at |
| Accent container | Amber | `#633F00` | alert badge, "to do" badge |
| Background, surface | `#FBFCFF` | `#141D21` | backgrounds |
| Error | `#BA1A1A` | `#FFB4AB` | errors, deletion |

Text on Blue is white (5.67:1); on Top, Side or the light secondary container, `#0C2F3D` (about 11:1); on Amber, `#1A1C1E` (9.5:1). The `surfaceContainer*` roles are defined one by one in `Palette` (otherwise Material derives them from its purple default).

### Dark mode

Surfaces are the icon blue, heavily darkened (same hue, about 200°), never a neutral grey nor pure black; accents are a lightened blue and the icon's amber as is. Same hierarchy as light: blue = structure, amber = attention.

- Surfaces: background `#141D21`, dim `#0F171B`, bright `#323C40`; containers from lowest to highest `#0E1519`, `#192226` (cards), `#1D272B`, `#283236`, `#333D41`; text `#E1E6E9`.
- Surface variant `#3A4850` (text `#BFC8CE`), outline `#899298`, dividers `#3A4850`.
- Primary `#7FC3DD` (text `#0C2F3D`); primary container Blue (white text); secondary `#B5C9D7`; secondary container `#2F4753` (Side text); accent Amber (text `#1A1C1E`); accent container `#633F00` (text `#FFDDB3`).
- Error `#FFB4AB` (text `#690005`), error container `#93000A` (text `#FFDAD6`); inverse surface `#E1E6E9` (text `#2B3338`).
- Elevation is read through surface lightness, not shadows. The window background in `values-night/colors.xml` equals the palette background (no light flash at launch).

### Status tones (documented exception)

Cards carry a semantic status tone, outside the icon's five colors (`Palette.statusLight` / `statusDark`, `ui/StatusStyle.kt`). They are the only non-icon hues allowed, they never serve as brand colors, and the status is always written and paired with an icon.

| Tone | Light (bg / text) | Dark (bg / text) | Use |
|---|---|---|---|
| done (green) | `#CDEBD3` / `#00210C` | `#1E4D2B` / `#CDEBD3` | "Aujourd'hui" card: done |
| snoozed (yellow) | `#FFF3A0` / `#221B00` | `#5E4B00` / `#FFF3A0` | postponed |
| late (orange) | `#FFCF99` / `#2E1500` | `#703B00` / `#FFE0C2` | waiting for an answer, time passed |
| danger (red) | `#FFB8B0` / `#410002` | `#93000A` / `#FFDAD6` | skipped, missed; "Rappels" card out of stock |

"Rappels" cards by stock: OK = neutral (`surfaceContainerLow`), low = amber (accent container), out = red (danger). Contrast of every tone is at least 7:1, checked by `PaletteTest`.

### Rules

- **Amber is never a text color on a light background** (1.79:1 on white): use it as a fill with dark text, or as text on a dark background. Forbidden as text: Amber on White (1.79), Amber on Blue (3.16), Blue on Side (3.59).
- Amber flags what needs attention (low stock); blue structures the interface. Do not swap them. Out of stock is red (status tone `danger`).
- No dynamic colors (Material You): the identity follows the icon on every phone.
- Information is never conveyed by color alone: always paired with an icon or text.
- WCAG AA contrast (4.5:1) of both modes is checked by `PaletteTest`: rerun it after any change to `Palette.kt`.
- Typography: system font and Material 3 scale, no bundled font. Circular 40 dp icon badges, 48 dp minimum touch targets, sizes in `sp` (respect the user's font size).

### Icon

A white **elongated** box with volume, two amber text lines, and in the foreground, straddling the bottom right, a check mark in a white bubble ringed with amber. 108 × 108 viewport, background `#1F6F8B`:

| Element | Geometry and color |
|---|---|
| Front face | rectangle x 21–71, y 34–66, white |
| Top | parallelogram (21,34) (27,28) (77,28) (71,34), Top |
| Side | parallelogram (71,34) (77,28) (77,60) (71,66), Side |
| Text | title x 27, y 40, 26 × 6; line x 27, y 51, 22 × 3; amber. Two lines only: a third one was removed |
| Ring, bubble | circles centered (70,66), radii 17 (amber) and 13.5 (white) |
| Check | blue polygon centered on the badge |

The whole drawing is **scaled to 85 %** around the center to fit inside Android's round or squircle mask (farthest point from the center: 38.6 before scaling, 32.8 after, for a safe zone of radius 33).

- **Monochrome** (Android 13+): a single color, top at 65 % opacity and side at 45 %, text cut out of the front face, **transparent gap of radius 17** around the badge (a `clip-path` whose hole is drawn in the opposite winding), check cut out of the disc.
- **Notification** (24 dp): same drawing cropped to the 21–87 zone, not scaled. The two text lines tell the box apart from a plain rectangle: keep them.
- Files: `ic_launcher_foreground`, `ic_launcher_monochrome`, `ic_notification`.
- Rejected: v1's two-tone pill ("too medical"; it may serve as a drug-type icon inside the app), the thought bubble with a check (evokes neither stock nor intake), the tall box with text (reads as a document).
- Open: real rendering on a physical phone (round launcher, themed mode, small notification), badge spacing and top/side tint variants.

## Technical decisions to carry over from v1

- **Platform**: Android only, Kotlin + Jetpack Compose (Material 3). Flutter and iOS were dropped: alarm reliability comes first.
- **100 % local**: do not declare the `INTERNET` permission, do not add network dependencies, analytics or Google Play Services (F-Droid compatibility, trust around health data).
- **Reminders**: `AlarmManager.setExactAndAllowWhileIdle`, a single alarm armed at a time (the next one). A `BroadcastReceiver` reschedules on `BOOT_COMPLETED`, `TIMEZONE_CHANGED`, `TIME_SET`. Main technical risk: validate on a real phone (reboot, battery saver, clock changes, aggressive vendor battery management).
- **Persistent reminder**: non-dismissable notification (`setOngoing`) that reappears until the occurrence gets an answer. An occurrence without answer stays late all day and becomes "missed" the next day; "Reporter" (postpone) = 30 min.
- **Two separate databases**: the BDPM database (read-only, embedded in assets, replaceable at each release) and the user database (Room). BDPM info is **copied** into the user's entry, with no foreign key. Fully manual entry always possible.
- **Stock is never stored**: it is the sum of movements. A cancelled or skipped intake gives stock back with no drift. Future occurrences are derived from schedules, not stored.
- **Local "wall-clock" times** (`LocalTime`, `LocalDate`): 8:00 stays 8:00 after a clock or time zone change.
- **Backup**: a single encrypted file chosen by the user (PBKDF2 → AES-256-GCM) through the system file picker, with no storage permission and no cloud. Import replaces everything, in one transaction. v1 files stay restorable: keep `BackupJson`'s v1 reader and the `MEDOCS1` magic working. After a restore, the alarm engine rearms the next alarm.
- **OCR**: Tesseract through `cz.adaptech.tesseract4android:tesseract4android` (Apache 2.0, GPL-compatible, fully offline), with `src/ocr/assets/tessdata/fra.traineddata` (`tessdata_fast`, 1.1 MB, also Apache 2.0). The library is only published on JitPack, so `settings.gradle.kts` declares that repository **restricted to this one group** (`includeGroup`): do not widen it. ML Kit text recognition was rejected: it is proprietary (Google ML Kit terms), incompatible with GPLv3 unless a linking exception is added, and F-Droid would refuse it. Lessons: the photo is stored landscape with an EXIF orientation (`RightTop` on the S23), so rotate it before reading (camera frames carry `rotationDegrees`); convert to grayscale first (in colour the page analysis missed large dark titles); use `PSM_AUTO` (word frames on a busy background were better than `PSM_SPARSE_TEXT`); `traineddata` must stay in `androidResources.noCompress` (`openFd` fails on a compressed asset, which silently broke the first version); the debug APK is about 41 MB because the native libraries ship for 4 ABIs (since limited to the two ARM ABIs). Check the merged manifest still has no `INTERNET` after any dependency change.
- **Images**: no box photos fetched from the internet (copyright); an icon stands for the item. Photos taken to add an item are not kept.
- **BDPM**: the public drug database (data.gouv.fr, Licence Ouverte Etalab, credit the source), marketed drugs only, generated by a reproducible script. The number of units per box only exists in the label text: extracted with regular expressions and always editable.
- **Vocabulary**: "Médicament" stays the data-model word for drugs; opening up to other uses does not require renaming it at this stage.

### Known pitfalls (lessons from v1)

- The exact-alarm permission is denied by default since Android 14 and is **reset on every reinstall**. `setAlarmClock` needs the same permission (it is not a permission-free fallback); without it, fall back to `setAndAllowWhileIdle` (inexact). `USE_EXACT_ALARM` is reserved by Google Play for alarm clock and calendar apps.
- **Known limitation, not fixed (to revisit if it becomes a nuisance): an update can drop the reminder notifications.** An update removes them and `MY_PACKAGE_REPLACED` normally brings them back. On the S23 (Android 17), installing over adb while the app was visible (system "package update" placeholder shown), the broadcast was sometimes dropped: 2 of 2 tries on the unchanged code, plus once on the prod app. Never seen with the app in background or its process dead, nor on the S8 (screen state not checked there). The alarm survives (checked once), so the next sync restores the reminder: next alarm (day change at the latest) or app opened; one left unanswered past the day change becomes "missed". Likely a platform race (inferred from logs, few comparable runs): the system relaunches the app before it has finished force-stopping the package. A receiver in a separate process did not prevent it; syncing from `Application.onCreate` was not tried, and would not have helped in the failed run examined (process killed before the notifications were cancelled). Play Store updates are untested. Possible fix, untested: while a persistent reminder waits for an answer, wake at least every 15 minutes. Workaround when deploying: leave the app before installing, or open it afterwards. When testing this, check right before each install that the screen is on and unlocked with the app in front (it sleeps after 2 minutes).
- Test every new API call on an old device: `canScheduleExactAlarms` (Android 12+) and the `POST_NOTIFICATIONS` check (Android 13+) crashed API 28.
- `connectedDebugAndroidTest` **uninstalls the app** at the end (losing permissions and the phone's data) and must be run with `ANDROID_SERIAL` on a dedicated test device.
- Any modified Room entity requires bumping the database version and writing a migration; exported schemas are versioned, and `docs/schema.md` must be updated.

## Distribution

- **Google Play: main channel**, with a generic listing. v1's rejection came from the "Medical" category: the new listing is a **new listing** (an existing listing's package id cannot be changed).
- **F-Droid: later** (no medical category nor organization account, natural audience for an app without internet). F-Droid signs builds itself: an unsigned release suits it.
- Signed APK published on GitHub as a complement, with the user's key, the same as the Play version (see "Build").

### Play listing

| Item | Choice |
|---|---|
| Title | T'as pensé à ? Rappels (22 characters) |
| Category | **Tools**, never "Medical". "Health & Fitness" would have given more visibility but was not chosen |
| Short description (80 characters) | "Des rappels pour ne rien oublier, avec le suivi de ce qu'il vous reste." |
| Full description | `play/fiche-fr.md`: general reminders, medication as one example, the drug database mentioned, not a medical device, no data collected |
| Declarations | If the "health apps" form appears, fill it in honestly: the app is not a medical device |
| Individual account | A recent account probably requires a closed test (about 12 testers for 14 days) before production: check in the console |

**Edge-to-edge notices in the Play console (checked 2026-12-14 on 0.9.3): advisory, nothing to change.**

- "Edge-to-edge may not be displayed for all users": shown for apps targeting SDK 35+. `MainActivity` already calls `enableEdgeToEdge()`. Checked on the S23 (Android 17), portrait and landscape: tabs, onboarding, new reminder form, photo screen, icon picker and licences keep clear of the camera cutout and system bars.
- "Deprecated APIs or parameters for edge-to-edge" (`setStatusBarColor`, `setNavigationBarColor`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`): all four reported locations are inside `androidx.activity`'s `enableEdgeToEdge()` (`EdgeToEdgeApi26`, `29`, `35` and `28`), needed for older Android. Still present in `activity` 1.13.0 and 1.14.0-alpha03, so an upgrade does not remove it. Do not replace `enableEdgeToEdge()` to silence it. Obfuscated names are resolved with the release `mapping.txt`.

If a rejection were about the nature of the app (health features), accept it rather than work around it. The privacy policy is `docs/confidentialite.md` (GitHub Pages, home `docs/index.md`): update it, date included, whenever what the app stores, asks or lets out changes. The listing texts from v1 (`play/` on `v1_medocs`) are to be rewritten with the new wording.

## Working conventions

- **Commits**: in English, in the `topic: subject` format followed by bullet points, **no trailers** (no `Co-Authored-By` or other). Example topics: `app`, `build`, `docs`. Commit only when asked.
- Before changing the palette or the icon, reread the "Graphic charter" section above; afterwards run `testDebugUnitTest`.
- Displayed texts (À propos, warning, listing) are rephrased around "reminders and stock" without ever removing the medical warning.

## Test devices

- Test on **physical phones**, not an emulator: one recent (Android 17, API 37) and one old (Android 9, API 28, close to `minSdk` 26) to catch API-level differences.
- With several devices connected, **always target explicitly** (`adb -s <serial>` or `ANDROID_SERIAL`).
- Before installing or driving a device (tapping, screen capture, uninstalling), make sure it is a test device and not a phone holding personal data; ask when in doubt. Restore any setting you changed.

## Reference

`v1_medocs` branch: the complete previous app (data, reminder engine, BDPM, scan, backup, Play listing, detailed `CLAUDE.md`).

## Planned next steps

1. Finish validating the reminder engine on real phones (reboot, Doze, clock, time zone and battery saver done on the S8; Doze, notification buttons, "Historique" and one-off intakes done on the S23; persistent notification swipe checked by hand on the S23; remaining: vendor battery management, and reboot / clock / time zone on the S23).
2. Full rewording of the texts (onboarding, "À propos", warning).
3. Play closed test (running): at least 12 testers opted in for 14 days in a row, then apply for production access in the console; keep track of the testers' feedback and of what was changed, the application asks for it. Every new upload needs a higher `versionCode`. Use the test to check what is still unvalidated: reminders after a Play Store update, vendor battery management. F-Droid submission later.
