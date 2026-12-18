# Architecture

## Context

A modular monolith: one Spring Boot API and PostgreSQL. This fits the initial use case (a few users and two storage locations) and keeps transactional operations within a single application boundary. The browser client is planned separately in React/TypeScript; the API remains the sole place for enforcing access control and business rules.

## Modules

- `identity`: accounts, ADMIN/MANAGER roles, sign-in, and active-account checks.
- `catalog`: products, categories, and price history.
- `locations`: storage locations.
- `inventory`: documents and balances, search, threshold alerts, and reorder lists.
- `audit`: immutable change events.

Each module is organized into `api` (HTTP DTOs and controllers), `application` (use cases), `domain` (rules and types), and `persistence` (repositories and database mapping) layers. Controllers contain no business rules. Modules interact through application interfaces rather than accessing each other's tables.

## Data and invariants

Flyway owns the schema; Hibernate validates it (`ddl-auto=validate`). `stock_document` and its lines preserve operation history, while `stock_balance` is an updated projection for fast lists. Balances can only be changed by a document-posting use case within a single transaction. Before issuing stock, balance rows are locked in a stable order. Missing product/location pairs are handled with a safe insert and retry/check so simultaneous first receipts are not lost. The audit event is written in the same transaction.

The `PIECE` and `METRE` units are stored to three decimal places; application validation requires whole-number quantities for `PIECE`. Stock effects are recalculated from posted lines and used to reconcile the balance projection. Corrections are made with a reversal document or an adjustment with a reason.

## API and security

The HTTP API uses the `/api/v1` prefix. Only sign-in is public. Once the session/refresh-token mechanism is selected, all other API requests will require an authenticated user; roles will be enforced server-side at the use-case and/or controller level. Passwords are stored only as secure hashes. Secrets and environment-specific settings are not committed.

## Schema outline

Migration `V1` establishes the core tables: `app_user`, `product`, `location`, `stock_document`, `stock_document_line`, `stock_balance`, and `audit_event`. Price history and tokens will be added in separate migrations when those use cases enter implementation. This is an initial schema scaffold and will be refined alongside the domain models.
