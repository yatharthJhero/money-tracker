# Notification listener integration

Research and implementation checked 2026-12-21. This is a minimal Android adapter and consent flow,
not a claim that real payment detection works.

## Safety boundary

The application now declares `MoneyTrackerNotificationListenerService` and can open Android's
notification-access settings after an in-app disclosure and affirmative action. However, every
current source profile is still `SYNTHETIC_FIXTURES_ONLY`.

The production service therefore:

1. reads only the posting package name;
2. immediately rejects packages outside `PaymentSourceRegistry`;
3. immediately rejects allowlisted profiles whose format evidence is not `VERIFIED_REAL_WORLD`;
4. never extracts title/text/expanded text for today's profiles;
5. never stores a candidate or creates an expense.

Debug-derived variants have one auditable exception for evidence gathering (D-027). A separate
launcher lab must be explicitly started for exactly one allowlisted package and expires after five
minutes. Only then may the listener copy bounded fields into the secret-rejection/redaction path.
Release uses an inert build-variant bridge, so the production behavior above is unchanged. The lab
does not invoke the parser, persist a candidate or create an expense.

The full service-to-parser path is exercised only by fictional JVM fixtures using the explicit
`SYNTHETIC_TEST` mode. There is no runtime switch, UI control or intent that puts the Android service
into that mode.

## Official Android requirements

Android's
[`NotificationListenerService`](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
is a system-bound service. The manifest entry uses the documented service action and is protected by
`android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`; this is not an app-requested runtime
permission. Android Settings owns the grant and revocation.

The service waits for `onListenerConnected`. On Android N / API 24 and later all listener callbacks
run on the app's main thread, so the callback performs only connection checks, package/evidence gates
and a small bounded field copy. Deterministic parsing runs on a service-owned coroutine worker using
`Dispatchers.Default` with one consumer. `onDestroy` closes the queue and cancels pending snapshots.

After `onListenerDisconnected`, no event is accepted. The service checks whether access still appears
granted and calls `requestRebind(ComponentName)` once only in that case. Android documents
`requestRebind` as safe after disconnection and notes that it fails without a user grant. Revocation
therefore causes no rebind request. Exceptions from status/rebind calls are treated as no access and
are never logged with notification data.

The service also publishes a process-local `CONNECTED`/`DISCONNECTED` signal with no payload data.
Settings combines that live signal with the independently queried Android grant. These are not the
same claim: Android can retain the grant while the service is not currently bound, as observed after
force-stop/reopen on API 24. Process death deliberately resets the live signal to `DISCONNECTED` until
Android invokes `onListenerConnected` again.

Android 8's
[background execution limits](https://developer.android.com/about/versions/oreo/background) do not
stop a system-bound notification listener like an ordinary background service. This is not a delivery
guarantee: the process can die, the listener can disconnect, access can be revoked and notifications
can be missing, grouped or updated.

### API 24 through target SDK 37

| Version | Handling |
|---|---|
| API 24–26 | Listener callbacks are on main. Access status uses AndroidX's compatible enabled-listener package query. The general notification-listener Settings screen is used. |
| API 27–29 | `NotificationManager.isNotificationListenerAccessGranted(ComponentName)` is used for component-specific status. |
| API 30+ | The app first tries `ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS` with the flattened service component, then falls back to the documented general list if the detail destination is unavailable. |
| Android 13+ | Some sideloaded installations can have this sensitive setting restricted. The UI tells users not to allow restricted settings unless they trust the build; see [Android restricted settings](https://support.google.com/android/answer/12623953). |
| Android 15+ | Android redacts detected OTP content from untrusted notification listeners; see [Android 15 behavior changes](https://developer.android.com/about/versions/15/behavior-changes-all#otp-redaction). The parser still rejects OTP/PIN/password/CVV wording independently. |
| Newer SDKs | `RECEIVE_SENSITIVE_NOTIFICATIONS` is privileged (`signature|preinstalled|knownSigner|role`). Money Tracker does not request it and does not depend on receiving sensitive content. |

The Settings actions are not guaranteed to resolve on every OEM build. If both documented intents are
unavailable, the UI gives manual navigation instructions rather than crashing or opening an unrelated
screen.

## Architecture

```text
Android system callback (main thread)
  -> connected-state check
  -> package allowlist check                 (no extras read for unknown package)
  -> build-variant sample hook
       release: inert
       debug/isolated: active + selected source only -> reject secrets -> redact -> review lab
  -> VERIFIED_REAL_WORLD evidence gate       (closed for every current profile)
  -> AndroidNotificationSnapshotMapper       (future verified profiles only; 2,000 chars/field)
  -> bounded Channel (32 snapshots, oldest dropped during a burst)
  -> serial Dispatchers.Default worker
  -> NotificationIntakeCoordinator
       -> bounded hash-only delivery tracker (256 identities)
       -> TransactionNotificationParser
  -> no-op result consumer                    (no persistence/UI/expense write yet)
```

`PostedNotificationSnapshot` is the Android/domain boundary: source package, title, text, expanded
text, post time, id and key. It maps directly to the existing `PaymentNotificationInput`; no parser
rule is duplicated in the service.

The replay tracker keeps SHA-256 hashes only. An identical identity/content pair is dropped as a
repeated delivery. The same identity with changed content is processed as an update. The cache is
bounded and in-memory, so process death clears it. It is not a substitute for the proposed future
Room uniqueness constraints.

The worker queue is also bounded. A burst beyond 32 pending snapshots drops the oldest rather than
retaining unbounded raw text. Notification detection is explicitly best-effort, and a missed candidate
is safer than memory pressure or raw-payload accumulation.

## Permission and consent flow

Settings shows:

- current state: Enabled, Not enabled or Couldn't check;
- current live binding: Listener connected to Android or disconnected;
- why access is requested and that Android exposes notifications from all apps, not only payments;
- local package filtering and no server transmission;
- the synthetic-only boundary and fact that enabling access currently detects no real payments;
- enable/disable and Android 13 restricted-setting instructions.

When access is not granted, **Review access** opens a dedicated disclosure dialog.
The user must select **Agree and open settings**; Back, outside dismissal or **Not now** is not consent
and does not launch Settings. Once access is enabled, **Manage access** opens Settings directly so it
can be revoked. `MoneyTrackerApp` refreshes status on every `ON_RESUME`, including return from Settings.

The system grant is the source of truth; Money Tracker does not store a separate “consented” flag.
This prevents stale local consent from being mistaken for current system access. Manual entry and all
other app functionality continue when access is denied, unavailable or revoked.

Google Play treats financial/payment and authentication information as personal and sensitive data.
The [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311) and
[sensitive API policy](https://support.google.com/googleplay/android-developer/answer/16558241)
require limited purpose, secure handling, accurate disclosure and clear affirmative consent. The
implemented wording is an engineering baseline, not legal/release approval. Before distribution, the
privacy policy, Play listing, Data Safety form and user-facing feature description must be reviewed
together.

## Privacy and security safeguards

- No SMS, Accessibility Service, `INTERNET`, analytics, SDK, backend or cloud processing.
- No request for privileged sensitive-notification access.
- Unknown packages are always rejected before title/text extraction. In release, synthetic-only
  profiles are also rejected before extraction; only an explicitly active debug lab session can
  admit its one selected synthetic-only package to the redaction path.
- Future eligible fields are copied with strict length limits and kept only in a bounded memory queue.
- No raw notification, key, financial identifier, candidate or parse result is logged or persisted.
- `onProcessed` is a no-op in production; there is no Room or expense write path.
- OTP, UPI PIN, password, passcode, CVV and verification-code text is rejected by the existing parser.
- Manifest service is non-exported and protected by the system binding permission.
- No active-notification history scan occurs on connect, limiting access to new callbacks only.
- Debug samples are memory-only, capped at 20, expire in five minutes, require manual review and can
  be exported only through a user-selected document destination. The release artifact has no lab
  activity/controller/redactor/export UI.

## Automated tests

JVM tests cover:

- supported identity in explicit synthetic mode and unsupported-package rejection;
- production rejection of every synthetic-only profile;
- structured snapshot-to-parser mapping;
- null content, missing key/id and malformed amounts;
- OTP/PIN/password rejection through the existing parser;
- exact replay suppression and changed-content updates;
- callback work being deferred to the worker dispatcher;
- cancellation and rejection after worker close;
- connection/disconnection/destroy state and conditional rebind decisions;
- denied, granted, revoked and unavailable access state.
- debug activation/source/expiration/capacity, pre-retention secret rejection and redaction,
  manual-review export, synthetic/verified fixture isolation and the release no-op bridge.

The isolated Compose test source also covers Not enabled status, disclosure presentation, **Not now**
without launch, and launch only after **Agree and open settings**. Compiling that source does not grant
access or install an app.

## Device verification and limitations

Clean isolated emulator validation completed on 2026-12-21 without using a personal device:

- API 24 / Android 7.0, Pixel-profile validation AVD: **80/80** instrumented tests passed. Normal
  grant/revoke/regrant, background/resume, disconnect/reconnect and force-stop/reopen behavior were
  exercised. The original `Money_Tracker_API_24` acceptance installation/data was untouched.
- API 37 / Android 17 validation AVD: **80/80** instrumented tests passed. The normal component-detail
  grant flow, Android 13+ publisher permission, revocation clearing an active lab, and regrant/rebind
  passed. No restricted-settings block appeared and none was bypassed.
- A clearly fictional, dependency-free publisher exercised one-source admission, five-minute expiry,
  20-sample capacity, secret rejection, identifier redaction, manual review/edit invalidation,
  cancelled/expired export and explicit successful export. Searches found none of the raw fictional
  identifiers/OTP in logcat. Home remained at ₹0.
- API 37 light/dark, 200% text, portrait/landscape and TalkBack label/focus checks passed. Captures are
  UI evidence only, not a real notification contract.

The complete record and exact pending physical-phone procedure are in
`NOTIFICATION_VALIDATION.md`; row-level status is in `DEVICE_TESTING_CHECKLIST.md`.

Real source-to-parser device testing remains blocked until genuine reviewed evidence exists.
Fictional integration tests do not establish Google Pay, PhonePe, Paytm, CRED or bank compatibility.
Other known limits: OEM Settings differences, low-RAM Android Q-and-earlier restrictions, work-profile
blocking, process death clearing replay hashes, no durable idempotency, no candidate review queue and
no actual transaction-time guarantee.
