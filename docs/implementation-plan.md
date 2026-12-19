# Prototype Implementation Plan

The source `requirements.md` document defines the product criteria. The first prototype prioritizes sign-in and roles, the catalog, storage locations, and one goods-receipt workflow.

1. **Foundation:** application build, PostgreSQL/Flyway configuration, migrations, and a health check.
2. **Access control:** sign-in/sign-out, password hashing, server-side roles, user management, and protection against deactivating or demoting the last administrator.
3. **Reference data:** catalog and storage-location CRUD, SKU/unit constraints, and product archiving.
4. **Goods receipt:** create and edit drafts; post atomically, increase balances, and record an audit event.
5. **Client and quality:** Russian/English navigation and forms, Selenium E2E-01–03, CI, and test reports.

The initial stock view is available with product search, category and location filters, total and per-location balances, a strict below-minimum filter, and a suggested quantity to order. Issue drafts and atomic posting are available, including a one-line quick-issue endpoint. Transfer drafts and atomic two-location posting are now available. Later iterations add reversals, stock-count adjustments, price history, full audit coverage, CSV/PDF support, backups, and performance/accessibility evaluation.

For each use case, link the requirements to the API, migration, checks, and acceptance evidence. Record these links in `traceability.md` before release.
