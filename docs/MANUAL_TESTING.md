# Manual testing (isolated test app only)

Use only **Money Tracker (test)**, application ID `com.yatha.moneytracker.isolated` (D-014). It installs alongside the regular app and has its own separate database. Nothing done to it can change the regular app's data.

> **Warning:** running the `debug` variant from Android Studio installs over the **regular** app (`com.yatha.moneytracker`). That opens its database with this branch's code and runs the version 1 → 2 migration on it (D-015). Do not run `debug` on a device whose regular app holds data you want to keep until you have decided to upgrade it; see `TRANSACTION_DATES.md` §7.

## Launching the test app from Android Studio

1. Open the project and wait for Gradle sync to finish.
2. **Build → Select Build Variant…** (or **View → Tool Windows → Build Variants**). Set **Active Build Variant** for `:app` to **`isolated`**.
3. Start and select the intended emulator in **Tools → Device Manager**:
   - Android 7.0 compatibility: **`Money_Tracker_API_24`** (API 24).
   - Current-platform acceptance: **`Medium_Phone_API_37.0`** (API 37).
4. Check **Run → Edit Configurations… → app**:
   - **Deploy** should be *Default APK*.
   - If your Android Studio version shows **"Clear app storage before deployment"**, leave it unticked if you want test data to persist between runs.
5. Click **Run ▶** (Shift+F10).
6. Confirm the title bar reads **"Money Tracker (test)"**. If it says "Money Tracker", stop: you are on the regular app.
7. When done, set the variant back to whatever you normally use.

Notes:
- Running `gradlew connectedIsolatedAndroidTest` uninstalls the test app afterwards, which deletes any data you entered in it manually.
- To start over, uninstall only the test app: long-press **Money Tracker (test)** → **App info** → **Uninstall**. Check the name first.
- **Process death** (item 4 below):
  1. Open the app and enter some data.
  2. Press **Home**.
  3. Kill only the test app: `adb shell am kill com.yatha.moneytracker.isolated`, or the **Terminate application** (stop) button in Android Studio's **Logcat** with the test app selected.
  4. Reopen it from **Recents**, not the launcher icon.

## Installation timeout troubleshooting

If Android Studio reports `SHELL_UNRESPONSIVE`, or `gradlew installIsolated` transfers the APK and then waits without completing, treat it as an emulator/package-installer problem first. Do not wipe an AVD or touch `com.yatha.moneytracker`.

1. Stop the hanging Run/Gradle/ADB install command instead of waiting several minutes. Make sure no instrumented test is still running.
2. Run only one emulator where practical. In **Tools → Device Manager**, stop the affected AVD and choose **Cold Boot Now** from its overflow menu. Do not choose **Wipe Data**.
3. If `Pixel_7` (API 37) remains unresponsive, select the confirmed fallback **`Money_Tracker_API_24`** (Android 7.0, API 24). `Medium_Phone_API_37.0` is the other existing current-platform option.
4. Keep `:app` on the **`isolated`** build variant and run the `app` configuration. Confirm the launched title is **Money Tracker (test)** before entering data.

Useful bounded checks from the project root (Windows PowerShell):

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices -l
& $adb -s emulator-5554 shell getprop sys.boot_completed
& $adb -s emulator-5554 shell pm path android
& $adb -s emulator-5554 shell pm path com.yatha.moneytracker.isolated
```

The first three commands should return promptly. If `pm path android` hangs, PackageManager is unhealthy; stop the AVD normally and cold-boot it or use the API 24 fallback. Restart ADB only when no Gradle install or instrumented test is active:

```powershell
& $adb kill-server
& $adb start-server
```

To deploy the already-built isolated APK without running instrumented tests:

```powershell
.\gradlew.bat assembleIsolated
& $adb -s emulator-5554 install -r --no-streaming "app\build\outputs\apk\isolated\app-isolated.apk"
& $adb -s emulator-5554 shell am start -W -n "com.yatha.moneytracker.isolated/com.yatha.moneytracker.MainActivity"
```

The API 37 Google Play image may log `No service published for: persistent_data_block` while sealing an install session. That line alone does not prove that installation failed: check the command result and `pm path com.yatha.moneytracker.isolated`. If an abandoned on-device `pm install ... app-isolated.apk` process is confirmed, terminate only that isolated-app install process or restart the AVD; do not cancel unrelated package sessions.

## Recorded manual acceptance — 2026-12-18

Device: **`Money_Tracker_API_24`**, Android 7.0, API 24.

Reported **Pass** by the developer:

- Add ₹100 and ₹49.50 expenses.
- Whole-rupee and decimal formatting.
- Edit an existing expense.
- Cancel an edit.
- Cancel and confirm expense deletion.
- Data persistence after reopening the app.
- Screen rotation.

Not tested and still pending:

- Light and dark themes.
- Large-font readability.
- Physical TalkBack accessibility.

This record covers only the actions above. Unchecked cases in the detailed checklist remain unconfirmed; they must not be inferred as passing.

Automated/agent visual verification on 2026-12-19 used only `com.yatha.moneytracker.isolated` on the Medium Phone API 37 AVD. Light/dark rendering, all four destinations, the empty dashboard and a 200% font-scale layout were inspected and captured under `artifacts/screenshots/dashboard-navigation/`. This is evidence for the implementation, **not** a developer manual pass and **not** physical TalkBack verification. API 24 theme/large-font/TalkBack checks remain pending.

## Checklist

Record pass/fail and the device/API level. Note "Expected" where a known limitation applies.

### 1. Amount display
- [ ] Save ₹100 → the row shows **₹100** (no `.00`).
- [ ] Save 49.5 → the row shows **₹49.50**.
- [ ] Save 0.01 → the row shows **₹0.01**.
- [ ] Save 100000 → the row shows **₹1,00,000** (Indian grouping).
- [ ] Save 99999999999.99 → the row shows **₹99,99,99,999.99**. Entering 100000000000 shows the "can't be more than" error.
- [ ] Rejected with a message: empty, `0`, `-5`, `1,000`, `12.345`, `abc`.
- [ ] The delete dialog and the edit field show the same amount (the edit field without `₹` or commas: `100`, `49.50`).

### 2. Editing every field
- [ ] Tap **Edit** on a row: the edit screen opens with that expense's amount, category, description and date.
- [ ] Change the amount → **Save changes** → the row shows the new amount; snackbar "Changes saved".
- [ ] Change the category → saved.
- [ ] Change the description, including clearing it → saved; an empty description shows no description line.
- [ ] Change the date to an earlier day → saved; the row moves to its date order in the list.
- [ ] Today is the latest date the picker allows (future days are greyed out).
- [ ] Invalid input on the edit screen shows the same errors as the add form, and nothing is saved.
- [ ] Editing does not create a new row: the number of rows is unchanged.

### 3. Cancelling an edit
- [ ] Change fields, then **Cancel** → the row is unchanged.
- [ ] Change fields, then system **Back** → same as Cancel.
- [ ] Reopen Edit after cancelling → it shows the stored values, not the abandoned changes.

### 4. Unfinished add-expense input
- [ ] Open **Add**, type an amount, pick a category and type a description without saving. Press Back, edit another row from Home/Transactions, then cancel and reopen Add → the draft still holds your input.
- [ ] The same after **rotating** the screen.
- [ ] The same after navigating among Home, Transactions and Analytics (without killing the process).
- [ ] After **process death** (see Notes above), D-018:
  - The add form comes back with its amount, category and description.
  - A date you **picked** comes back. A date you did not pick shows the current today.
  - An open **edit screen** comes back with your unsaved changes. Cancel leaves the stored expense unchanged.
  - An open **delete dialog** does *not* come back (by design), and nothing was deleted.
  - Nothing is saved twice. Check the list.
- [ ] Swipe the app away from **Recents**, then reopen it: unfinished input is gone. *Expected:* saved state lasts only as long as the task.

### 5. Delete confirmation and cancellation
- [ ] Tap **Delete** → a dialog shows the amount, category, date, description and "can't be undone".
- [ ] **Cancel** → the dialog closes and the row is still there.
- [ ] Tap outside the dialog or press **Back** → the same as Cancel.

### 6. Successful deletion
- [ ] **Delete** → **Delete** in the dialog → that one row disappears; snackbar "Expense deleted".
- [ ] Other rows are unchanged.
- [ ] Deleting the last row shows the empty state message.

### 7. Persistence
- [ ] Add 3 expenses. Swipe the app away from Recents (or force stop: **App info → Force stop**) and reopen → all 3 are still there with the same amounts, categories, descriptions and dates.
- [ ] Edit one and delete another, then force stop and reopen → the edit and the deletion persisted.
- [ ] Restart the emulator or phone → the data is still there.

### 8. Light and dark themes
- [ ] Open the app's **Settings → Appearance** and select System default, Light and Dark. Each radio row shows the selected state and the choice survives a force stop/reopen.
- [ ] In Light and Dark, inspect Home, Transactions, Add/Edit, Analytics, the delete dialog and Settings: all text/bars are readable and destructive Delete actions remain distinguishable.
- [ ] In Dark, status-bar and navigation-bar icons remain visible immediately after switching and after reopening.
- [ ] With System default selected, change Android between light/dark and reopen the app; the app follows the system brightness mode. The app intentionally uses its own stable palette rather than wallpaper dynamic colour (D-022).

### 9. Screen rotation
- [ ] Enable auto-rotate. Rotate on each primary destination → the selected destination stays selected.
- [ ] Rotate on Add with input typed → the Add screen and unfinished input are kept.
- [ ] Rotate on the edit screen → it stays open with your changes.
- [ ] Rotate with the date picker open → it stays open.
- [ ] Rotate with the delete dialog open → it stays open.
- [ ] Landscape: the whole form can be scrolled to and used with the keyboard open.

### 10. Large font sizes
Set **Settings → Display → Display size and text → Font size** to the maximum (and optionally a larger **Display size**). Put it back afterwards.
- [ ] Home: month/total/count/average, category rows, recent rows and both section actions remain readable and reachable by scrolling; the compact Add FAB does not hide required text.
- [ ] Bottom navigation: Home, Transactions, Analytics and Settings remain distinguishable, announced and tappable.
- [ ] The add form: every label, error and button is fully readable; nothing is cut off; the screen scrolls.
- [ ] Transactions rows: `₹99,99,99,999.99` and `₹1,00,000` each remain exact on one line; category/date may wrap; a 200-character description remains readable.
- [ ] Analytics: previous/next controls, totals and every category remain reachable by scrolling.
- [ ] Settings: all appearance, privacy and about content remains reachable.
- [ ] The edit screen: Cancel and Save changes are both visible and tappable.
- [ ] The delete dialog in **portrait and landscape** with a long description: scroll the details and confirm that "can't be undone" plus both buttons remain reachable.
- [ ] The date picker is usable at maximum font size.

### 11. TalkBack
Turn on **Settings → Accessibility → TalkBack** (on the emulator, the volume-key shortcut makes switching easier). Swipe right or left to move, double-tap to activate.
- [ ] The amount field announces its label ("Amount (INR)") and the helper text.
- [ ] Category chips announce their name, radio-button role and selected state as one labelled Category group.
- [ ] Press **Save expense** with an empty form. Confirm that the category error is announced. (The future-date error uses the same polite live-region semantics but requires restored/test state to appear.)
- [ ] Each row's **Edit** and **Delete** announce the amount, category and date ("Edit expense: ₹100, Rent, Nov 28, 2026").
- [ ] The delete dialog: its title, details and both buttons are reachable and announced.
- [ ] Snackbars ("Expense saved", "Changes saved", "Expense deleted") are announced.
- [ ] Bottom navigation announces Home, Transactions, Analytics and Settings plus selected state; the Add action announces "Add expense" at normal and large text.
- [ ] Jump by headings on Home, Transactions, Analytics, Settings, Add and Edit; confirm the delete-dialog title is also announced.

### 12. Dates (optional, after travel or time-zone changes)
- [ ] Add an expense for today. Change the device time zone to **Los Angeles** (Settings → System → Date & time; turn off automatic time zone). The expense still shows the date you chose, and can still be edited and saved. Change the zone back afterwards.
- [ ] **Default date follows today** (D-019). Leave the add form's date untouched and type an amount. Go to Home and change the time zone to one where today's date is different. In the evening in India, Pacific/Kiritimati is already tomorrow; in the morning, Pacific/Honolulu is still yesterday. Return to the app:
  - The date button shows the new today.
  - The amount is kept.
- [ ] Repeat after **picking** a date: the picked date stays.
- [ ] Repeat with an **edit screen** open: its date never changes.
- [ ] Open the date picker: the latest selectable day is today in the current zone.
- [ ] Put the time zone back to automatic afterwards.

### 13. Monthly spending analytics
- [ ] Add expenses in at least two categories this month. Confirm **Total spent**, transaction count, daily average, highest category, each category amount/count/percentage and relative bar length.
- [ ] Edit an amount and category → the summary changes immediately. Change the expense to another month → it disappears from this month and appears in that historical month. Delete it → the summary changes immediately.
- [ ] Use **Previous** and **Next** across December/January. Next is disabled on the current month; no future month can be opened.
- [ ] Check a month with no expenses: it shows **No spending this month**, not stale values or an error.
- [ ] Current-month average says **so far** and divides by elapsed calendar days. A historical month names its full day count (28/29/30/31 as applicable).
- [ ] Add ₹100 and ₹49.50 in one month: totals and averages retain correct whole-rupee/paise formatting and Indian grouping.
- [ ] Switch light/dark theme: every category bar and all text remain visible. Repeat at maximum font size and 320 dp/phone portrait width; month controls, metrics and every category remain reachable by scrolling.
- [ ] With TalkBack, navigate by heading to **Monthly spending**. Previous/Next name the destination month; each category announces its name, exact amount, percentage and transaction count. Confirm colour is not needed to understand any value.
- [ ] If testing a database containing another currency, confirm the summary explicitly says **INR expenses only** and excludes other currencies rather than combining them.

Manual status for this section: **not yet tested by the developer**. API 37 automated tests and screenshot review cover rendering/reactivity, but historical navigation and physical TalkBack still require manual acceptance. The earlier API 24 acceptance record predates monthly analytics and must not be treated as coverage for it.
- [ ] Optional: leave the app open across midnight. The date does not change while you look at it. It changes after you leave and return, or when you open the picker.

### 14. Dashboard and primary navigation
- [ ] Fresh isolated install: Home shows ₹0, 0 transactions, no fictional data/charts and a clear Add action.
- [ ] Add expenses in three categories: Home total/count/average match Analytics exactly; category names, exact amounts, percentages and relative bars match.
- [ ] Add six expenses with different dates: Home shows exactly the newest five in deterministic order; **View all** opens Transactions and shows all six grouped by date.
- [ ] Search Transactions by a description substring and by a category name; clearing search restores all rows; no-result state is clear.
- [ ] Edit and delete from both Home and Transactions; confirmation/cancellation and reactive Home/Analytics updates remain correct.
- [ ] From Transactions, Analytics or Settings, system Back returns to Home. From Home, Back follows normal Android exit behaviour. Repeated destination taps never build duplicate screens.
- [ ] Rotate and simulate process recreation on a non-Home destination; it returns to that destination. Open Add with a draft, rotate/recreate, and verify both the screen and draft return.
