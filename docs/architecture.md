# Architecture

## Context

A modular monolith: one Spring Boot API and PostgreSQL. This fits the initial use case (a few users and two storage locations) and keeps transactional operations within a single application boundary. The browser client is planned separately in React/TypeScript; the API remains the sole place for enforcing access control and business rules.

## Modules

- `identity`: accounts, ADMIN/MANAGER roles, sign-in, and active-account checks.
- `catalog`: products, categories, and price history.
- `locations`: storage locations.
- `inventory`: documents and balances, search, threshold alerts, and reorder lists.
- `audit`: immutable change events.

The backend is feature-first: each module is a package under `com.inventory`, and inside it code is grouped by responsibility. A package exists only when the module has code for it:

- `entity`: JPA entities and embeddable keys, including the database mapping.
- `dto`: request and response types exposed by the API.
- `repository`: Spring Data repositories.
- `service`: use cases and Spring components that implement them (for example the user-details service and request filter in `identity`).
- `api`: REST controllers.
- `domain`: domain-only types and rules that are not persisted entities, such as enums (`UserRole`, `ProductUnit`, `DocumentStatus`, `DocumentType`) and `InventoryPrincipal`.

Current layout:

| Module | Packages |
| --- | --- |
| `identity` | `api`, `domain`, `dto`, `entity`, `repository`, `service` |
| `catalog` | `domain`, `entity`, `repository` |
| `locations` | `entity`, `repository` |
| `inventory` | `domain`, `entity`, `repository` |
| `audit` | `entity`, `repository`, `service` |
| `common` | `domain` |

Cross-cutting configuration (`SecurityConfiguration`, `ApiExceptionHandler`) lives in `com.inventory.config`; types shared by all modules live in `com.inventory.common`. Modules record changes through `AuditService`. Controllers contain no business rules. Modules interact through service interfaces rather than accessing each other's tables; the existing entity associations (for example `inventory` referencing `catalog`, `locations`, and `identity` entities, and `audit` referencing `identity`) are the only cross-module links.

## Data and invariants

Flyway owns the schema; Hibernate validates it (`ddl-auto=validate`). `stock_document` and its lines preserve operation history, while `stock_balance` is an updated projection for fast lists. Balances can only be changed by a document-posting use case within a single transaction. Before issuing stock, balance rows are locked in a stable order. Missing product/location pairs are handled with a safe insert and retry/check so simultaneous first receipts are not lost. The audit event is written in the same transaction.

The `PIECE` and `METRE` units are stored to three decimal places; application validation requires whole-number quantities for `PIECE`. Stock effects are recalculated from posted lines and used to reconcile the balance projection. Corrections are made with a reversal document or an adjustment with a reason.

## API and security

The HTTP API uses the `/api/v1` prefix. Sign-in and CSRF-token bootstrap are public; all other API requests require an authenticated user. Authentication uses a server-side session cookie, with CSRF tokens on state-changing requests. The active account and current role are reloaded on every request so deactivation or role changes take effect immediately. Method security is enabled for server-side role checks. Passwords are stored as BCrypt hashes. Errors raised while handling a request are returned as RFC 9457 problem details; broken business rules use `DomainRuleException` and return 400. Secrets and environment-specific settings are not committed.

## Schema outline

Migration `V1` establishes the core tables: `app_user`, `product`, `location`, `stock_document`, `stock_document_line`, `stock_balance`, and `audit_event`. Price history and tokens will be added in separate migrations when those use cases enter implementation. This is an initial schema scaffold and will be refined alongside the domain models.
