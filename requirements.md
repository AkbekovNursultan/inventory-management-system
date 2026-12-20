# Requirements and acceptance criteria

## Purpose and stakeholders

The system helps a small trader manage goods across several storage locations, record stock movements, track customer debts, and understand which products sell well. The first case is an electrical-goods business with 250+ product names, two storage locations, and three users. The application is general; electrical goods are sample data. Prices and quantities used for testing are synthetic.

Stakeholders:

- **Administrator (owner):** manages users, catalogue, customers, prices, corrections, debt follow-up, and audit history.
- **Manager (employee):** records deliveries, issues, transfers, sales and payments, and checks stock and sales performance.
- **Customers:** buy goods, may owe money, and can receive a PDF debt report from the owner or the employee.
- **Thesis supervisor and committee:** assess the design and implementation against documented requirements.
- **Other small businesses:** future users whose needs are not assumed to match the first case exactly.

## Functional requirements

| ID | Requirement | Priority | Acceptance criteria |
|---|---|---:|---|
| FR-01 | Users can log in and log out. Passwords are stored only as hashes. | Must | Valid credentials grant access; invalid credentials do not. The stored value is not the submitted password. |
| FR-02 | ADMIN and MANAGER roles are enforced server-side. | Must | A manager cannot call an admin-only operation by changing the browser request. Unauthenticated API calls are rejected. |
| FR-03 | An administrator can list users, create accounts, change roles, and activate/deactivate users. | Must | Only an active ADMIN can manage accounts. Password hashes are never returned. A deactivated user is rejected on the next request. The last active ADMIN cannot be deactivated or demoted. |
| FR-04 | Products have a unique SKU, name, category, unit, specification, minimum level, and archived flag. | Must | Duplicate SKU is rejected. Archived products remain in history and cannot be added to new documents. PIECE values are integral; METRE values may be fractional. A product with positive stock cannot be archived. |
| FR-05 | Administrators can define storage locations. | Must | Locations can be selected in stock documents; duplicate active names are rejected. |
| FR-06 | A receipt adds goods to a location only when posted. | Must | Draft creation/editing does not change stock. Posting adds every valid line. |
| FR-07 | An issue removes goods and cannot make stock negative. A quick form supports a one-line issue. | Must | Posting fails atomically if any line exceeds available stock. The quick form meets the NFR-04 time target. |
| FR-08 | A transfer moves goods between two locations atomically. | Must | Source and destination differ. Either both balances change or neither does. |
| FR-09 | An administrator can post a stock-count adjustment with a required reason. | Should | User enters the counted quantity; the system records the signed difference and reason. |
| FR-10 | Users can view stock per product, per location, and total, and search/filter it. | Must | Search supports name and code; category filter narrows results; totals equal location balances. |
| FR-11 | The system keeps selling and purchase price history in KGS. | Should | Each price has a type and valid-from date; current price is the latest valid entry. Product view shows current selling price. |
| FR-12 | Alert when total product stock is strictly below its minimum. Provide a suggested reorder quantity. | Must | Alert behavior is correct below, at, and above minimum. The order list includes a suggested quantity. |
| FR-13 | Key stock, price, product, user, customer, sale, payment, and debt-report changes are audited. | Must | ADMIN can see actor, time, action, entity, and before/after data for covered changes. |
| FR-14 | Interface supports Russian and English. | Should | Navigation, forms, validation, empty states, and errors have both translations. |
| FR-15 | Users can export stock and goods-to-order lists as CSV. | Could | Export reflects selected filters with clear column names and quantities. |
| FR-16 | Users can import text-layer supplier PDFs with a regular table after reviewing extracted rows. Scanned PDFs are unsupported. | Could | Data is not saved until confirmed; scanned PDF produces a clear unsupported-file message. |
| FR-17 | Users can manage customer records and contact details. | Must | Authorized users can create, view, update, and deactivate customers. A customer record includes a name and an optional email; the phone is required for a customer who owes money, it is checked and stored in international form (+996...); it remains available in historical sales after deactivation. |
| FR-18 | Users can create and post customer sales. A posted sale reduces stock and records the amount owed. | Must | Drafts do not affect stock or debt. Posting validates stock, snapshots each line's unit price in KGS, and atomically records stock effects and the customer receivable. The same sale is not also recorded as a separate issue. |
| FR-19 | Users can record full and partial customer payments. | Must | Each payment has an amount, currency (KGS), date, method, and actor. Outstanding debt equals posted sale totals minus recorded payments. A fully paid sale has zero outstanding balance. |
| FR-20 | Users can view outstanding and overdue debts by customer and sale. | Must | Results show customer, sale reference, sale date, due date, original amount, paid amount, outstanding amount, and days overdue. Overdue status is based on the configured business date/time zone and due date. |
| FR-21 | Authorized users can get a PDF debt report of a customer. | Should | The PDF shows the customer name and phone, the date of creation, each unpaid sale with date, amount, paid amount, balance, due date and overdue mark, and the total in KGS. The total equals the ledger. The PDF is not stored and each creation is audited. Optionally (Could), the PDF holds a QR code with a wa.me link and a standard text for the phone number of the customer; the owner or the employee sends the message himself. |
| FR-22 | Users can assess product sales performance over a selected period. | Should | For each product, show net quantity sold in its stock unit, sales revenue in KGS, average daily quantity sold, last sale date, and a distinct no-sales state. Results can be filtered by category and period. Voided or reversed sales are excluded or netted out. |
| FR-23 | The system can classify products by sales velocity. | Should | Fast-, medium-, and slow-moving thresholds are configurable and documented. Classification is based on posted sales over a selected period, not transfers or non-sale issues. Products with no sales are reported separately. |
| FR-24 | Administrators can correct or cancel sales and payments without deleting their history. | Must | Posted records are immutable. Corrections use linked reversals or adjustments with a required reason; stock, debt, and audit effects are atomic and traceable. |

## Roles for customer sales and debt management

- **ADMIN:** all manager capabilities; manage users, customers, product prices, the standard text of the debt report message, correction/reversal permissions, and full audit history.
- **MANAGER:** view and create customers, create/post sales, record payments, view stock, customer balances, overdue lists, debt reports, and sales analytics. A manager cannot change the standard text of the debt report message or alter posted financial records.
- Only authorized users can view customer contact and debt information. All access-changing and financial operations are checked by the server.

The source requirements supplied with the project did not include the footnote that qualifies manager transfers. Transfer permissions remain subject to confirmation; this document does not infer that missing condition.

## Sales, receivables, and debt reports

- A sale records its customer, unique reference, creator, creation time, posting time, due date, line quantities, stock units, and KGS unit-price snapshots.
- Draft sales can be edited or deleted and do not affect stock or customer debt. Posting is one transaction: validate and lock stock, decrement balances, persist sale lines and receivable, and record the audit event.
- Payments are separate immutable entries linked to a customer and, where applicable, one or more sales. The system must prevent payment allocations from exceeding the amount available to allocate. Partial payments reduce the outstanding balance.
- Overdue debt is derived from the outstanding balance and due date; it is not manually toggled. A paid sale is not overdue.
- A debt report is a PDF built by the server for one customer from posted sales and payments. It is not stored, and each creation is audited. The system sends nothing by itself: the owner or the employee sends the report, optionally through a WhatsApp chat opened from a QR code (a wa.me link). Automatic sending (e-mail, Telegram, WhatsApp business interface) is out of scope and possible future work.
- Product sales metrics use posted sales only. Transfers do not count as sales. Issues for internal use or damage do not count as sales unless a separate business rule explicitly classifies them.

## Stock document lifecycle and rules

```text
DRAFT -> POSTED -> CANCELLED (by posting a linked reversal document)
```

- Drafts can be edited or deleted and do not affect stock.
- Posting is final for the document's values. A correction creates a linked reversal through `cancels_id`, or an adjustment with a reason.
- Every document stores its creator, creation time, poster, and posting time.
- Receipt, issue, transfer, and sale line quantities are positive; document type determines signed stock effects. Adjustment records the signed difference between counted and recorded stock.
- Quantity is never edited directly through a product or balance form.
- Posting is one database transaction. If validation or a write fails, document, balances, receivables, and audit event all roll back.
- Balances never go negative. A transfer has different source/destination locations. Quantities are positive except a signed adjustment difference; PIECE values are whole numbers.
- A posted document's effects are immutable. Reversal preserves the original and records the opposite effect.

## Non-functional requirements

| ID | Quality target | Acceptance evidence |
|---|---|---|
| NFR-01 | Stock list for 1,000 products and two locations returns below 500 ms at p95 with 10 concurrent users. | Load test on deployed environment; report setup, data set, and percentiles. |
| NFR-02 | For each product/location, balance equals signed effects of posted lines. No posting makes stock negative. Receivables equal posted sales minus allocated payments. | Reconciliation after normal and concurrent operations, including simultaneous first receipts and payments. |
| NFR-03 | All routes except explicitly public authentication/bootstrap routes require valid credentials; roles enforced; passwords hashed; inactive users lose access immediately; input validated; OWASP Top Ten risks reviewed. | Positive/negative API authorization cases and documented risk review. The authentication design must explicitly resolve whether session cookies or refresh-token credentials are required. |
| NFR-04 | New user posts ten-line receipt without help within 5 minutes; one-line issue ≤30 seconds; mean SUS ≥68. | Timed sessions and SUS questionnaires; report participant count and method. |
| NFR-05 | Main flows work at 360 px; forms have labels, keyboard access, visible focus, sufficient contrast, and clear errors. | Viewport review and keyboard/form accessibility checklist. |
| NFR-06 | Daily database backup is produced and one restore is demonstrated. | Backup/restore log and data consistency check after restore. |
| NFR-07 | Code is separated into modules/layers; schema uses versioned migrations; critical flows have automated checks and requirement traceability. | Repository structure, migration history, CI results, and links in `traceability.md`. |
| NFR-08 | Customer contact and debt data is protected and used only for authorized business purposes. | Role tests, audit evidence, secured transport, and documented retention/access rules. |
| NFR-09 | A debt report is correct and quick to produce. | The total equals the ledger in reconciliation tests; a report is created in less than 3 seconds for a customer with up to 100 unpaid sales (target, to be measured). |

## First prototype scope and milestone

The first pre-defense prototype prioritizes sign-in and roles, catalogue, locations needed by stock operations, and one receipt-document flow. The 40–50% milestone also requires a working Selenium framework and passing browser sequences E2E-01 through E2E-03 in `docs/testing-strategy.md`, CI, and test-report evidence.

The current browser flows cover sign-in and roles, catalogue/location setup, and receipt posting with stock verification. Customer debt workflows, debt reports, and sales-velocity analytics are later increments and are not represented as completed by the existing E2E cases.

## Open decisions before implementing debt reports and sales analytics

1. Confirm the standard text of the WhatsApp message in the debt report.
2. Confirm whether the manager may produce debt reports (allowed for now, because the manager already sees debts).
3. Define due-date defaults, allowed payment methods, and whether one payment can be allocated across several sales.
4. Confirm the business thresholds for fast-, medium-, and slow-moving products, or keep the initial feature as numerical metrics without labels.
5. Resolve the authentication requirement: the current application uses server-side sessions, while an earlier NFR-03 draft required refresh-token credentials.
