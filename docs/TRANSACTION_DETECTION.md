# Transaction detection foundation

Research checked 2026-12-19. The app now has a minimal notification-listener adapter and explicit
access flow (see `NOTIFICATION_LISTENER.md`), but this is still not working real-payment detection.
Every source format is synthetic-only, so the production service rejects all current profiles before
reading notification text. The app does not request SMS permissions, persist candidates or create
expenses from notifications.

## Current milestone boundary

Implemented:

- pure Kotlin structured notification input, deterministic parser and source registry;
- exact INR-to-paise conversion, Indian grouping, conservative status/direction classification;
- privacy-minimized `TransactionCandidate`, separate from `Expense`;
- pairwise definite/possible duplicate assessment;
- fictional fixtures covering success, failure, pending, credit, refund, reversal and rejection;
- a system-bound Android adapter, lifecycle/rebind state, bounded asynchronous intake and access UI;
- separate display of the Android grant and current listener binding, plus a clearly fictional
  debug-only device publisher/lab path for privacy-control validation;
- no new dependency, network permission, Room entity or schema change.

Not implemented:

- a review queue or persistence;
- real Google Pay, PhonePe, Paytm, CRED or bank-notification compatibility;
- automatic expense insertion, modification, merging or deletion;
- SMS ingestion.

## Android platform research

### Service and consent requirements

Android's [`NotificationListenerService`](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
is a system-bound service. A future implementation must declare a service with the
`android.service.notification.NotificationListenerService` action and protect it with
`android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`. This is not a normal runtime permission:
the user grants or revokes notification access in system Settings.

Use [`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`](https://developer.android.com/reference/android/provider/Settings#ACTION_NOTIFICATION_LISTENER_SETTINGS)
(available since API 22) to show the system list. On API 30+, the detail settings action can target
the app's component. An intent may still be unresolved on an OEM device, so the future UI needs a
safe fallback and must re-check access with `NotificationManager.isNotificationListenerAccessGranted`.
Access must be explained before opening Settings, requested only from a user action, and denial must
leave manual expense entry fully functional.

After the system connects, work starts at `onListenerConnected`. On Android N / API 24 and later,
notification-listener callbacks run on the main thread, so a future adapter must copy only the
required small fields and dispatch parsing/persistence off the callback. `requestRebind` is not a
permission request and cannot bypass a denial. Work-profile notifications can be unavailable, device
policy can block listeners, and the platform documents limits for low-RAM devices running Android Q
or earlier.

Android 8's [background execution limits](https://developer.android.com/about/versions/oreo/background)
do not stop system-bound services in the same way as ordinary background services; a notification
listener is explicitly one of the bound-service examples. That does not make delivery a durable
transaction feed. The process can die, access can be revoked, a service can disconnect, and a
notification can be missed or updated before processing. Future persistence still needs fast,
idempotent, transactional handling.

### Available structured fields and version behavior

A future Android adapter can read `Notification.EXTRA_TITLE`, `EXTRA_TEXT`, `EXTRA_BIG_TEXT` and,
when useful, text lines. These are application-supplied presentation fields, not a financial API; a
source can omit them or change their wording. Android documents the keys in
[`Notification`](https://developer.android.com/reference/android/app/Notification).

[`StatusBarNotification`](https://developer.android.com/reference/android/service/notification/StatusBarNotification)
provides the source package, notification id, unique record key and post time. `postTime` is when the
notification was posted and can differ from `Notification.when`; neither is automatically the
payment's actual time. `getOpPkg` can also differ from the owning package when a notification delegate
is used on newer Android versions. The domain input therefore records receipt/post time separately
and never invents an actual transaction time or analytics date.

Android 13+ may block access to sensitive settings for some sideloaded apps until the user explicitly
chooses “Allow restricted settings” in App info. Google's
[restricted-settings guidance](https://support.google.com/android/answer/12623953) warns users to
allow this only for a trusted developer. This extra friction must be explained; the app must never
coach users to bypass a warning without understanding it.

Android 15+ adds [OTP redaction for untrusted notification listeners](https://developer.android.com/about/versions/15/behavior-changes-all#otp-redaction).
Newer platform APIs also define `RECEIVE_SENSITIVE_NOTIFICATIONS` as a privileged
signature/preinstalled/known-signer/role permission, not a capability this ordinary app should expect.
Money Tracker neither needs nor requests it. The parser independently rejects OTP, UPI PIN, password,
passcode, CVV and authentication-code wording before amount classification.

### Google Play and privacy obligations

Notification text can expose financial/payment and authentication information, which Google Play
treats as personal and sensitive user data. The
[User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311) requires
secure handling, collection/use limited to the expected feature, a valid privacy policy and accurate
Data Safety disclosure. The
[permissions and sensitive APIs policy](https://support.google.com/googleplay/android-developer/answer/16558241)
requires access to be necessary for a disclosed current feature, requested in context, and designed
to respect denial. Before release, an in-app prominent disclosure and affirmative consent flow must
explain what notifications are inspected, local processing, retention, how to revoke access, and that
capture is best-effort. Store listing, in-app privacy policy and Data Safety answers must agree.

SMS access is out of scope. It would require a separate product and Play-policy analysis and must not
be bundled into notification-listener consent.

## Source feasibility and evidence

The package names below were verified against the publishers' current Google Play listings. That
verifies routing identity only. It does **not** verify any notification wording, guarantee that a
notification is emitted, or cryptographically validate the installed signer.

| Source | Package identity evidence | Notification format evidence | Current support claim |
|---|---|---|---|
| Google Pay (India) | [`com.google.android.apps.nbu.paisa.user`](https://play.google.com/store/apps/details?id=com.google.android.apps.nbu.paisa.user), Google LLC | No published stable payment-notification contract found | Identity allowlisted; synthetic fixtures only |
| PhonePe | [`com.phonepe.app`](https://play.google.com/store/apps/details?id=com.phonepe.app), PhonePe | No published stable payment-notification contract found | Identity allowlisted; synthetic fixtures only |
| Paytm | [`net.one97.paytm`](https://play.google.com/store/apps/details?id=net.one97.paytm), One97 Communications | No published stable payment-notification contract found | Identity allowlisted; synthetic fixtures only |
| CRED | [`com.dreamplug.androidapp`](https://play.google.com/store/apps/details?id=com.dreamplug.androidapp), Dreamplug Technologies | No published stable payment-notification contract found | Identity allowlisted; synthetic fixtures only |
| Bank applications | No bank/package pair and format verified in this milestone | Highly issuer/version/locale dependent | Unsupported; no guessed allowlist entries |

`PaymentSourceRegistry` therefore contains exactly the four identity-verified package names and labels
every profile `SYNTHETIC_FIXTURES_ONLY`. Package name alone is a routing signal, not proof that arbitrary
sideloaded code is genuine. Before enabling a real source profile, capture consented redacted samples,
verify publisher/package/signing evidence, define version/locale coverage and add source-specific
contract tests. Eligible bank apps must go through the same process one at a time.

## Parser architecture

```text
ephemeral structured input
  package + title/text/expanded text + post time + id/key
       │
       ├─ source allowlist
       ├─ secret / promotion / balance rejection
       ├─ exact INR amount extraction
       ├─ status + direction classification
       ├─ optional merchant/reference extraction
       └─ hash notification identity + structured fingerprint
              │
              ├─ Candidate (always NEEDS_REVIEW)
              ├─ Ambiguous(reason)
              └─ Unrecognized(reason)
```

The parser is pure Kotlin under `domain/detection`. It has no Android, Room, logging or network API.
Raw title/text/expanded text exist only in the input passed to `parse`; no result retains them.

Supported **synthetic** grammar:

- INR markers `₹`, `INR`, `Rs` and `Rs.` followed by ASCII digits;
- whole rupees, one/two paise digits, and grouping such as `1,250.75` and `1,23,456.78`;
- outgoing markers such as paid, sent, transferred and debited;
- incoming markers such as received and credited;
- successful, failed, declined, pending/processing, refund and reversal wording;
- counterpart in explicit `paid/sent … to …` or `received … from …` forms;
- explicit UPI reference, UTR, transaction id, txn id or reference labels.

Safety rules:

- conversion delegates to the existing exact `RupeeAmountParser`; no `Float`/`Double` is used;
- zero, signed, more-than-two-decimal, malformed-grouping and above-maximum values are rejected;
- two distinct monetary values are ambiguous; repeating the same value across title/body is allowed;
- available/account/closing-balance content is rejected rather than selecting a nearby number;
- cashback, reward, offer, coupon and promotional content is rejected;
- secret/authentication wording is rejected before extraction;
- conflicting or absent status/direction and multiple references are explicit ambiguity results;
- a missing merchant or reference stays `null`;
- refund, reversal and incoming candidates are `NOT_AN_EXPENSE`; failed/pending are `UNSETTLED`;
- only a successful outgoing candidate is `POTENTIAL_EXPENSE`, and even it remains `NEEDS_REVIEW`.

These generic rules deliberately favor false negatives. They are not proof that any current real
payment-app notification will parse.

## Candidate model and time semantics

`TransactionCandidate` is not an `Expense`. It holds:

- stable candidate id derived from a SHA-256 notification-identity hash;
- payment source, positive `Long` paise and explicit `INR` currency;
- optional merchant/counterparty and normalized explicit reference;
- direction, status, confidence, review status and expense eligibility;
- notification identity hash and a structured duplicate fingerprint;
- notification receipt/post time;
- nullable actual transaction time and nullable transaction calendar date.

The current parser always leaves actual transaction time/date null. When a user later confirms a
candidate, the UI must obtain or ask for the calendar date that will become `Expense.transactionDate`.
It must not silently copy notification post time and call it the payment time. Confirmation is also
where category/description and any merchant correction belong.

Candidate ids, identity hashes and fingerprints contain no raw notification text or raw notification
key. The normalized reference remains in memory because explicit extraction is part of the domain
result; a persistence design should prefer a source-scoped reference hash unless display is necessary.

## Duplicate assessment

`TransactionDuplicateDetector` is pairwise and side-effect free.

| Evidence | Result | Reasoning |
|---|---|---|
| Same hashed notification key/identity, same fingerprint | Definite duplicate: replay | Same system notification delivered again/replayed after reconnect |
| Same hashed notification identity, changed fingerprint/status | Definite duplicate: update | Update the candidate; do not add another row |
| Same source + same normalized reference + consistent amount/currency/direction | Definite duplicate | Reference is strong only inside its source namespace and with consistent core fields |
| Same source/reference but conflicting core fields | Possible duplicate | Inconsistent data needs review, not silent merging |
| Same reference across different sources with consistent core fields | Possible duplicate | Could be payment-app plus bank reporting, but reference namespaces are not proven equivalent |
| Same amount/currency/direction + same known normalized merchant within 10 minutes | Possible duplicate | Useful without a reference, never strong enough for automatic merging |
| Amount match only | Distinct | Amount alone is never duplicate evidence |
| Same details outside 10 minutes | Distinct | Preserves repeated legitimate payments |

No rule changes or deletes an existing `Expense`. Possible duplicates must be shown for review. The
current foundation cannot guarantee cross-source deduplication when references are missing/different,
nor can it guarantee that identical nearby payments are the same transaction.

## Proposed persistence and atomicity (not implemented)

Room remains schema version 2. A future, separately approved migration could add a review queue and
delivery-receipt table without changing `expenses`:

```sql
CREATE TABLE detected_transaction_candidates (
    candidate_id TEXT NOT NULL PRIMARY KEY,
    source TEXT NOT NULL,
    notification_identity_hash TEXT NOT NULL,
    amount_minor INTEGER NOT NULL,
    currency_code TEXT NOT NULL,
    merchant TEXT,
    direction TEXT NOT NULL,
    status TEXT NOT NULL,
    source_scoped_reference_hash TEXT,
    duplicate_fingerprint TEXT NOT NULL,
    notification_received_at INTEGER NOT NULL,
    transaction_occurred_at INTEGER,
    transaction_epoch_day INTEGER,
    review_status TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    CHECK (amount_minor > 0),
    UNIQUE (source, notification_identity_hash)
);

CREATE UNIQUE INDEX index_detected_candidate_source_reference
ON detected_transaction_candidates(source, source_scoped_reference_hash)
WHERE source_scoped_reference_hash IS NOT NULL;
```

The write path should use one Room transaction: insert/upsert the delivery identity, update the same
candidate for notification updates, query possible matches, and store the review flag. Database unique
constraints provide persistent idempotency across process death/reconnect; in-memory checks alone do
not. A later confirmation transaction should insert one `Expense` and mark the candidate confirmed
atomically, with a foreign/link identifier if the product needs provenance. It must never overwrite an
existing manually entered expense.

Before approving that schema, decide retention/deletion, whether merchant text is necessary, whether
reference display is needed, and how hashes are keyed to resist offline guessing. Raw notification
payloads, OTPs, PINs, passwords, CVVs, full account/card details and unrelated notification content
must never enter the database.

## Real-world limitations and next verification

Public-source verification on 2026-12-19 found official descriptions of Google Pay/Paytm app
notifications, CRED push-communication channels, PhonePe/Paytm in-app history and Indian bank
SMS/e-mail alerts, but no stable Android title/body contract. Receipts, SMS, in-app history and
unattributed screenshots remain explicitly excluded. See `NOTIFICATION_VALIDATION.md` for sources
and classification. Consequently every profile remains `SYNTHETIC_FIXTURES_ONLY`.

The test-only contract envelope now records package, optional known versions, locale, evidence
source, redacted title/body, exact expected classification and known limitations. Fictional Google
Pay positive/negative/ambiguous cases live separately from an empty verified-fixture collection.
The debug-only lab can gather future evidence after approval, but an export is not verification by
itself and cannot change a production profile. Its lifecycle/privacy controls were exercised on
clean API 24 and API 37 emulators with a separate fictional publisher: 80/80 isolated instrumented
tests passed on each, grant/connect state stayed distinct, revocation cleared active data, secrets
were rejected, identifiers were redacted and no expense was created. No physical device or real
payment notification was used, so this adds no real-source compatibility claim.

- Users can disable notification access, app notifications or individual payment channels.
- Sources can omit, localize, group, truncate, redact, update or completely change notifications.
- A notification confirms what the source chose to present, not bank settlement finality.
- Refund/reversal may arrive later; pending may be updated in place or posted as another notification.
- A payment app and bank app can report the same payment with different/missing references.
- Device policy, work profiles, low-RAM behavior, process death, OEM changes and Android security
  redaction can reduce capture.
- Package identity does not itself validate the installed application's signing certificate.
- Notification receipt time is not necessarily transaction time.
- No synthetic test establishes real-source compatibility.

Recommended next phase, only after separate approval:

1. review the implemented disclosure together with the privacy policy, Play listing and Data Safety plan;
2. after explicit install/collection approval, gather opt-in, manually redacted Google Pay samples
   for one source/version/locale and record evidence provenance;
3. add source-specific contract tests and activate a profile only after evidence review;
4. separately approve and test a non-destructive Room migration for the review queue;
5. build review UI; keep confirmation mandatory before creating an expense;
6. repeat lifecycle/revoke/reconnect on the separately approved physical/OEM environment; the clean
   API 24 and API 37 emulator matrix is complete.
