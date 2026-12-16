# MoneyGuard build plan

Decisions (2026-12-16): chat channel is **Telegram only** (the PRD's WhatsApp channel is dropped);
AI is **Groq** for text agents and **Gemini** for receipt photos; voice compares Sarvam, Gemini and Groq Whisper.

Nine phases. Each phase is built on its own branch, cut from `main` after the previous phase
has merged. A phase merges to `main` through a pull request only when its exit check passes,
and is tagged (`v0.1`, `v0.2`, ...).

| # | Branch | Scope | PRD items | Exit check |
|---|--------|-------|-----------|------------|
| 0 | `phase-0-foundation` | Project skeleton, schema, module interfaces, tests | — | Tests pass; app runs on local PostgreSQL |
| 1 | `phase-1-core-logging` | Telegram webhook, de-dup, router, text extraction, categorizer, confirm/undo/edit, audit, PII masking | FR-1, 2, 5, 6, 7, 8, 13, 14 (per entry) | 90% text accuracy on labeled set |
| 2 | `phase-2-dashboard-login` | OTP login over chat, JWT, REST API, React dashboard with Recharts | FR-9, 10 | User sees own data end to end |
| 3 | `phase-3-voice-notes` | Speech-to-text (compare Sarvam, Google, Whisper) | FR-4 | Voice amounts confirmed correctly, reply < 20 s |
| 4 | `phase-4-receipt-photos` | Vision extraction for bills and UPI screenshots | FR-3 | 80% of receipts need no edit |
| 5 | `phase-5-chat-insights` | Spending Q&A via safe tools, weekly summary, budgets, "delete my data" | FR-11, 12, 14, 15 | Answers match SQL totals |
| 6 | `phase-6-launch` | Production Telegram bot, deploy to Render, rate limits, privacy page | — | Pilot users logging daily |
| 7 | `phase-7-smart-features` | Subscriptions, unusual spend, CSV/PDF export, reminders | FR-16, 17, 18 | — |
| 8 | `phase-8-auto-capture` | Bank statements, email/Gmail, Account Aggregator, family sharing | FR-19, 20 | No duplicates with chat entries |

## Phase 0 deliverables

- Spring Boot backend in `backend/` with modules `ai`, `messaging`, `users`, `transactions`,
  `categories`, `audit`, `common`, `config`.
- JPA entities that define the whole schema through annotations (Hibernate `ddl-auto: update`):
  `users`, `chat_links`, `messages`, `categories`, `transactions`, `merchant_rules`,
  `user_overrides`, `audit_log`. `CategorySeeder` loads categories and Indian merchant rules.
- Provider interfaces: `MessagingChannel` (with a console implementation for development),
  `LlmProvider`, `SpeechToText`, `VisionReader`.
- `IdentifierHasher` (HMAC-SHA256) for Telegram chat ids.
- Stateless security: health and webhooks public, everything else returns 401 until JWT (Phase 2).
- React + Vite + TypeScript PWA in `frontend/` with a backend health indicator.
- Tests: hasher unit tests; integration tests for seed data, de-duplication, cascade delete,
  validation rules and security, on an embedded PostgreSQL.
- No Docker anywhere in local development or tests.

## Rules that hold in every phase

- The schema lives in the JPA entities; no hand-written DDL or seed SQL.

- The LLM never calculates totals and never writes SQL; totals come from SQL queries.
- PII is masked before any LLM call; every agent decision is written to `audit_log`.
- Low-confidence results are confirmed with the user, never silently saved.
