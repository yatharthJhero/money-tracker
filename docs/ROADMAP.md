# Roadmap

## Now — MVP foundation
- [x] Android project and GitHub repository
- [x] Expense domain model (`Expense`, `ExpenseCategory`, unit tests)
- [x] Local persistence: Room data layer (entity, DAO, database, mapper, repository) with JVM and instrumented tests
- [x] Persistence wired into the app (`ExpenseViewModel` + manual wiring in `MainActivity`)
- [x] Add expense form (amount in INR, category, optional description, date ≤ today; validation, saving and feedback states)
- [x] Transaction list (newest first, reactive, empty state; survives app restart)
- [x] Monthly INR spending analytics: total/count/daily average, category totals/counts/percentages, highest category, historical month navigation and reactive updates (D-020)
- [x] Four-destination app shell: Home dashboard, searchable Transactions, dedicated Analytics and functional Settings, with bounded saved-state navigation (D-021)
- [x] Dedicated Add/Edit experiences and real-data dashboard with top categories and five recent expenses
- [x] Finance-oriented responsive design system plus persisted System/Light/Dark appearance (D-022)
- [x] Pure Kotlin transaction-detection foundation: synthetic-only parser, separate review candidate, conservative source registry and duplicate evidence rules (D-023, D-024)
- [x] Minimal notification-listener lifecycle adapter and explicit access disclosure/status UI, with every synthetic-only profile closed in production (D-025, D-026)
- [x] Time-zone-independent transaction dates: epoch day, database version 2 with a non-destructive migration (D-015; see `TRANSACTION_DATES.md`)
- [x] Policy for version-1 dates the migration cannot recover (D-016: UTC date, limitations documented)
- [ ] Upgrade the regular installation (separate approval; run the read-only count in `TRANSACTION_DATES.md` §7 first)
- [ ] Before MVP release (see `TECHNICAL_REVIEW.md`):
  - [x] Align the catalog with resolved versions (Lifecycle 2.9.4, Activity Compose 1.8.2, Core KTX 1.16.0); no runtime change (D-017)
  - [x] Keep add/edit form input across process death (`SavedStateHandle`, D-018)
  - [x] Refresh the default date on resume when the user has not chosen one (D-019)
  - [x] Responsive rows and accessibility: one-line amounts, long descriptions, live validation errors, radio semantics, headings, scrollable delete details and explicit touch targets
  - [x] Lint cleanup: unused template colours, redundant activity label
  - [x] Run the expense-management isolated instrumented suite on API 24 and API 37
  - [ ] Complete the manual checklist on API 24 and API 37, including TalkBack and large-font landscape checks
  - [ ] Developer manual test pass (`MANUAL_TESTING.md`)
    - Partial API 24 acceptance on 2026-12-18: add/format/edit/cancel/delete/reopen persistence/rotation passed; themes, large fonts and TalkBack remain pending.
- [x] Unit tests and basic UI tests (JVM unit tests, Room instrumented tests, basic Compose UI tests)
- [x] Edit and delete an expense from the UI (edit screen with validation; delete with confirmation)

## Next — Usability and validation
- [ ] Run developer manual acceptance for the new shell on API 24 and API 37, especially physical TalkBack, landscape, historical/empty month navigation and edit/delete flows
- [ ] Recheck theme switching and 200% text on API 24; API 37 automated/visual coverage exists, but is not a substitute for developer acceptance
- [ ] Test with a few students and working professionals
- [ ] Observe where people struggle
- [x] Improve dashboard/transaction empty states while preserving edit/delete access
- [x] Design detected-vs-manual separation, review state and duplicate policy without requesting notification access (`TRANSACTION_DETECTION.md`)
- [x] Implement an engineering consent/disclosure flow, denial/revocation handling and live access status (`NOTIFICATION_LISTENER.md`)
- [ ] Validate the implemented wording, privacy policy, Play listing and Data Safety plan together before distribution
- [ ] Obtain consented, manually redacted notification-format evidence per source/version/locale; package identity alone is not compatibility
- [ ] Separately approve a non-destructive Room migration and review-queue UI; no candidate may silently create an expense
- [ ] CSV export / import only if user need supports it

## Later — Evidence-dependent
- [ ] Statement import
- [ ] Enable one real notification format only after evidence/contract/privacy review; the service exists but all current profiles are production-disabled
- [ ] Merchant normalization and categorization assistance
- [ ] Recurring-payment indicators
- [ ] Plain-language insights

Do not treat later items as committed scope. Reprioritize based on evidence.
