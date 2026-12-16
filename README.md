# MoneyGuard

A Telegram-first AI spend tracker. Log an expense by sending a text, a voice note or a receipt photo
to the Telegram bot; AI agents extract, categorize and save it. A web dashboard shows where the money went.

| Part      | Stack |
|-----------|-------|
| Backend   | Java 21, Spring Boot, Spring Web, Spring Data JPA (Hibernate), Spring Security |
| Database  | PostgreSQL |
| Cache     | Redis (from Phase 1) |
| Chat      | Telegram Bot API (the only channel) |
| AI        | Groq (text agents), Gemini (receipt photos), Sarvam / Gemini / Groq Whisper (voice) |
| Frontend  | React, TypeScript, Vite, Recharts, PWA |
| Hosting   | Render |

The build plan and branch-per-phase workflow are in [docs/PLAN.md](docs/PLAN.md).

## Project layout

```
backend/    Spring Boot app (com.moneyguard)
  ai/           LLM, speech-to-text and vision interfaces
  messaging/    chat channel interface (Telegram / console) and inbound messages
  users/        users and hashed Telegram chat links
  transactions/ expenses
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
Docker nor the local database.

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

- Telegram chat ids are stored only as HMAC-SHA256 hashes.
- Deleting a user removes all of their records (database cascade).
- Voice notes and photos are processed in memory and never stored.
- Insights are informational only, not investment advice.
