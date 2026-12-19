# Project Implementation Plan

This plan is ordered by dependencies and acceptance evidence. The product requirements are in the repository-root `requirements.md`; this plan describes how to implement and verify them. A feature is not considered complete just because its code exists: its relevant tests and acceptance evidence must also pass.

## Current state

The repository contains the Spring Boot modular monolith, PostgreSQL/Flyway schema, account and role management, catalog and location management, receipts, issues, transfers, stock search and low-stock filtering, and the initial React/TypeScript client. It also contains the Selenium E2E-01—03 suite and a GitHub Actions workflow for backend and browser tests.

The main prototype workflows are implemented. Confirm the latest GitHub Actions run is green and retain both uploaded report artifacts before using the 40–50% milestone as formally evidenced. The client is currently English-only and has no issue or transfer screens. Debt, customer sales, sales analytics, and reminder delivery are not implemented.

## Phases

| Phase | Scope | Status |
|---|---|---|
| 1. Foundation and access | Spring Boot, Java 21, PostgreSQL, Flyway, health check, session authentication, password hashing, ADMIN/MANAGER authorization, user management, last-admin protection. | Implemented; keep covered by backend tests. |
| 2. Reference data | Product and location management, SKU and active-name uniqueness, units, packaging conversions, archiving rules. A product with positive stock cannot be archived. | Implemented; keep covered by API and concurrency tests. |
| 3. Stock documents | Receipt, issue, and transfer drafts; package conversion; atomic posting; audit events; non-negative stock; quick one-line issue. | Implemented; keep covered by PostgreSQL integration and concurrency tests. |
| 4. Stock visibility | Per-location and total balances, product search, category/location filters, low-stock results, suggested reorder quantity. | Implemented; pagination and performance work remain. |
| 5. Prototype client and Selenium milestone | React/TypeScript client; E2E-01 sign-in and roles, E2E-02 catalog and location, E2E-03 receipt to stock; CI and report artifacts. | Implemented in the repository. Verify GitHub Actions and preserve backend and E2E report downloads. |
| 6. Resolve requirements and API gaps | Decide session versus refresh-token requirement and the missing MANAGER transfer footnote; add `traceability.md`; improve errors, localization, pagination, and query efficiency. | Next stabilization phase. |
| 7. Complete browser workflows | Add issue and transfer screens; add the requested Russian/English interface; improve responsive and accessible behavior. | Planned. |
| 8. Customers and pricing | Customer records and contact details; selling/purchase price history in KGS; authorization and auditing. | Planned foundation for sales and receivables. |
| 9. Sales and receivables | Customer sales with price snapshots, atomic stock reduction and receivable creation, full/partial payments, debt and overdue views. | Planned; depends on Phase 8. |
| 10. Sales performance | Period-based net units sold, revenue, average daily sales, last sale date, no-sales state, and optional configurable velocity categories. | Planned; depends on reliable posted sales and reversals. |
| 11. Debt reminders | Reminder scheduling, email delivery initially if confirmed, consent/opt-out handling, delivery history, safe retries, duplicate prevention. | Planned; depends on customer contacts and outstanding-debt data. Business decisions are open. |
| 12. Corrections and stock count | Linked reversals for posted documents; stock-count adjustment with a required reason; atomic stock, debt, and audit effects. | Planned. |
| 13. Import, export, and audit view | CSV export for stock and order lists; reviewed import of supported text-layer supplier PDFs; ADMIN audit history view. | Planned; PDF import is optional scope. |
| 14. Release readiness | Performance/load evaluation, security review, accessibility/usability sessions, backup and restore demonstration, final traceability and test evidence. | Planned. |

## Detailed order and completion criteria

### Phase 6 — Resolve requirements and API gaps

1. Resolve the authentication mismatch: the current application uses server-side sessions, while an earlier NFR-03 draft refers to refresh-token credentials.
2. Obtain the source footnote that qualifies whether MANAGER users may transfer stock. Do not infer a missing permission rule.
3. Create `traceability.md` mapping each requirement to API/UI behavior, migrations, automated checks, and acceptance evidence.
4. Add pagination and stable sorting to product, stock, and document lists; remove per-row database queries when loading product packaging and document lines.
5. Standardize error format and status codes, including security 401/403 responses; make validation messages work in both supported languages.

**Complete when:** decisions are documented, API contracts are stable, list queries are bounded and measured, and backend tests pass.

### Phase 7 — Complete browser workflows

1. Add accessible issue and transfer forms using the existing API.
2. Add Russian and English translations for navigation, forms, validation, empty states, and errors.
3. Check keyboard use, visible focus, labels, contrast, and 360 px viewport behavior.

**Complete when:** managers can complete receipt, issue, and transfer flows in the browser, and the UI checks pass in both languages at desktop and mobile widths.

### Phase 8 — Customers and pricing

1. Add customer create/view/update/deactivate flows while retaining historical references.
2. Add selling and purchase price history with KGS currency and valid-from dates.
3. Preserve unit-price snapshots on future sales so later price changes do not rewrite transaction history.
4. Define server-side access and audit rules for customer contact details and price changes.

**Complete when:** customer and price changes are validated, authorized, audited, and covered by API/database tests.

### Phase 9 — Sales and receivables

1. Add a sale draft with customer, due date, product lines, stock-unit quantity, and KGS unit price.
2. Post a sale atomically: verify and lock stock, decrement balances, save the sale and receivable, and record audit events in one transaction.
3. Add full and partial payment records and allocation rules; do not allow allocations above the available payment or outstanding balance.
4. Add customer- and sale-level debt views with original, paid, and outstanding amounts, due date, and overdue days.
5. Keep sales distinct from generic issues so internal use, damage, and transfers do not inflate sales metrics.

**Complete when:** posting and payment failures roll back fully; balances and receivables reconcile; permissions, audit, and concurrent operations are verified.

### Phase 10 — Sales performance

1. Add date-range, product, and category filters.
2. Calculate net posted units sold in the product's stock unit, KGS revenue, average daily quantity, last sale date, and a no-sales state.
3. Exclude or net out voided/reversed sales. Exclude transfers and non-sale issues.
4. Add configurable fast/medium/slow thresholds only after the business confirms meaningful thresholds; otherwise show numerical metrics without subjective labels.

**Complete when:** report values reconcile with posted sales and reversals and are covered for boundary dates, units, and empty periods.

### Phase 11 — Debt reminders

Before implementation, confirm the first delivery channel, provider, schedule, message text, customer consent/opt-out rules, manual-send permissions, and retry policy.

Then add a reminder log/outbox, configurable scheduling, send status and retry history, and duplicate prevention. Store credentials only in environment/secret configuration. Send reminders only for outstanding balances and to contacts allowed by the confirmed consent/opt-out rules.

**Complete when:** due and overdue cases send only according to the confirmed schedule; opt-outs are respected; failed delivery is visible and safely retryable; tests use a fake mail service rather than real customer addresses.

### Phase 12 — Corrections and stock count

1. Add linked reversal documents that preserve the original posted record and record opposite stock/debt effects.
2. Add administrator stock-count adjustments with a required reason and signed difference.
3. Prevent double reversal and ensure each operation is atomic and audited.

**Complete when:** replay/reconciliation matches every product/location balance and receivable to posted documents and their reversals.

### Phase 13 — Import, export, and audit view

1. Export filtered stock and reorder lists to CSV with clear units and totals.
2. If PDF import remains in scope, extract only regular text-layer tables, show a review step, and persist nothing until confirmed.
3. Provide an ADMIN audit view with actor, time, action, entity, and before/after values.

**Complete when:** exported values match selected filters, unsupported scanned PDFs fail clearly, and audit records cannot be edited through the application.

### Phase 14 — Release readiness

1. Benchmark stock-list p95 below 500 ms for 1,000 products, two locations, and 10 concurrent users; document dataset and environment.
2. Run an OWASP-oriented security review and resolve authentication design decisions.
3. Demonstrate one daily backup and a successful restore with data reconciliation.
4. Run usability sessions for the ten-line receipt and one-line issue; report time and SUS scores.
5. Complete responsive and accessibility checks at 360 px, including keyboard navigation.
6. Ensure `traceability.md`, CI runs, Selenium reports, and acceptance evidence are current.

## Testing strategy across phases

- **Domain/unit:** quantity rules, package conversions, debt calculations, overdue boundaries, and sales-velocity calculations.
- **API/security:** role boundaries, validation, error contracts, and authenticated access.
- **PostgreSQL integration:** Flyway, persistence, constraints, atomic postings/payments, and rollback via Testcontainers.
- **Concurrency:** overlapping archive/post, issue/receipt/transfer, payment allocation, and first-balance creation.
- **Selenium:** E2E-01—03 for prototype acceptance; extend with sale/payment/reminder flows when the client supports them.
- **CI:** run backend and browser suites on pushes and pull requests; retain Surefire and E2E artifacts as evidence.

Do not claim a phase complete until its defined acceptance criteria and evidence are available. Keep secrets, real customer details, and production data out of tests and the repository.
