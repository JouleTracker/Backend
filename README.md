# JouleTracker Platform — Backend API

[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.1-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Supabase-4169E1?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![OpenAPI](https://img.shields.io/badge/OpenAPI-3.1-85EA2D?logo=swagger&logoColor=black)](https://jouletracker-api-kmok.onrender.com/swagger-ui/index.html)
[![Docker](https://img.shields.io/badge/Docker-Multi--Stage-2496ED?logo=docker&logoColor=white)](./Dockerfile)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

RESTful backend platform for **JouleTracker**, an IoT energy monitoring and optimization system for households and small-to-medium businesses (MYPES). It ingests smart-meter telemetry, analyzes historical consumption, automates threshold-based alerts, manages subscription billing via Stripe, and dispatches transactional emails through Brevo.

- **Live API (Render):** https://jouletracker-api-kmok.onrender.com
- **Swagger UI:** https://jouletracker-api-kmok.onrender.com/swagger-ui/index.html
- **Frontend App:** https://jouletracker-front.onrender.com ([JouleTracker/Frontend](https://github.com/JouleTracker/Frontend))

---

## Table of Contents

- [Architecture & Engineering Highlights](#architecture--engineering-highlights)
- [Bounded Contexts](#bounded-contexts)
- [Tech Stack & Integrations](#tech-stack--integrations)
- [Project Structure](#project-structure)
- [API Overview](#api-overview)
- [Getting Started](#getting-started)
- [Environment Variables](#environment-variables)
- [Running with Docker](#running-with-docker)
- [Testing](#testing)
- [License](#license)

---

## Architecture & Engineering Highlights

The backend is designed as a **Modular Monolith** following **Domain-Driven Design (DDD)**, **lightweight CQRS**, and **event-driven cross-context communication**:

- **Strict Layered Bounded Contexts:** Every module isolates `domain` (aggregates, entities, value objects, commands, queries, events), `application` (command/query services, use cases, event handlers), `infrastructure` (JPA repositories, security, external HTTP clients), and `interfaces` (REST controllers, DTOs, assemblers).
- **Event-Driven Threshold Evaluation:** Ingested telemetry publishes `EnergyMeasurementRegisteredEvent`, decoupling the `energy` context from `alerts` and Brevo critical-alert email notifications.
- **Typed Error Handling (RFC 9457):** Use cases return a sealed `Result<T, ApplicationError>` type mapped via `ResponseEntityAssembler` into standardized `ProblemDetail` HTTP responses.
- **Modern Java 21 Runtime:** Built on **Java 21** with **Virtual Threads** enabled (`spring.threads.virtual.enabled=true`), **JSpecify** (`@NullMarked` / `@Nullable`) null-safety annotations, and `spring.jpa.open-in-view=false` in production.
- **Internationalization (`Accept-Language`):** Localized alert and domain messages supporting `en_US` and `es`.

```mermaid
flowchart LR
    Client["Angular Frontend / API Client"] -->|HTTPS + JWT Bearer| Security["Spring Security + JJWT"]
    Security --> API["REST Controllers (/api/v1/*)"]

    subgraph Monolith["JouleTracker Modular Monolith (Spring Boot 4.1.1 / Java 21)"]
        API --> IAM["IAM & Users"]
        API --> Billing["Billing & Subscriptions"]
        API --> Devices["Devices & IoT Sensors"]
        API --> Energy["Energy & Consumption"]
        API --> Alerts["Alerts & Monthly Goals"]
        API --> Recs["Recommendations"]
        API --> Business["Business Energy (MYPES)"]
        Energy -.->|Domain Events| Alerts
        Business -.->|Domain Events| Alerts
    end

    Monolith -->|Spring Data JPA + HikariCP| DB[("PostgreSQL (Supabase)")]
    Billing -->|Checkout & HMAC Webhooks| Stripe["Stripe API"]
    IAM -->|Verification & Password Reset| Brevo["Brevo Email API"]
    Alerts -->|Critical Overload Emails| Brevo
```

---

## Bounded Contexts

| Context (`com.jouletracker.platform.*`) | Responsibilities |
| :--- | :--- |
| **`iam`** | User registration, JWT authentication (HS256), single-use email verification tokens, password recovery/reset, user profiles, and role-based access (`USER`, `ADMIN`). |
| **`billing`** | Subscription lifecycle (`STARTER`, `PLUS`, `PRO`, `CANCELED`, `NONE`), Stripe Checkout session creation/confirmation, and HMAC-verified Stripe webhooks. |
| **`devices`** | Electrical appliance catalog, IoT smart-meter sensor registration, device-to-sensor linking/unlinking, and safe deletion that preserves telemetry history. |
| **`energy`** | Telemetry ingestion, aggregated consumption analysis, itemized consumption histories, and CSV report exports. |
| **`alerts`** | Event-driven consumption/power threshold evaluation, critical overload alerts, administrative alert broadcasts, monthly kWh goals, and notification preferences. |
| **`recommendations`** | Personalized energy-saving recommendations with estimated kWh and cost savings. |
| **`businessenergy`** | Physical business area management for MYPES, area-level energy dashboards, and shared critical-alert recipient lists. |
| **`shared`** | Shared kernel: `Result<T, ApplicationError>`, RFC 9457 `ProblemDetail` assemblers, OpenAPI 3.1 configuration, JPA auditing, and pluralized `snake_case` naming strategy. |

---

## Tech Stack & Integrations

| Layer | Technology |
| :--- | :--- |
| **Language & Runtime** | Java 21 (Virtual Threads enabled) |
| **Framework** | Spring Boot 4.1.1 (Web, Data JPA, Validation, Security) |
| **Authentication & Security** | Spring Security, JJWT 0.13.0 (HS256 Bearer tokens), BCrypt |
| **Database & Persistence** | PostgreSQL (Supabase Session Pooler + HikariCP), Hibernate JPA, SQL migrations (`database/migrations/`), H2 (test profile) |
| **API Documentation** | Springdoc OpenAPI 3.1.1 (Swagger UI with `bearerAuth`) |
| **Payments** | Stripe Checkout API & Webhook signature verification (`PEN` currency) |
| **Transactional Email** | Brevo REST API v3 (verification, password recovery, critical overload alerts) |
| **Build & Containers** | Maven Wrapper (`mvnw`), Multi-stage Docker (`eclipse-temurin:21-jre`, non-root user) |

---

## Project Structure

```text
Backend/
├── database/
│   └── migrations/            # Idempotent PostgreSQL schema migrations (V001 - V008)
├── src/
│   ├── main/
│   │   ├── java/com/jouletracker/platform/
│   │   │   ├── alerts/        # Alerting, monthly goals, thresholds & notification preferences
│   │   │   ├── billing/       # Stripe Checkout, webhooks & subscription management
│   │   │   ├── businessenergy/# Business areas, area dashboards & shared recipients
│   │   │   ├── devices/       # Appliances & IoT smart-meter sensors
│   │   │   ├── energy/        # Energy measurements, consumption histories & CSV exports
│   │   │   ├── iam/           # Authentication, JWT, tokens, users & roles
│   │   │   ├── recommendations/# Energy-saving recommendations
│   │   │   └── shared/        # Shared kernel, OpenAPI config, ProblemDetail & JPA strategy
│   │   └── resources/
│   │       ├── application.properties
│   │       ├── application-dev.properties
│   │       └── application-prod.properties
│   └── test/
│       ├── java/              # Unit, domain, and controller tests
│       └── resources/
│           └── application-test.properties
├── .env.example               # Environment variable template (auto-imported when .env exists)
├── Dockerfile                 # Multi-stage production container build
└── pom.xml                    # Maven dependencies and compiler configuration
```

Each bounded context follows a consistent internal layout:

```text
<context>/
├── domain/          # Aggregates, entities, value objects, commands, queries, events, repository ports
├── application/     # Command/query services, use cases, domain event handlers
├── infrastructure/  # JPA adapters, security filters, external API gateways (Stripe, Brevo)
└── interfaces/rest/ # Controllers, request/response resources, assemblers
```

---

## API Overview

Full interactive documentation (schemas, status codes, and JWT auth testing) is available at `/swagger-ui/index.html` and `/v3/api-docs`.

| Base Path | Domain | Key Operations |
| :--- | :--- | :--- |
| `/api/v1/authentication` | IAM | `POST /sign-up`, `POST /sign-in`, `GET /verify-email`, `POST /resend-verification`, `POST /forgot-password`, `POST /reset-password` |
| `/api/v1/users` | IAM / Users | Query, update, password change, account deactivation, and admin user moderation |
| `/api/v1/subscriptions` | Billing | `GET /me`, `POST /checkout-session`, `POST /confirm`, `POST /cancel`, `POST /webhook` |
| `/api/v1/devices` | Devices | Full CRUD for monitored appliances with automatic sensor release on deletion |
| `/api/v1/sensors` | Devices / IoT | Register, list, update, link/unlink, and delete smart-meter sensors |
| `/api/v1/consumption-histories` | Energy | Historical consumption queries with date filtering and CSV export |
| `/api/v1/alerts` | Alerts | `GET /`, `GET /critical`, `POST /` (`ADMIN` broadcast), `PATCH /{id}/read` |
| `/api/v1/monthly-goals` | Alerts | CRUD and progress tracking for monthly kWh consumption goals |
| `/api/v1/recommendations` | Recommendations | Retrieve and create energy-saving recommendations |
| `/api/v1/business-areas` | Business Energy | Manage commercial areas, area metrics, and critical-alert recipients |

---

## Getting Started

### Prerequisites

- **JDK 21** (Eclipse Temurin / OpenJDK 21+)
- **PostgreSQL 15+** (local instance or Supabase PostgreSQL)
- **Docker** *(optional, for containerized execution)*

### 1. Clone the repository

```bash
git clone https://github.com/JouleTracker/Backend.git
cd Backend
```

### 2. Configure environment variables

Copy `.env.example` to `.env` and fill in your credentials. Spring Boot automatically imports `.env` when present (`spring.config.import=optional:file:.env[.properties]`).

```bash
cp .env.example .env
```

### 3. Run the application

Using the included Maven Wrapper (defaults to the `dev` profile on port `8080`, or `PORT` from `.env`):

```bash
# Linux / macOS
./mvnw spring-boot:run

# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run
```

Once running, open Swagger UI at:

```text
http://localhost:8080/swagger-ui/index.html
```
*(Adjust the port if `PORT` is overridden in `.env`, e.g. `8081`.)*

---

## Environment Variables

| Variable | Required | Default | Description |
| :--- | :---: | :--- | :--- |
| `PORT` | No | `8080` | HTTP server listening port. |
| `DB_URL` | **Yes** | — | PostgreSQL JDBC URL (e.g., Supabase Session Pooler with `?sslmode=require`). |
| `DB_USERNAME` | **Yes** | — | Database username. |
| `DB_PASSWORD` | **Yes** | — | Database password. |
| `JPA_DDL_AUTO` | No | `update` (`dev`/`prod`) | Hibernate DDL mode (`update`, `validate`). |
| `JWT_SECRET` | **Yes (`prod`)** | Dev fallback | Signing key for HS256 JWTs (minimum 32 characters). |
| `JWT_EXPIRATION_DAYS` | No | `7` | Access token lifetime in days. |
| `FRONTEND_BASE_URL` | No | `https://jouletracker-front.onrender.com` | Frontend origin used for CORS, email links, and Stripe redirects. |
| `BREVO_API_KEY` | Optional | *(blank)* | Brevo API key for transactional emails (registration works without it in local dev). |
| `BREVO_SENDER_EMAIL` | No | `no-reply@jouletracker.com` | Verified sender email in Brevo. |
| `BREVO_SENDER_NAME` | No | `JouleTracker Platform` | Sender display name in Brevo. |
| `CRITICAL_ALERT_EMAIL_ENABLED` | No | `true` | Enables/disables critical alert email delivery. |
| `STRIPE_SECRET_KEY` | Optional | *(blank)* | Stripe secret key (`sk_test_...` / `sk_live_...`) for Checkout sessions. |
| `STRIPE_WEBHOOK_SECRET` | Optional | *(blank)* | Stripe webhook signing secret (`whsec_...`) for HMAC validation. |
| `STRIPE_CURRENCY` | No | `pen` | Default Stripe Checkout currency. |
| `SEED_DEMO_DATA` | No | `true` (`dev`) / `false` (`prod`) | Enables idempotent demo data seeding on startup. |

---

## Running with Docker

The included multi-stage [`Dockerfile`](./Dockerfile) compiles the executable JAR with Maven (`maven:3.9-eclipse-temurin-21`) and packages it into a minimal `eclipse-temurin:21-jre` runtime running as a non-root `spring` user with `SPRING_PROFILES_ACTIVE=prod`.

```bash
# Build image
docker build -t jouletracker-backend .

# Run container with local .env file
docker run --rm -p 8080:8080 --env-file .env jouletracker-backend
```

---

## Testing

The test suite runs against an **in-memory H2 database configured in PostgreSQL compatibility mode** (`src/test/resources/application-test.properties`), requiring no external database, Stripe, or Brevo credentials.

```bash
# Linux / macOS
./mvnw test

# Windows
.\mvnw.cmd test
```

---

## License

This project is developed and maintained by **JouleTracker** and is licensed under the **Apache License 2.0**. See the [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0) for details.
