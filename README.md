# SpotiPay — Spotify Payment Manager 💶🤖

A Spring Boot-powered Web App (PWA) and optional Telegram bot designed to manage shared recurring expenses—created for tracking Spotify Family plan subscriptions among friends.

## Features

- **Installable Web App (PWA):** Mobile-friendly interface with name + PIN/password login (PBKDF2-HMAC-SHA256 hashing and token-based sessions), member balance & transaction history, quick payment amounts, and a dedicated Admin panel.
- **Admin Dashboard & Preview Mode:** Overview of total debt to recover, active member count, full member management (create, edit, set balance, reset PIN, activate/deactivate, delete), manual payment registration, manual reminders, and a "View as friend" preview mode.
- **Payment Request Workflow (Duplicate-Safe):** Members can submit payment confirmations from the Web App or via Telegram (`/paga`); admins can approve or reject them from either interface. Only one `PENDING` request per user is allowed at a time (enforced with database locking) to prevent duplicate submissions.
- **Automated Monthly Billing & Reminders:** Idempotent monthly fee scheduler (tracks the last billed month per member and can also be triggered manually from the Admin UI) and scheduled escalating debt reminders (including deactivated members with remaining debt).
- **Multi-Channel Notifications:** Sends alerts via **Web Push (VAPID)** for PWA users and **Telegram** for users with a linked Telegram ID.
- **Optional Telegram Bot:** Supports interactive commands (`/start`, `/saldo`, `/paga`, plus admin commands `/versa`, `/aggiungi`, `/set`, `/attiva`, `/disattiva`) and inline approval buttons; can be disabled via configuration.
- **Containerized Deployment & Keep-Alive:** Multi-stage `Dockerfile` ready for cloud platforms like Render, including a lightweight `GET /ping` endpoint (no database hit) for keep-alive monitoring.

---

## Tech Stack

- **Java 25**
- **Spring Boot 4.1 / Spring Data JPA (Hibernate 7)**
- **PostgreSQL** (production, e.g. Neon) & **H2** (in-memory PostgreSQL mode for tests)
- **Web Push (`nl.martijndwars:web-push` + BouncyCastle)**
- **Telegram Bots Spring Boot Starter**
- **Vanilla HTML / CSS / JavaScript PWA** (Service Worker + Web App Manifest)
- **Docker**

---

## Getting Started

### Prerequisites

- Java 25 Development Kit (JDK)
- Maven 3.9+ (or use the included `./mvnw` wrapper)
- PostgreSQL database (local or hosted, e.g. Neon)
- *(Optional)* A Telegram Bot Token obtained via [@BotFather](https://t.me/BotFather)

---

## Configuration

The application reads configuration from `src/main/resources/application.yaml` and optionally imports a local `.env` file. For local development, you can also use Spring profiles (e.g. `application-local.yml`).

### Environment Variables

| Variable | Description | Default |
| :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | JDBC URL for PostgreSQL (or use `PGHOST` / `PGDATABASE`) | `jdbc:postgresql://localhost/neondb?sslmode=require` |
| `SPRING_DATASOURCE_USERNAME` | Database username (fallback: `PGUSER`) | `postgres` |
| `SPRING_DATASOURCE_PASSWORD` | Database password (fallback: `PGPASSWORD`) | `postgres` |
| `APP_ADMIN_NAME` | Default admin login name | `Antonio` |
| `APP_ADMIN_PASSWORD` | Default admin password/PIN (change in production) | `admin123` |
| `APP_MONTHLY_FEE` | Monthly quota charged per active member (€) | `3.50` |
| `APP_CRON_SCHEDULE` | Cron expression for monthly fee billing (`Europe/Rome`) | `0 0 9 6,16,26 * ?` |
| `APP_PAYMENT_INFO` | Payment instructions shown to members | *(configured in `application.yaml`)* |
| `VAPID_PUBLIC_KEY` | VAPID public key for Web Push notifications | *(empty — Push disabled)* |
| `VAPID_PRIVATE_KEY` | VAPID private key for Web Push notifications | *(empty — Push disabled)* |
| `VAPID_SUBJECT` | VAPID contact URI (`mailto:...`) | `mailto:admin@spotipay.local` |
| `TELEGRAM_BOT_ENABLED` | Enable or disable the Telegram bot (`true`/`false`) | `true` |
| `TELEGRAM_BOT_USERNAME` | Telegram bot handle | `YourSpotifyDebtBot` |
| `TELEGRAM_BOT_TOKEN` | Telegram bot token from BotFather | `your_bot_token_here` |
| `TELEGRAM_ADMIN_ID` | Telegram User ID of the administrator | `0` |

> **Tip (Web Push Keys):** You can generate a fresh VAPID key pair once using the included utility:
> ```bash
> ./mvnw test-compile exec:java -Dexec.mainClass=it.antonio.paymentmanager.config.VapidKeyGenerator
> ```

---

## Local Development

1. **Clone the repository:**
   ```bash
   git clone https://github.com/AntonioTauro/SpotifyPaymentManager.git
   cd SpotifyPaymentManager
   ```

2. **Run automated tests (uses in-memory H2):**
   ```bash
   ./mvnw test
   ```

3. **Build the project:**
   ```bash
   ./mvnw clean package -DskipTests
   ```

4. **Run locally:**
   ```bash
   ./mvnw spring-boot:run
   ```
   The Web App will be available at `http://localhost:8080`.

---

## Docker & Cloud Deployment (e.g., Render)

This repository includes a multi-stage `Dockerfile` (Maven + Java 25 JRE) exposing port `8080`.

### Building and Running via Docker

```bash
# Build the Docker image
docker build -t spotify-payment-manager .

# Run the container
docker run -d -p 8080:8080 \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://your-host/your-db?sslmode=require" \
  -e SPRING_DATASOURCE_USERNAME="your_user" \
  -e SPRING_DATASOURCE_PASSWORD="your_password" \
  -e APP_ADMIN_PASSWORD="your_secure_password" \
  -e TELEGRAM_BOT_USERNAME="YourBotUsername" \
  -e TELEGRAM_BOT_TOKEN="YourBotToken" \
  -e TELEGRAM_ADMIN_ID="YourTelegramID" \
  --name spotify-payment-manager \
  spotify-payment-manager
```

### Deploying to Render

1. Create a new **Web Service** on [Render](https://render.com/).
2. Connect your GitHub repository and select **Docker** as the runtime.
3. Configure the environment variables listed above (PostgreSQL credentials, `APP_ADMIN_PASSWORD`, and optionally VAPID / Telegram variables).
4. Click **Deploy**.
5. *(Optional for free tiers)* Point an external uptime monitor to `GET /ping` so the instance stays awake for scheduled billing, reminders, and Telegram polling without querying the database.

---

## 📌 Scope & Design Note

> **Note:** This project is intentionally designed as a **lightweight, single-instance personal automation tool** rather than a multi-tenant, scalable cloud service. It is specifically tailored to manage recurring expense tracking for a single private group. UI copy and notification messages are currently in **Italian**.
