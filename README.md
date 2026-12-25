# MoneyGuard

A Telegram-first AI spend tracker. Log an expense by sending a text, a voice note or a receipt photo
to the Telegram bot; AI agents extract, categorize and save it. A web dashboard shows where the money went.

| Part      | Stack |
|-----------|-------|
| Backend   | Java 21, Spring Boot, Spring Web, Spring Data JPA (Hibernate), Spring Security |
| Database  | PostgreSQL |
| Cache     | Redis (from Phase 1) |
| Chat      | Telegram Bot API (the only channel) |
| AI        | Groq (text agents), Gemini (receipt photos), Sarvam (voice notes) |
| Frontend  | React, TypeScript, Vite, Recharts, PWA |
| Hosting   | Render |

The build plan and branch-per-phase workflow are in [docs/PLAN.md](docs/PLAN.md). How to put it online is in [docs/DEPLOY.md](docs/DEPLOY.md).

## Project layout

```
backend/    Spring Boot app (com.moneyguard)
  ai/           LLM and vision interfaces
  speech/       voice notes to text (Sarvam)
  messaging/    chat channel interface (Telegram / console) and inbound messages
  users/        users and hashed Telegram chat links
  transactions/ expenses
  insights/     answers to questions, weekly summary
  budgets/      monthly budgets and warnings
  friends/      friends, shared bills and who owes whom
  categories/   categories, merchant rules, per-user overrides, startup seeder
  audit/        agent decision log
  common/       shared helpers (identifier hashing)
  config/       security, async, app properties
frontend/   React app
docs/       plan and design notes
```

## Local setup (no Docker)

You need **Java 21+**, **Node 24+** and **PostgreSQL** running locally.

### 1. Create the database

```bash
psql -U postgres -c "CREATE USER moneyguard WITH PASSWORD 'choose-a-password';"
psql -U postgres -c "CREATE DATABASE moneyguard OWNER moneyguard;"
```

### 2. Run the backend

```bash
cd backend
cp .env.example .env        # then edit .env: DB password, MONEYGUARD_HASH_SECRET
./mvnw spring-boot:run      # Windows: mvnw.cmd spring-boot:run
```

Hibernate creates the tables from the JPA entities, and `CategorySeeder` loads the starting
categories and merchant rules, on first start. Check http://localhost:8090/actuator/health.

### 3. Run the frontend

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The page shows "Backend is up" when it can reach the API
(Vite proxies `/api` and `/actuator` to port 8090).

## Tests

```bash
cd backend && ./mvnw verify                       # unit + integration tests (embedded PostgreSQL)
cd frontend && npm run lint && npm test && npm run build
```

Backend integration tests start a real PostgreSQL from bundled binaries, so they need neither
Docker nor the local database. They use a fake LLM, so they need no API key.

Tests that call the real services (Groq, Redis) are tagged `live` and run only on request,
with the keys from `backend/.env`:

```bash
cd backend && ./mvnw test -Plive                  # all live tests
cd backend && ./mvnw test -Plive -Dtest=AccuracyLiveTest -Dsurefire.failIfNoSpecifiedTests=false
```

`AccuracyLiveTest` runs the labeled messages through the real agents and writes
`backend/target/accuracy-report.txt`; Phase 1 needs at least 90% fully right.

On Windows, start the frontend tests from a path with a capital drive letter (`cd D:\MONEYGUARD\frontend`).
From `d:\...` Vitest stops with "failed to find the current suite".

## Opening your dashboard

With the bot connected (below) and both servers running, send "login" to the bot and type the
code it returns at http://localhost:5173/login.

## Talking to the bot

Set `MONEYGUARD_MESSAGING_CHANNEL=telegram` and `TELEGRAM_BOT_TOKEN` in `backend/.env`, start the
backend, and message the bot on Telegram. With `MONEYGUARD_TELEGRAM_MODE=polling` (the default) no public
URL is needed. Try "auto 80, tea 20", "kal 250 ka lunch swiggy se upi", "undo", "help".

## Database schema

The JPA entities are the single source of truth for the schema (`ddl-auto: update`). Tables,
foreign keys, `ON DELETE CASCADE` (`@OnDelete`), checks (`@Check`), unique keys, indexes and
defaults (`@ColumnDefault`) are all declared as annotations. `update` only adds tables and
columns: after renaming a field or changing a column type in development, drop and recreate the
local database.

## Configuration

All backend settings come from environment variables or `backend/.env`. See
[backend/.env.example](backend/.env.example). Never commit `.env`.

## Privacy

- Telegram chat ids are stored as an HMAC-SHA256 hash for lookup and an AES-256-GCM encrypted
  copy for replies; message content waiting to be processed is encrypted too.
- Personal details are masked before any text reaches the AI provider.
- "delete my data" removes the user and all of their records (database cascade).
- Voice notes are sent to a speech service (Sarvam) to become text. Personal details spoken in one
  cannot be hidden from that service; they are masked before the text reaches the AI provider.
  MoneyGuard holds the recording in memory only and never stores it.
- Answers to spending questions are computed by the database; the AI only sees the question, never the
  amounts.
- Receipt photos are sent to Google's Gemini as they are, because details inside a picture cannot be
  masked. Cover anything private first. MoneyGuard does not store the photo.
- Insights are informational only, not investment advice.
