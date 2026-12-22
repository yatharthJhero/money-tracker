# Tech stack

Every tool and library below is free and open source. Under D-005 (zero investment), any new entry must list its licence and cost before it is added.

Versions were verified on 2026-11-28 from the Gradle files and Gradle's dependency reports. "Resolved" is the version Gradle actually uses when a transitive dependency asks for a newer one than the catalog declares.

## Toolchain

| Item | Version | Where it is set | Notes |
|---|---|---|---|
| Android Studio bundled JDK (JBR) | 25 | Android Studio / `gradle/gradle-daemon-jvm.properties` | Use the bundled JDK; do not install a separate one. |
| Gradle | 9.6.0 | `gradle/wrapper/gradle-wrapper.properties` | |
| Android Gradle Plugin (AGP) | 9.5.3 | `gradle/libs.versions.toml` (`agp`) | Uses **built-in Kotlin**: the app does not apply `org.jetbrains.kotlin.android`. |
| Kotlin Gradle plugin / compiler | 2.2.10 | AGP 9.5.3 default, aligned with `kotlin` in the catalog | This is the compiler that builds the app. Gradle's own embedded Kotlin (2.3.21, shown by `gradlew --version`) only compiles build scripts. |
| Compose compiler plugin | 2.2.10 | catalog `kotlin` | Must match the Kotlin Gradle plugin version. |
| Java source/target compatibility | 11 | `app/build.gradle.kts` | |
| compileSdk / targetSdk | 37 / 37 | `app/build.gradle.kts` | |
| minSdk | 24 | `app/build.gradle.kts` | Room 2.8 requires 23+. No `java.time` (API 26) and no desugaring; calendar dates use the project's own `CalendarDate` (integer arithmetic) and `java.util`/`java.text` only for "today" and formatting (D-015). |

## App libraries

| Library | Declared | Resolved | Purpose | Licence | Cost |
|---|---|---|---|---|---|
| Jetpack Compose (BOM) | 2026.02.01 | Compose UI/foundation 1.10.4, Material 3 1.4.0 | UI, DatePicker, chips | Apache 2.0 | ₹0 |
| AndroidX Core KTX | 1.16.0 | 1.16.0 | Android basics | Apache 2.0 | ₹0 |
| Activity Compose | 1.8.2 | 1.8.2 | `setContent`, `by viewModels` | Apache 2.0 | ₹0 |
| Lifecycle: `runtime-ktx`, `viewmodel-ktx`, `runtime-compose`, `viewmodel-savedstate` | 2.9.4 (`lifecycleRuntimeKtx`) | 2.9.4 | `ViewModel`, `viewModelScope`, `collectAsStateWithLifecycle`, `LifecycleEventEffect`, `SavedStateHandle` | Apache 2.0 | ₹0 |
| Room (`room-runtime`, `room-compiler`) | 2.8.5 | 2.8.5 | On-device SQLite persistence | Apache 2.0 | ₹0 |
| Room Gradle plugin (`androidx.room`) | 2.8.5 | 2.8.5 | Schema export to `app/schemas/` | Apache 2.0 | ₹0 |
| KSP (`com.google.devtools.ksp`) | 2.3.6 | 2.3.6 | Runs Room's annotation processor | Apache 2.0 | ₹0 |
| kotlinx-coroutines | (transitive) | 1.9.0 | `suspend` / `Flow` / `StateFlow` | Apache 2.0 | ₹0 |

Monthly analytics adds **no dependency**. Exact aggregate money uses `java.math.BigInteger` from the JDK/Android runtime; month boundaries use the existing integer-calendar code. SQLite/Room streams matching rows and does not perform `SUM`, avoiding 64-bit aggregate overflow (D-020).

Dashboard/navigation and appearance also add **no dependency** (D-021, D-022):
- Four peer destinations use a `SavedStateHandle`-backed enum instead of Navigation Compose.
- The one appearance value uses Android `SharedPreferences` instead of DataStore.
- Destination/category glyphs and spending bars use Compose Canvas instead of an icon/chart library.
- Light/dark colours, typography, shapes and spacing are project-owned Compose tokens.

The transaction-detection foundation also adds **no dependency** (D-023, D-024):
- Parser, candidate and duplicate rules are plain Kotlin/JDK code under `domain/detection`.
- Exact amounts reuse `RupeeAmountParser`; identity/fingerprint minimization uses the platform JDK `SHA-256` implementation.
- JUnit 4 synthetic fixtures exercise it on the JVM. No real notification payload or payment-app SDK is used.
- The foundation itself has no Android import. The later adapter stays in the separate `notifications` package.

Notification-listener integration adds **no dependency** (D-025, D-026):
- Android's platform `NotificationListenerService`, `Notification`, `StatusBarNotification`, `NotificationManager` and documented Settings intents provide the system boundary (Android framework, Apache 2.0, ₹0).
- API 24–26 access status uses `NotificationManagerCompat`, already available through AndroidX Core KTX.
- A service-owned bounded worker uses the already resolved kotlinx-coroutines core; no WorkManager or foreground-service dependency is needed.
- Compose Material 3 already provides the disclosure dialog, status card and buttons.
- There is no Room, SMS, Accessibility, external SDK, backend, network classifier or paid API change.

Real-world validation scaffolding also adds **no dependency** (D-027):
- Gradle source-set composition includes `app/src/sampleCollection` only in `debug` and `isolated`;
  `release` supplies an inert compile-time bridge.
- The five-minute timer uses Android `SystemClock`/`Handler`; state uses the existing `StateFlow` and
  the review screen uses existing Compose/Activity result APIs.
- Redaction and JSON generation are project-owned Kotlin. Export uses the system document picker;
  there is no automatic file path, serialization SDK, network, cloud or paid service.
- Synthetic/verified contract metadata and parser contracts use the existing JUnit 4 dependency.

Runtime validation also adds **no library to Money Tracker** (D-028):
- The listener's process-local connection monitor is a two-value `StateFlow` using the already
  resolved coroutines dependency; it stores no payload.
- `synthetic-notification-publisher` is a separate Android application module implemented only with
  platform Java/UI/notification APIs. It labels all content synthetic, requests `POST_NOTIFICATIONS`
  on Android 13+ and declares no `INTERNET` permission or external dependency.
- It is an emulator/engineering harness, not bundled into any Money Tracker variant and not a
  production payment source.

Notes:
- `lifecycle-viewmodel-ktx` and `lifecycle-runtime-compose` were added explicitly on 2026-11-28, because the app now imports them directly. They were already on the runtime classpath at 2.9.4 through Compose, so no shipped version changed (D-010). *Correction (2026-11-28 review):* the compile classpath had resolved them to 2.8.7 while the catalog said 2.6.1. **Aligned on 2026-11-28 (D-017):** Core KTX, Activity Compose and Lifecycle are now declared at the versions already shipped, and `lifecycle-viewmodel-savedstate` is declared explicitly. A before/after resolution of all 174 configurations showed no runtime classpath change.
- Why Room 2.8.5 and KSP 2.3.6, and when to change them, is in D-006. In short, KSP must be 2.3.1+ for AGP 9 built-in Kotlin, and KSP 2.3.7+ targets Kotlin 2.3.20+, which this project does not use yet.

## Testing

| Library | Version | Used for | Licence |
|---|---|---|---|
| JUnit 4 | 4.13.2 | JVM and instrumented tests | EPL 1.0 |
| kotlinx-coroutines-test | 1.9.0 (test only) | `runTest`, `Dispatchers.setMain` for ViewModel tests | Apache 2.0 |
| AndroidX Test ext JUnit | 1.3.0 | `AndroidJUnit4` runner | Apache 2.0 |
| Espresso core | 3.7.0 | Required by Compose UI tests; 3.7.0+ works on Android 14+ (D-011) | Apache 2.0 |
| Compose UI test (`ui-test-junit4`, `ui-test-manifest`) | via BOM (1.10.4) | Compose UI tests | Apache 2.0 |

- Keep `kotlinxCoroutines` in the catalog equal to the app's resolved coroutines version.
- Room database tests use `Room.inMemoryDatabaseBuilder` from `room-runtime`.
- **`androidx.room:room-testing` is not used** (approved 2026-11-28, tried, removed again). Its `MigrationTestHelper` reads schema JSON with `kotlinx-serialization` 1.8, but the app ships 1.7.3 (through Lifecycle 2.9.4). Instrumented tests run inside the app's process, so the test APK is held to the app's version, and the helper fails with `AbstractMethodError`. Making it work would mean upgrading an app dependency, which was out of scope. `MigrationTest` instead builds old-version files from `app/schemas/` and opens them through `MoneyTrackerDatabase.create`; Room validates the migrated schema on open (D-015). Reconsider when the app's `kotlinx-serialization` reaches 1.8+ through a normal upgrade.

## Services

One Android system-bound service is declared: `MoneyTrackerNotificationListenerService`. It is non-exported, protected by `BIND_NOTIFICATION_LISTENER_SERVICE`, has no foreground notification and runs only when Android binds it after the user grants notification access. Every current source profile is synthetic-only and production-disabled before extras are read, so the service currently produces no transaction candidate. Details: `NOTIFICATION_LISTENER.md`.

There is still no backend, cloud database, telemetry/product-analytics service, crash reporting or paid API. Financial data does not leave the device by default; the expense database is excluded from cloud backup (D-007).

The isolated instrumentation suite passed **80/80** on a clean Android 7.0/API 24 Pixel-profile AVD
and **80/80** on a clean Android 17/API 37 AVD on 2026-12-21. The regular API 24 acceptance
installation/data was not targeted. Device-lifecycle and fictional-harness details are in
`NOTIFICATION_VALIDATION.md`.

## Useful commands (Windows, project root)

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest   # build + JVM unit tests
.\gradlew.bat connectedIsolatedAndroidTest      # instrumented + Compose UI tests (needs a running emulator/device).
                                                # Installs/uninstalls ONLY com.yatha.moneytracker.isolated (D-014);
                                                # the real app and its expenses are never touched.
.\gradlew.bat lintDebug                         # Android Lint
.\gradlew.bat testReleaseUnitTest assembleRelease # release no-op bridge + release artifact
.\gradlew.bat installIsolated                   # install/update ONLY com.yatha.moneytracker.isolated
.\gradlew.bat :synthetic-notification-publisher:installDebug
                                                # install the separate, clearly fictional publisher harness
.\gradlew.bat installDebug                      # install the debug app on the running emulator/device.
                                                # WARNING: this replaces the REGULAR app's code and migrates its
                                                # database to version 2 on first launch (D-015). For testing use
                                                # installIsolated / the 'isolated' variant (docs/MANUAL_TESTING.md).
.\gradlew.bat buildEnvironment                  # shows plugin versions, incl. kotlin-gradle-plugin

# Run one instrumented test class:
.\gradlew.bat connectedIsolatedAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.yatha.moneytracker.ui.expense.ExpenseScreenTest"
```
