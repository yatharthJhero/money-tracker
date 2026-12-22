# Notification device testing checklist

**Status (2026-12-21):** emulator matrix executed on clean API 24 and API 37 AVDs; all 80 isolated
instrumented tests passed on each. The synthetic runtime, lifecycle, presentation and TalkBack checks
below passed where marked. Physical/OEM/real-Google-Pay validation remains pending. Existing API 24
acceptance data/installations were not modified, erased, upgraded or reused.

## Safety preconditions

- [x] Repository owner requested continuation and approved isolated emulator validation.
- [ ] Repository owner has separately approved collection from a named real app on a named physical device.
- [x] Use `com.yatha.moneytracker.isolated` or a dedicated clean emulator unless the owner explicitly
  chooses a personal-device debug build.
- [x] Record device model/emulator image, Android API, locale and build variant. No account identifiers
  were recorded; source-app version remains pending for real-source validation.
- [x] Confirm the APK has no `INTERNET`, SMS or Accessibility permission.
- [x] Synthetic runtime used one source only; a future real-source pass must start with Google Pay only.
- [x] Never enter, trigger, copy or export an OTP, PIN, CVV, password or authentication message.

## API matrix

Run the non-collection listener lifecycle checks on both:

- [x] API 24 emulator — separate from the existing `Money_Tracker_API_24` acceptance installation;
- [x] current target API 37 emulator/image;
- [ ] at least one real-device/OEM pass only after explicit approval, because Settings and listener
  lifecycle behavior vary by vendor.

## Access and lifecycle

- [x] Launch with access not granted: status says Not enabled and manual expenses still work.
- [x] Open disclosure, choose Not now/Back: system Settings does not launch.
- [x] Affirm disclosure: correct notification-listener Settings page or documented fallback opens.
- [x] Grant access and return: status refreshes to Enabled and live listener state shows Connected.
- [x] Revoke access and return: status refreshes to Not enabled/Disconnected; collection stops and clears.
- [x] Restart/reopen after grant and after revoke; grant state and connection state remain distinct.
- [x] Close/background the app UI and post a controlled non-secret synthetic notification; verify behavior
  only inside an active isolated session.
- [x] Force-stop/terminate the process, reopen, and confirm the lab is inactive with no samples.
- [x] Trigger listener disconnection/reconnection; confirm a
  stopped listener clears session data and revocation does not cause a rebind loop.
- [x] On the clean API 37 AVD the normal detail/grant flow was available; no restricted-setting block
  appeared and no safeguard was bypassed.
- [ ] Verify a restricted-settings-blocked OEM flow on a separately approved device; stop rather than
  bypassing the safeguard.

## Collection safeguards

- [x] Opening the debug lab alone does not capture anything.
- [x] No source selected / unknown package / more than one source cannot start a session.
- [x] One clearly fictional publisher source was selected for emulator validation; a Google Pay-only
  real-source pass remains pending. Unselected/unknown packages are ignored
  before extras are read.
- [x] Session visibly expires after five minutes and immediately clears selection/samples.
- [x] Ending manually, listener stop and successful export each clear memory.
- [x] Capacity stops at 20; no older raw sample is spilled to logs or files.
- [x] OTP/PIN/password/CVV/authentication test messages increase only the generic rejection count and
  never appear in UI, state, export or logcat.
- [x] Account/card numbers, UPI IDs, phone numbers, references, long identifiers and URLs are redacted.
- [x] Editing a sample reruns redaction and clears its Reviewed state.
- [x] Export is disabled until every retained sample is manually reviewed.
- [x] Cancelling the document picker creates no file; returning after expiration creates no file.
- [x] Successful export contains only the documented redacted metadata and clears the session.

## Notification delivery behavior

- [x] New synthetic notification is retained once.
- [ ] Exact duplicate callback behavior is recorded without claiming persistent deduplication.
- [ ] Same notification key with updated status/content is recorded as an update scenario.
- [ ] Two legitimate identical payments with different identities remain separate evidence.
- [x] JVM contracts confirm failed, pending, refund and reversal examples are not settled expenses;
  real-source delivery remains pending.
- [x] JVM contracts confirm promotion, balance, collect request, malformed and ambiguous examples do
  not become expenses; real-source delivery remains pending.
- [x] No emulator scenario writes an expense or a Room candidate row.

## Accessibility and presentation

- [x] API 37 light portrait and dark landscape readability at 200% system text.
- [x] Automated 100%, 150% and 200% coverage plus manual API 37 200% scroll reachability.
- [x] Automated 320 dp coverage and API 37 portrait/landscape visual checks.
- [x] TalkBack focus/label inspection covered headings, source radio choices, fields, review checkboxes
  and export state; speech quality on a physical device remains pending.
- [x] Automated semantics verify required 48 dp targets; physical keyboard focus remains pending.

## Cleanup and evidence record

- [x] End/expire the session before leaving the lab.
- [x] Revoke notification access during lifecycle validation; final validation state recorded.
- [x] Only isolated/debug validation packages were targeted; never uninstall or clear the existing acceptance
  app/data without explicit instruction.
- [x] The one successful emulator export contained reviewed fictional/redacted metadata only.
- [x] Record pass/fail/pending for every row; screenshots are supporting context, not notification
  contract evidence by themselves.
- [x] No profile is marked verified or production-ready.
