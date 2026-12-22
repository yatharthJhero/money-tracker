# Notification source validation

**Status (2026-12-21):** the isolated listener, consent flow and fictional debug harness have been
validated on clean API 24 and API 37 emulators. **Zero real-world Android notification formats are
verified or production-enabled.** No physical/personal phone, Google Pay account, purchase or real
notification was used.

## Evidence rules

Package identity, a payment receipt and an Android system notification are different claims. A
source profile can move from `SYNTHETIC_FIXTURES_ONLY` to `VERIFIED_REAL_WORLD` only when all of the
following are true:

1. genuine Android notification title/body evidence was collected with the device owner's explicit
   approval;
2. the evidence was redacted and manually reviewed;
3. application version, Android API and locale are recorded when known (unknown values stay null);
4. positive, negative, ambiguous, duplicate and update contract tests pass;
5. supported formats and remaining limitations are documented; and
6. the owner separately approves the exact format for production activation.

Approval applies to one format/version/locale contract, not automatically to every notification
from the same app. Screenshots, receipts, SMS messages, web articles and in-app history are not
substitutes for Android `Notification.EXTRA_TITLE`, `EXTRA_TEXT` or `EXTRA_BIG_TEXT` evidence.

## Public-source research

Research was performed against public pages on 2026-12-19. The pages establish that transaction
communications exist, but none publishes a stable Android notification title/body contract.

| Source | Official public evidence | Correct classification | Validation result |
|---|---|---|---|
| Google Pay India | [Manage notifications](https://support.google.com/pay/india/answer/15299524) says users receive an in-app notification after every transaction and not an email/SMS after every transaction. [Send money](https://support.google.com/pay/india/answer/7296045) distinguishes a Google Pay notification from the bank's debit SMS. [Check your bank statement](https://support.google.com/pay/india/answer/16919844) describes in-app history and statement matching. | Notification existence/settings; bank SMS; in-app history. No published Android title/body fields. | Initial source remains synthetic-only. |
| PhonePe | [UPI terms](https://www.phonepe.com/terms-conditions/upi/app/) and the [grievance policy](https://www.phonepe.com/grievance-policy/) direct users to the in-app History section. [Pay using PhonePe](https://www.phonepe.com/how_to_pay/) describes an in-app notification section for a collect request. The [fake screenshot warning](https://www.phonepe.com/blog/trust-and-safety/heres-a-quick-guide-to-help-you-avoid-becoming-a-victim-of-fake-payment-screenshots-2/) warns that screenshots can be fabricated and refers separately to email/SMS confirmation. | In-app history/request UI and SMS/email safety guidance; not an Android push content contract. | Synthetic-only. |
| Paytm | [Transaction history](https://paytm.com/support/payments/how-to-check-transaction-history-on-paytm) documents Balance & History fields. [UPI receipt](https://paytm.com/support/upi/how-to-get-upi-transaction-receipt-on-paytm) documents a shareable receipt. A Paytm [UPI overview](https://paytm.com/blog/payments/upi/paytm-one-of-the-best-upi-apps-in-india/) mentions in-app and SMS alerts, without publishing notification text. | In-app history, receipt and general alert-channel descriptions; not Android notification extras. | Synthetic-only. |
| CRED | [Terms](https://cred.club/terms) say some transaction/service communications may use SMS, WhatsApp, email, push notification or other channels. [Customer care](https://cred.club/customer-care) describes recent transactions inside the app. [Security guidance](https://cred.club/security) says PINs/OTPs and bank/card details must not be shared. | Channel availability and in-app transaction support; no exact Android push content. | Synthetic-only. |
| Indian banks | HDFC's public [InstaAlerts form](https://www.hdfcbank.com/content/bbp/repositories/723fb80a-2dde-42a3-9793-7ae1be57c87f/?path=%2FFooter%2FResource%2FForms+Centre%2FContent%2FDetail+Page%2FForms+Center+-personal%2FEage_banking_change_of_address_form.pdf) describes SMS/email debit, credit and balance alerts. SBI's [Code of Bank's Commitment](https://www.sbi.co.in/documents/136/1364568/BCSBI_CODE.pdf) describes prompt mobile/e-mail transaction alerts. | SMS/email alerts and policy descriptions. No allowlisted bank package and no Android push fixture. | Unsupported; no bank source is guessed. |

Public search results, forum prose and screenshots that cannot prove app version, locale, package and
original Android fields are classified as **unverified** and are not copied into fixtures. No wording
from a receipt or SMS is presented as a push notification.

## Contract-test structure

The test-only `contracts` package defines `NotificationContractFixture` with:

- application package and optional application/Android versions;
- locale, evidence kind and evidence source;
- redacted title/body;
- expected amount in paise, direction, status, merchant/recipient and parser outcome; and
- known limitations.

`SyntheticGooglePayNotificationContracts` covers outgoing/incoming success, failed, pending,
refund, reversal, promotion, balance, request, authentication, malformed and ambiguous content.
Duplicate-delivery, updated-notification and repeated-identical-payment behavior is tested alongside
it. Every fixture says it is fictional and not observed on a device.

`VerifiedGooglePayNotificationContracts` is a physically separate, empty collection. It must not be
populated merely by changing a synthetic fixture's evidence flag.

## Debug sample lab

Functional lab code exists only in `app/src/sampleCollection` and is wired only into `debug` and the
debug-derived `isolated` build. `release` contains an inert bridge so the listener can compile, but
contains no lab activity, session/redaction controller or export UI.

The lab:

- is inactive after launch and requires selection of exactly one allowlisted app;
- runs for at most five minutes using monotonic elapsed time;
- retains at most 20 redacted samples in process memory;
- rejects OTP/PIN/password/CVV/authentication content before retention;
- redacts UPI/e-mail identifiers, phone numbers, account/card tokens, transaction references, long
  identifiers and URLs before state is updated;
- stores no notification key/id, capture time or raw text;
- requires manual text inspection and an explicit reviewed checkbox for every sample;
- exports only after the user opens the Android document picker and chooses a destination;
- rechecks session validity when the picker returns; and
- clears samples when ended, expired, exported or the listener stops.

It does not use Room, logs, backup, `INTERNET`, a server, analytics or background work. Opening the
lab is not activation. No file is created automatically.

## Emulator verification record

The original `Money_Tracker_API_24` installation containing manual-acceptance data was never
launched, installed over, cleared, upgraded or uninstalled. Notification work used newly created
validation AVDs and only the isolated application id `com.yatha.moneytracker.isolated`.

| Environment | Result | Verified behavior |
|---|---|---|
| `Money_Tracker_Validation_API_24_Stable`, Android 7.0 / API 24, Pixel profile | **80/80 isolated instrumented tests passed** | Disclosure cancellation stayed in Money Tracker; affirmative action opened Android's notification-access page; grant connected the system listener; background/resume remained connected; revoke disabled intake; regrant reconnected. After force-stop/reopen Android retained the grant but had not rebound the listener, and the UI accurately showed **Enabled** plus **Listener: Disconnected** rather than treating the grant as a live connection. |
| `Money_Tracker_Validation_API_37`, Android 17 / API 37 | **80/80 isolated instrumented tests passed** | Component-detail Settings, normal grant confirmation, live connection, background/resume, revoke, listener-stop clearing, regrant/reconnect and the publisher's Android 13+ posting-permission flow passed. This emulator did not present a restricted-settings block; no safeguard was bypassed. |

An earlier clean API 24 `medium_phone` AVD became unusable when its Android `system_server` crashed.
That environment result is not counted as an app failure or pass. The matrix was rerun on the clean,
stable Pixel-profile API 24 AVD above.

The separate test-only publisher (`com.yatha.moneytracker.syntheticpublisher`) clearly labels every
notification as synthetic/fictional and has no dependency or network permission. With exactly that
source selected in the active lab, device checks confirmed:

- a fictional payment and identifier-bearing example were retained, while an OTP example was
  rejected before retention;
- automatic redaction removed the fictional UPI/e-mail identifier, phone number and transaction
  reference, and searches found none of those raw strings or the OTP in logcat;
- capacity stopped at 20; unrelated/unknown sources were rejected before extras were read;
- every sample required manual review, editing cleared its reviewed state, and export remained
  disabled until all samples were reviewed;
- cancelling the picker wrote nothing, expiration while the picker was open wrote nothing and
  cleared the session, and a fresh explicit export contained only the documented redacted schema;
- revocation/listener stop cleared the active session, regrant restored the listener but did not
  restart collection, and no notification created a candidate or expense; and
- Home remained at ₹0 throughout the synthetic pass.

API 37 presentation checks covered light portrait and dark landscape at 200% system text, scroll
reachability, and TalkBack focus/labels. TalkBack was enabled and disabled through Android's normal
Accessibility UI. Supporting fictional-lab screenshots are stored at:

- `artifacts/screenshots/notification-runtime/api37_large_text_light_portrait.png`
- `artifacts/screenshots/notification-runtime/api37_large_text_dark_landscape.png`
- `artifacts/screenshots/notification-runtime/api37_talkback_labeled_focus.png`

These screenshots support UI/accessibility review only. They are not notification-format evidence.

## Future physical Google Pay validation instructions

This procedure is **pending** and must not be run without the device owner's explicit install and
collection approval. Use only a user-owned phone that the owner identifies by exact ADB serial. Do
not ask for, enter, observe or record a Google password, UPI PIN, OTP, CVV, bank credential or other
authentication secret.

1. Connect only the approved phone, run `adb devices -l`, copy its exact serial, then set
   `$env:ANDROID_SERIAL = "<approved-serial>"`. Re-run `adb -s $env:ANDROID_SERIAL get-state` and
   record `adb -s $env:ANDROID_SERIAL shell getprop ro.product.model`,
   `adb -s $env:ANDROID_SERIAL shell getprop ro.build.version.sdk`,
   `adb -s $env:ANDROID_SERIAL shell getprop ro.build.version.security_patch` and
   `adb -s $env:ANDROID_SERIAL shell getprop persist.sys.locale`. Stop if the serial or device is not
   the approved one; do not record account identifiers.
2. Build and install only the isolated variant with `.\gradlew.bat :app:installIsolated`. Confirm
   `adb -s $env:ANDROID_SERIAL shell pm path com.yatha.moneytracker.isolated`. Do not install, clear,
   upgrade or uninstall `com.yatha.moneytracker`.
3. Open the isolated **Money Tracker** launcher, go to Settings, read the disclosure, and use its
   affirmative action to open Android notification-access Settings. Grant access only through the
   normal Android UI. If Android/OEM restricted settings blocks access, record the result and stop;
   do not bypass, script or coach around the safeguard.
4. Confirm that Money Tracker reports both **Enabled** and **Listener: Connected to Android**. Open
   the separate **Money Tracker Sample Lab** launcher. Record Google Pay package version metadata
   only (never open or inspect account data) with:

   ```powershell
   adb -s $env:ANDROID_SERIAL shell dumpsys package com.google.android.apps.nbu.paisa.user |
       Select-String "versionName|versionCode"
   ```

   Select **Google Pay** as the only source and start one five-minute session. Do not select the
   fictional publisher or any other payment app.
5. Do **not** make a purchase solely for this test. The lab does not scan existing notifications;
   wait only for a newly arriving, ordinary notification caused by activity the owner already chose
   or authorized. If none arrives within five minutes, end with no evidence rather than broadening
   the source or duration.
6. Inspect every retained field on-device. Confirm automatic redaction, manually remove any name,
   handle, phone/account/card/reference value or other personal identifier it missed, and never
   review/export authentication or secret-bearing content. Mark each sample reviewed only after this
   inspection.
7. Export only by pressing the explicit export action and choosing an owner-approved destination in
   Android's document picker. Re-open the exported JSON and perform a second identifier/secret review
   before sharing or adding anything to the repository. An export is evidence for review, not proof
   of compatibility and not permission to activate a production profile.
8. End/clear the lab, revoke Money Tracker notification access in Android Settings, and verify the
   app shows disabled/disconnected. If cleanup is approved, uninstall only the isolated package with
   `adb -s $env:ANDROID_SERIAL uninstall com.yatha.moneytracker.isolated`; leave Google Pay, the
   regular Money Tracker package and all unrelated app data untouched.

## Current outcome and next evidence needed

Google Pay is still the first candidate because its official help explicitly distinguishes the app
notification from the bank SMS, but its exact Android content remains unpublished. To continue, the
owner must first review this implementation, then explicitly approve the pending physical procedure
above for one user-owned device and one Google Pay-only five-minute collection session. Exported
samples must be reviewed again before they enter the repository. Until those separate approvals and
format review occur, production intake remains closed.
