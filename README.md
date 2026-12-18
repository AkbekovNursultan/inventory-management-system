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

The backend is organized into business modules (`identity`, `catalog`, `locations`, `inventory`, `audit`). Within each module, dependencies flow from REST controllers to application use cases and domain logic; database access is isolated in persistence adapters. Posting a stock document will be handled as a single transaction.

## Launch

JDK 21, Maven, and PostgreSQL are required. Configure the connection with the `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` environment variables. Start the API with `mvn -f backend/pom.xml spring-boot:run`. PostgreSQL must have an `inventory` database and a user matching the configured variables.

Open the repository root (the directory containing this `pom.xml`) in IntelliJ IDEA and reload the Maven project. IntelliJ will import the `backend` module and resolve Spring/JPA annotations from its dependencies. Set the Project SDK and Maven runner JDK to Java 21.
