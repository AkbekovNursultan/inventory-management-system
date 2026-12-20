# Testing strategy

## Levels

| Level | Tools | Location | Needs |
| --- | --- | --- | --- |
| Unit | JUnit 5, Mockito | `backend/src/test` | JDK 21 |
| API, database, transaction, concurrency | Spring Boot Test, MockMvc, Testcontainers PostgreSQL | `backend/src/test` | JDK 21, Docker |
| Browser end-to-end | Selenium, JUnit 5, Chrome | `e2e/src/test` | JDK 21, Docker, Node.js 24, Google Chrome |

H2 is not used: locking, partial indexes and SQL behaviour must be those of PostgreSQL.

## Running the backend tests

```bash
mvn -B -f backend/pom.xml test
```

## Running the browser tests

The suite drives the real application. It starts a temporary PostgreSQL container, the packaged API and the
built client on free ports, creates the first administrator through the normal bootstrap settings, and stops
everything afterwards. Nothing is mocked and no local database is used.

```bash
mvn -B -f backend/pom.xml package -DskipTests
cd frontend && npm ci && npm run build && cd ..
mvn -B -f e2e/pom.xml test
```

Rebuild the API or the client after changing them: the suite tests what was last built.

- Watch the browser: add `-De2e.headed=true`.
- Run one flow: add `-Dtest=E2E03ReceiptToStockTest`.
- Selenium Manager downloads a matching ChromeDriver on the first run, which needs network access.
- Reports are in `e2e/target/surefire-reports/`. Application logs, and a screenshot and page source of any failed
  test, are in `e2e/target/e2e-artifacts/`.

Every flow creates its own uniquely named data, so the flows do not depend on each other or on run order.

## Common prerequisites

Docker is running, Google Chrome is installed, and the API and client are built as shown above. The bootstrap
administrator is created by the harness.

## E2E-01: Sign in and role-based access

**Test:** `E2E01SignInAndRolesTest` · **Requirements:** FR-01, FR-02, FR-03, NFR-03

**Purpose:** credentials are checked, and each role can do only what it is allowed to, enforced by the server.

| Step | Action | Expected result |
| --- | --- | --- |
| 1 | Sign in as the administrator with a wrong password | "Invalid username or password"; still signed out |
| 2 | Sign in with the correct password | Signed in with role ADMIN |
| 3 | On Users, create a manager, then sign out | The manager appears in the list |
| 4 | Sign in as the manager | Role MANAGER; no Users page |
| 5 | Open Products and Locations | No forms for adding either |
| 6 | From the manager's browser, call the create-user and create-location API with a valid CSRF token | Both return 403 |
| 7 | Sign out, call `/api/v1/auth/me`, reload | 401, and the sign-in form is shown |

## E2E-02: Manage a product and a storage location

**Test:** `E2E02CatalogAndLocationTest` · **Requirements:** FR-04, FR-05, FR-11 (purchase cost)

**Purpose:** an administrator can maintain reference data, and uniqueness rules reach the user.

| Step | Action | Expected result |
| --- | --- | --- |
| 1 | Sign in as the administrator and add a location | Listed as Active |
| 2 | Add a location with the same name | "An active location already uses this name" |
| 3 | Add a METRE product with a 100 m coil package | Listed with "COIL × 100" |
| 4 | Add a product with the same SKU | "SKU is already in use" |
| 5 | Set its cost: 10 CNY at 12, 0.5 kg, cargo 3 USD per kg at 87.5 | Original 120.00, shipping 131.25, total 251.25 KGS |
| 6 | Archive the product, then restore it | Status Archived, then Active |
| 7 | Reload the page and deactivate the location | Location Inactive; product still Active |

## E2E-03: Post a receipt and verify the stock

**Test:** `E2E03ReceiptToStockTest` · **Requirements:** FR-06, FR-10, FR-12

**Purpose:** a receipt changes stock only when posted, with packages converted to the base unit.

| Step | Action | Expected result |
| --- | --- | --- |
| 1 | As administrator, create a manager, a location and a product (minimum 50 m, coil of 100 m); sign out | All are listed |
| 2 | As the manager, save a receipt draft of 2 coils | Status DRAFT; line shows 200 METRE |
| 3 | Open Stock | Total 0, level Low |
| 4 | Post the draft and confirm | Status POSTED |
| 5 | Open Stock and search for the SKU | Total 200, 200 at the location, level OK |

## Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request, with one job for the backend tests and one for the
browser tests. Both fail the workflow when a test fails, and both upload their reports whether or not they pass.

## Not yet covered

- Issues, transfers and stock-count adjustments have no browser flow (issues and transfers are covered by API tests).
- NFR-01 load test, NFR-04 usability timing, the NFR-05 accessibility and 360 px review, and the NFR-06
  backup and restore demonstration.
