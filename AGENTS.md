
# Kefir - Agent Instructions

## Project Overview

Kefir is a loan management modular application for learning purposes. Moving closer to a real loan system is a nice approach but not mandatory.

## Technology Stack

- Java 21
- Kotlin
- Spring Boot
- Spring Data JPA / Hibernate
- PostgreSQL
- Liquibase
- Gradle

## Architecture

Before implementing changes:
1. Inspect the existing implementation.
2. Understand module boundaries and dependencies.
3. Follow existing architectural patterns.
4. Avoid unnecessary abstractions and dependencies.

## Backend Conventions

- Follow existing Java and Kotlin conventions.
- Keep business logic in the appropriate service layer.
- Use DTOs for API request and response objects.
- Use BigDecimal for monetary calculations.
- Use transactions appropriately.
- Preserve existing API contracts unless explicitly
  requested otherwise.
- Java is the main language. Any new code suggestion must be in this language unless the context is in Kotlin.

## Accounting Invariants

- Posted journal entries are immutable.
- Every journal entry must balance.
- Total debits must equal total credits.
- Financial reversals must create compensating entries.
- Never use floating-point types for monetary values.
- Preserve accounting history and auditability.

## Database

- All schema changes must use Liquibase.
- Never modify an already-applied migration.
- Create new migrations for schema changes.
- Preserve existing data and backward compatibility.
- Follow existing JPA mapping conventions.

## Testing

- Add tests for new business functionality.
- Test edge cases and failure scenarios.
- Run relevant tests before considering a task complete.
- Never claim tests passed without executing them.

## Development Workflow

- Prefer small, focused changes.
- Do not refactor unrelated functionality.
- Do not silently change business rules.
- Explain significant architectural trade-offs.
- Report changed files and tests executed.

## Documentation

Consult relevant documentation at README.md before
implementing changes involving business rules,
architecture, database schema, or deployment.