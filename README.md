# Inventory Management System

Starter foundation for an inventory system that tracks goods across multiple storage locations. The external `requirements.md` document provided for this project is the source of product requirements.

## Stack

- Java 21, Spring Boot, Maven;
- REST API and modular monolith;
- PostgreSQL and Flyway for versioned schema migrations;
- React + TypeScript (planned client for Selenium browser scenarios).

## Structure

```text
backend/
  src/main/java/.../InventoryApplication.java
  src/main/resources/db/migration/
  src/test/java/...
docs/
  architecture.md
  implementation-plan.md
```

The backend is organized into business modules (`identity`, `catalog`, `locations`, `inventory`, `audit`). Within each module, code is grouped by responsibility into `api`, `dto`, `service`, `entity`, `repository`, and `domain` packages, and dependencies flow from controllers to services to repositories. Posting a stock document will be handled as a single transaction.

## Launch

JDK 21, Maven, and PostgreSQL are required. Configure the connection with the `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` environment variables. Start the API with `mvn -f backend/pom.xml spring-boot:run`. PostgreSQL must have an `inventory` database and a user matching the configured variables.

To create the initial administrator, also set `APP_BOOTSTRAP_ADMIN_USERNAME` and `APP_BOOTSTRAP_ADMIN_PASSWORD` (at least 12 characters). The password is stored as a BCrypt hash. The bootstrap account is created only when that username does not already exist.

Authentication uses an HTTP session cookie and CSRF protection. First fetch `GET /api/v1/auth/csrf`, then send its token in the `X-XSRF-TOKEN` header for `POST /api/v1/auth/login` and other state-changing requests. `POST /api/v1/auth/logout` ends the session; `GET /api/v1/auth/me` returns the current user and role.

Active administrators can manage accounts through `GET` and `POST /api/v1/admin/users`, `PATCH /api/v1/admin/users/{id}/role`, and `PATCH /api/v1/admin/users/{id}/status`. These endpoints never return password hashes. The last active administrator cannot be demoted or deactivated.

Products are available at `/api/v1/catalog/products`; storage locations are available at `/api/v1/locations`. Authenticated users can list and view them; only ADMIN can create, update, archive products, or manage locations. Product records use `PIECE` or `METRE` as their stock unit and can define package conversions, such as a coil containing 100 metres. Package quantities are converted to the product's base unit when a future receipt is posted. Products and locations are archived/deactivated rather than deleted so references remain available for history.

ADMIN and MANAGER can manage receipt drafts at `/api/v1/inventory/receipts`; only the draft creator or an ADMIN can edit, delete, or post a draft. A direct-quantity line sends `quantity` in the product's base unit. A packaged line sends `packagingId` and `packageCount`; optional `sourceQuantityPerPackage` and `quantity` preserve and validate source columns such as `QTY` and `TALQTY`.

For example, 20 cartons × 180 pieces = 3,600 pieces:

```json
{
  "locationId": "<location-uuid>",
  "lines": [
    {
      "productId": "<product-uuid>",
      "packagingId": "<packaging-uuid>",
      "packageCount": 20,
      "sourceQuantityPerPackage": 180,
      "quantity": 3600
    }
  ]
}
```

Creating or editing a draft does not change stock. `POST /api/v1/inventory/receipts/{id}/post` posts it atomically, increments balances, and records an audit event. Each line retains its source values and a snapshot of the package conversion used.

ADMIN and MANAGER can create, edit, and delete issue drafts at `/api/v1/inventory/issues`. Only the draft creator or an ADMIN may edit or post it. Posting checks and locks balances before decrementing them; if any line exceeds available stock, the whole operation fails without changing balances. `POST /api/v1/inventory/issues/quick` posts a one-line issue in one transaction for the quick-issue workflow.

ADMIN and MANAGER can create, edit, and delete transfer drafts at `/api/v1/inventory/transfers`. A transfer requires two distinct active locations. Posting locks both locations and affected product balances in a stable order, then debits the source and credits the destination in one transaction. If source stock is insufficient, neither balance changes.

ADMIN and MANAGER can view stock through `GET /api/v1/inventory/stock`. Optional `query` searches product name and SKU, `category` filters by category, `locationId` limits the returned per-location balances, and `belowMinimum=true` returns products whose total stock is strictly below their configured minimum. Each product result includes the total across all locations and a suggested order quantity equal to the gap to the minimum.

Open the repository root (the directory containing this `pom.xml`) in IntelliJ IDEA and reload the Maven project. IntelliJ will import the `backend` module and resolve Spring/JPA annotations from its dependencies. Set the Project SDK and Maven runner JDK to Java 21.

A product cannot be archived while any location holds it; the request returns 409.

The browser client is in `frontend/` (see its `README.md`). Browser tests are in `e2e/`; all test levels and how to run them are described in `docs/testing-strategy.md`.

Run the tests with `mvn -f backend/pom.xml test`. Docker must be running: the integration tests start a temporary PostgreSQL container with Testcontainers and never touch a local database.
