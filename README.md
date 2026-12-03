# What is Kefir?
Kefir is a simplified banking core system built as a learning project to deepen my understanding of software engineering 
and explore modern technologies. It provides a hands-on environment for experimenting with architecture, security, cloud 
infrastructure, batch processing, and modern development practices.


# Technology Stack
* Java 21
* Kotlin 2.4
* Spring Boot 4.2
* PostgreSQL 
* Gradle 
* Docker


## Live Demo
https://kefir.dedyn.io _(deployed in Google Cloud Platform)_
User: demo / Password: demo


## Main Components
* Hibernate (JPA) for data persistence 
* Liquibase for database schema versioning and migrations 
* Micrometer for application metrics and observability 
* Spring Security for authentication and authorization 
* Spring Batch for batch and bulk processing


## Java & Kotlin
Kefir intentionally uses both Java and Kotlin, with roughly half of the system written in each. The reason is primarily 
learning: I use Kefir to experiment with Kotlin features and apply them to a real-world application, while keeping 
existing Java code rather than rewriting it solely for consistency.
This does increase the cognitive load of the codebase, but it is an intentional trade-off that allows me to learn and 
compare both languages in practice.


## Build Tool
This project uses Gradle for dependency management and build automation.


## Security Scanning
Kefir includes automated security scanning using Trivy in CI/CD, alongside local tooling for Trivy and Snyk.
The scans check for:
* Dependency vulnerabilities 
* Container image vulnerabilities 
* Security misconfigurations 
* Exposed secrets and sensitive data

### CI / CD Security Pipeline
GitHub Actions automatically enforces security gates on pushes and pull requests to `main`, `master`, and `develop`:
* **Trivy Security Scan (`trivy-scan`):** Standardized automated security gate scanning both filesystem dependencies and Docker container images. Fails the build on any `HIGH` or `CRITICAL` findings (`--exit-code 1`). SARIF reports are uploaded directly to the GitHub Security tab.
* **Automated Dependency Updates:** Dependabot (`.github/dependabot.yml`) checks for Gradle dependency and GitHub Actions updates on a weekly cadence.
* **Branch Protection:** Pull requests targeted at `main` require `test` and `trivy-scan` status checks to pass before merging.

#### Quick Security Scan (Local)
Developers can run local scans before pushing:

### Trivy
```bash
./trivy-scan.sh
```

### SNYK
```bash
./snyk-scan.sh
```

## Requirements
* Java 21
* Kotlin 2.4
* PostgreSQL 
* Gradle 
* Docker (optional)


## Environment Variables
Before running the application, configure the following environment variable:

* Generate a secure value for JWT_SECRET env variable:

```bash
export JWT_SECRET=$(openssl rand -base64 32)
```

### Running a local environment with Docker:

1. Copy the example secrets:
```bash
cp devops/docker/dev/secrets/postgres_password.example devops/docker/dev/secrets/postgres_password
cp devops/docker/dev/secrets/spring.datasource.password.example devops/docker/dev/secrets/spring.datasource.password
cp devops/docker/dev/secrets/jwt.secret.example devops/docker/dev/secrets/jwt.secret
```

2. Generate a secure PostgreSQL password:
```bash
openssl rand -base64 32 > devops/docker/dev/secrets/postgres_password
```
3. Copy it so Spring Boot uses the same password:

```bash
cp devops/docker/dev/secrets/postgres_password devops/docker/dev/secrets/spring.datasource.password
```

4. Generate a value for JWT_SECRET:
```bash
openssl rand -base64 32 > devops/docker/dev/secrets/jwt.secret
```

* Start the environment:
```bash
cd devops/docker/dev
docker compose up -d
```


# Features
* Customer management 
* Account management
* Loan creation 
* Loan amortization schedules 
* JWT authentication 
* Batch report generation 
* Metrics and observability


### Running on Kubernetes
For local Kubernetes deployment with Minikube see [devops/k8s/README.md](devops/k8s/README.md).

## Architecture
Kefir follows a layered architecture built with Spring Boot.

```text
Client
  │
  ▼
REST API (Controllers)
  │
  ▼
Business Logic (Services)
  │
  ▼
Persistence Layer (Repositories)
  │
  ▼
PostgreSQL
```


## API Documentation
Kefir provides interactive API documentation through Swagger UI. After starting the application, open:

http://localhost:8080/swagger-ui/index.html (Only available for dev/local deployment)

### Authentication
Most endpoints require JWT authentication.

1. Execute `POST /api/auth/login`
2. Copy the `accessToken` from the response
3. Click the **Authorize** button in Swagger UI
4. Paste the token and confirm
5. Execute any protected endpoint

Swagger will automatically include the following header in all requests:

Authorization: Bearer <your-token>


### OpenAPI Specification
The OpenAPI definition is available at:

http://localhost:8080/v3/api-docs
