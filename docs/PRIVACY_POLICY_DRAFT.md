# Privacy policy draft

**Engineering draft — not legal advice, not published, and not a compliance certification.** This
text must be reviewed against the final product, store listing, Google Play Data Safety answers and
app behavior before any distribution.

## Scope

Money Tracker is an offline-first Android expense tracker. Its current user-facing financial feature
stores expenses entered by the user in app-private local storage. The app has no account system,
advertising SDK, analytics SDK, cloud backend or `INTERNET` permission.

## Information handled by the regular app

- Expense amount in integer paise, INR currency code, category, optional description and transaction
  calendar date.
- App appearance preference (System, Light or Dark).
- Android notification-access grant status, read from the operating system to display Settings state;
  Money Tracker does not store a second consent flag.
- A process-local listener-connected/disconnected signal used only to show whether Android is
  currently bound to the service; it contains no notification data and resets on process death.

Expense data remains in the app's Room/SQLite database on the device. The database is excluded from
Android cloud backup. The user can edit or delete individual expenses; uninstalling/clearing app data
removes local app data subject to normal Android device behavior.

## Notification access

If the user chooses to review notification access, Money Tracker explains before opening Android
Settings that the operating-system permission can expose notifications from all applications, not
only payment apps. Android, not Money Tracker, presents and controls the grant. The user may decline
without losing manual expense features and may revoke access at any time in system Settings.

The production listener currently rejects all configured payment sources before reading title/body
because their formats are not verified. It does not create expenses, persist candidates or scan
existing notification history. Unsupported apps are rejected by package before extras are read.

## Debug validation lab

Non-production debug-derived builds may contain an engineering sample lab. It is disabled by default
and requires the user to select exactly one supported payment app and start a five-minute session.
The session is kept only in process memory and holds at most 20 samples.

Before retention, the lab rejects authentication/secret-bearing messages and applies automatic
redaction to common personal identifiers. Only redacted title/body plus package, optional app version,
Android API and locale enter session state. Notification key/id and raw text are not logged or stored.
All samples require manual review and may be edited for additional redaction.

The lab does not upload or automatically export data. Export occurs only when the user presses the
export action and chooses a destination through Android's document picker. If the session expires
while the picker is open, nothing is written. Session memory is cleared on expiration, manual end,
successful export or listener stop. A user-selected destination may be managed/backed up by another
app or storage provider; the user should choose it with care.

The debug lab is absent from the release manifest and functional release code. Personal-device
installation or collection requires separate explicit approval during development.

The lab's controls were validated only with clearly fictional synthetic notifications on clean API
24 and API 37 emulators. No physical phone, Google Pay account, real payment or real notification was
used. The successful emulator export contained only fictional, redacted review metadata; this does
not verify a payment-app format or authorize production activation.

## Sensitive data safeguards

Money Tracker is not designed to request or store UPI PINs, OTPs, passwords, passcodes, CVVs or bank
login credentials. Secret-bearing notification content is rejected. The app does not request SMS
permission or Accessibility Service access. Financial and notification payloads are not sent to a
server because there is no network path.

Notification formats are untrusted and may be incomplete, duplicated, localized or changed by their
source. A notification is not proof of bank settlement. No detected data creates an expense without a
future, separately approved review flow.

## Consent, revocation and deletion

- Declining notification access leaves manual tracking available.
- Access can be revoked in Android Settings.
- A debug collection session can be ended and cleared immediately in the lab.
- Individual manual expenses can be edited or deleted in the app.
- Clearing app storage or uninstalling removes app-private data subject to Android behavior; exported
  files are outside the app and must be deleted from the destination by the user.

## Sharing, sale and retention

Money Tracker has no implemented server-side collection, sale or advertising sharing. Regular expense
data is retained locally until the user deletes it or clears/uninstalls the app. Debug samples exist
only for the active session; a manually exported redacted file remains wherever the user chose until
the user deletes it.

## Google Play Data Safety considerations

Before publishing, the developer must inventory the exact release artifact and answer the current
Data Safety form based on actual collection/sharing definitions, including whether any future
notification-derived fields leave the device, whether user-initiated export changes the applicable
answer, retention/deletion, encryption and optionality. The notification disclosure, privacy policy,
store listing and in-app behavior must describe the same purpose. This draft deliberately makes no
claim that a particular form answer or policy approval is guaranteed.

Relevant official material: [Google Play User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311), [permissions and sensitive APIs](https://support.google.com/googleplay/android-developer/answer/16558241), and [prominent disclosure and consent guidance](https://support.google.com/googleplay/android-developer/answer/11150561).

## Contact and effective date placeholders

- Developer/contact: **to be supplied before publication**
- Effective date: **not set — draft only**
- Published policy URL: **not created**
