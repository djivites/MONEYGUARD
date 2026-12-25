<div align="center">

<img src="frontend/public/favicon.svg" width="96" height="96" alt="MoneyGuard logo" />

# MoneyGuard

**Track every rupee by just chatting.**
Send a text, a voice note or a photo of a bill to a Telegram bot. AI agents read it, sort it and save it,
and a website shows where your money went, including what friends owe you.

[![CI](https://github.com/djivites/MONEYGUARD/actions/workflows/ci.yml/badge.svg)](https://github.com/djivites/MONEYGUARD/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![Tests](https://img.shields.io/badge/tests-290%2B_backend_%C2%B7_23_website-brightgreen)
![Docker on your PC](https://img.shields.io/badge/Docker_on_your_PC-not_needed-blue)

<a href="https://moneyguard-nu.vercel.app"><img src="https://img.shields.io/badge/🌐_Open_the_website-moneyguard--nu.vercel.app-000000?style=for-the-badge&logo=vercel&logoColor=white" alt="Open the website" /></a>
<a href="https://moneyguard-kqzr.onrender.com/actuator/health"><img src="https://img.shields.io/badge/⚙️_Server-moneyguard--kqzr.onrender.com-46E3B7?style=for-the-badge&logo=render&logoColor=black" alt="Server on Render" /></a>

[What it does](#-what-it-does) ·
[Try these](#-try-these-messages) ·
[How it works](#-how-it-works) ·
[Architecture](#-architecture) ·
[Data model](#-data-model) ·
[Run it](#-run-it-on-your-pc) ·
[Deploy](#-put-it-online) ·
[Privacy](#-privacy)

</div>

---

## 🧰 Built with

Click an icon to open the tool's site.

<p align="center">
  <a href="https://openjdk.org/" title="Java 21: the server"><img src="https://skillicons.dev/icons?i=java" height="48" alt="Java" /></a>
  <a href="https://spring.io/projects/spring-boot" title="Spring Boot 4.2: web, security, JPA, Spring AI"><img src="https://skillicons.dev/icons?i=spring" height="48" alt="Spring Boot" /></a>
  <a href="https://maven.apache.org/" title="Maven: builds the server"><img src="https://skillicons.dev/icons?i=maven" height="48" alt="Maven" /></a>
  <a href="https://www.postgresql.org/" title="PostgreSQL: users, expenses, friends"><img src="https://skillicons.dev/icons?i=postgres" height="48" alt="PostgreSQL" /></a>
  <a href="https://redis.io/" title="Redis: login codes, drafts, limits"><img src="https://skillicons.dev/icons?i=redis" height="48" alt="Redis" /></a>
  <a href="https://react.dev/" title="React 19: the website"><img src="https://skillicons.dev/icons?i=react" height="48" alt="React" /></a>
  <a href="https://www.typescriptlang.org/" title="TypeScript"><img src="https://skillicons.dev/icons?i=ts" height="48" alt="TypeScript" /></a>
  <a href="https://vite.dev/" title="Vite: builds the website"><img src="https://skillicons.dev/icons?i=vite" height="48" alt="Vite" /></a>
  <a href="https://tailwindcss.com/" title="Tailwind CSS 4: styling"><img src="https://skillicons.dev/icons?i=tailwind" height="48" alt="Tailwind CSS" /></a>
  <a href="https://threejs.org/" title="Three.js: the 3D coin on the home page"><img src="https://skillicons.dev/icons?i=threejs" height="48" alt="Three.js" /></a>
  <a href="https://vitest.dev/" title="Vitest: website tests"><img src="https://skillicons.dev/icons?i=vitest" height="48" alt="Vitest" /></a>
  <a href="https://nodejs.org/" title="Node.js: website tooling"><img src="https://skillicons.dev/icons?i=nodejs" height="48" alt="Node.js" /></a>
  <a href="https://www.docker.com/" title="Docker: only Render and CI build the image"><img src="https://skillicons.dev/icons?i=docker" height="48" alt="Docker" /></a>
  <a href="https://github.com/features/actions" title="GitHub Actions: CI on every pull request"><img src="https://skillicons.dev/icons?i=githubactions" height="48" alt="GitHub Actions" /></a>
  <a href="https://vercel.com/" title="Vercel: hosts the website"><img src="https://skillicons.dev/icons?i=vercel" height="48" alt="Vercel" /></a>
</p>

<p align="center">
  <a href="https://core.telegram.org/bots/api"><img src="https://img.shields.io/badge/Telegram-the_chat-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Telegram" /></a>
  <a href="https://groq.com/"><img src="https://img.shields.io/badge/Groq-text_AI-F55036?style=for-the-badge" alt="Groq" /></a>
  <a href="https://ai.google.dev/"><img src="https://img.shields.io/badge/Gemini-receipt_photos-8E75B2?style=for-the-badge&logo=googlegemini&logoColor=white" alt="Google Gemini" /></a>
  <a href="https://www.sarvam.ai/"><img src="https://img.shields.io/badge/Sarvam-voice_notes-111111?style=for-the-badge" alt="Sarvam" /></a>
  <a href="https://render.com/"><img src="https://img.shields.io/badge/Render-server_%26_database-46E3B7?style=for-the-badge&logo=render&logoColor=black" alt="Render" /></a>
  <a href="https://recharts.org/"><img src="https://img.shields.io/badge/Recharts-charts-22B5BF?style=for-the-badge" alt="Recharts" /></a>
</p>

---

## ✨ What it does

| | Feature | Example |
|---|---|---|
| 💬 | **Log by text**, in English or Hinglish | `auto 80, tea 20` · `kal 500 ka petrol upi` |
| 🎙️ | **Log by voice note** | *"spent two hundred on dinner"* |
| 🧾 | **Log by photo** of a bill or UPI screenshot | 📷 → `₹349.50 · Food` |
| 🏷️ | **Sorted for you** into categories, and it learns your fixes | `swiggy` → Food |
| ↩️ | **Fix in one tap** with Undo, Amount and Category buttons | `↩️ Undo` `✏️ Amount` `✏️ Category` |
| 📊 | **Ask about spending** and get answers worked out by the database | `how much on food this month?` |
| 🎯 | **Budgets** with warnings before you go over | `food budget 5000` |
| 🤝 | **Split with friends**: only your share counts as spending | `lunch 1200 split with Rahul and Priya` |
| 📅 | **Weekly summary** every Monday morning | `summary` · `weekly off` |
| 🖥️ | **Website dashboard** with charts, search, edit, budgets, friends and the same chat | log in with a code from the bot |
| 🔒 | **Private by design**: masked before AI, encrypted at rest, one-message delete | `delete my data` |

## 💡 Try these messages

<details open>
<summary><b>Everyday logging</b></summary>

| You send | MoneyGuard replies |
|---|---|
| `spent 250 on lunch` | ✅ Saved ₹250 · Lunch · Food, with `↩️ Undo` `✏️ Category` `✏️ Amount` |
| `auto 80, tea 20` | Two entries, one per line |
| `kal 250 ka lunch swiggy se upi` | ₹250 · Swiggy · yesterday · UPI |
| `dinner around 600?` | A draft with `✅ Save` `✏️ Amount` `❌ Cancel`, because it isn't sure |
| 🎙️ voice note | Quotes what it heard, then saves it |
| 📷 photo of a bill | 🧾 From your photo: ₹… |

</details>

<details>
<summary><b>Questions and budgets</b></summary>

| You send | What happens |
|---|---|
| `how much on food this month?` | The total comes from a SQL query; the AI only picks the filter |
| `biggest expenses last week` | A short list |
| `monthly budget 20000` · `budget` | Sets or shows budgets, with a warning near the limit |
| `summary` | This week's summary now |

</details>

<details>
<summary><b>Friends</b></summary>

| You send | What happens |
|---|---|
| `lunch 1200 split with Rahul, Priya and Sam` | Your ₹300 is saved; each friend owes ₹300 |
| `dinner 900, my part 200, Rahul 400, Priya the rest` | Exact parts, checked to add up |
| `Rahul paid auto 80 for me` | You owe Rahul ₹80, and ₹80 is your spending |
| `coffee with Priya 200` | Asks *How was Priya part of this?* with five buttons |
| `paid Rahul 80` · `who owes me?` | Pays back, or lists every balance |

</details>

---

## 🧠 How it works

### The life of one message

```mermaid
sequenceDiagram
    autonumber
    actor You
    participant TG as Telegram
    participant API as MoneyGuard server
    participant DB as PostgreSQL
    participant AI as AI agents (Groq)

    You->>TG: "auto 80, tea 20"
    TG->>API: webhook (secret header checked)
    API->>DB: store once (duplicates ignored), content encrypted
    API-->>TG: 200 OK right away
    Note over API: handled in the background, retried if it fails
    API->>AI: router: what kind of message?
    AI-->>API: EXPENSE
    API->>AI: extraction (personal details masked)
    AI-->>API: 2 items, confidence 0.95
    API->>DB: save both expenses, drop the message text
    API->>TG: ✅ Saved ₹80 · Auto, ₹20 · Tea [↩️ Undo] [✏️ Category]
    TG->>You: reply with buttons
```

### Which agent handles it

Simple rules catch most messages for free. Only the rest goes to the AI router.

```mermaid
flowchart TD
    M["📩 Message"] --> R{"Rules match?<br/>help · undo · login · split · who owes me"}
    R -- yes --> I["Intent"]
    R -- no --> L["🤖 RouterAgent (LLM)"] --> I
    I -->|EXPENSE| E["ExtractionAgent<br/>amount · item · date · payment"]
    E --> C["CategorizerAgent<br/>your fixes → merchant rules → AI"]
    I -->|QUESTION| Q["QuestionAgent<br/>picks a filter; SQL does the maths"]
    I -->|BUDGET| B["Budgets"]
    I -->|SPLIT| S["SplitAgent<br/>who paid · who shared"]
    I -->|"COMMAND / GREETING"| H["Fixed replies"]
    I -->|"CORRECTION / OTHER"| O["How to fix it / help"]
    C --> SAVE[("💾 Saved")]
    S --> SAVE

    classDef ai fill:#7c3aed,stroke:#4c1d95,color:#fff
    classDef db fill:#0f766e,stroke:#134e4a,color:#fff
    class L,E,C,Q,S ai
    class SAVE db
```

### Sure or not sure

The bot never quietly saves a guess.

```mermaid
flowchart LR
    X["Extraction result"] --> K{"Confidence ≥ 0.8?"}
    K -- yes --> S["✅ Saved<br/>↩️ Undo · ✏️ Category · ✏️ Amount"]
    K -- no --> D["📝 Draft, kept 24 h<br/>✅ Save · ✏️ Amount · ❌ Cancel"]
    D -->|"✅ Save"| S
    D -->|"✏️ Amount → 250"| S
    D -->|"❌ Cancel"| N["Not saved"]
    S -->|"↩️ Undo"| N

    classDef ok fill:#16a34a,stroke:#14532d,color:#fff
    classDef wait fill:#ca8a04,stroke:#713f12,color:#fff
    classDef no fill:#64748b,stroke:#334155,color:#fff
    class S ok
    class D wait
    class N no
```

### Text, voice and photos

```mermaid
flowchart LR
    T["💬 Text"] --> MASK["🔒 Mask phone, card,<br/>account numbers"]
    V["🎙️ Voice note"] --> SV["Sarvam<br/>speech → text"] --> MASK
    P["📷 Photo"] --> GM["Gemini<br/>reads the bill"]
    MASK --> GQ["Groq agents"]
    GQ --> OUT["Expense(s)"]
    GM --> OUT
    OUT --> CHK{"Checks:<br/>amount present? sensible?"}
    CHK -->|pass| SAVE[("Saved")]
    CHK -->|doubt| ASK["Ask with buttons"]
```

### Split with friends

When it's unclear how a friend was involved, the bot asks instead of guessing. The tap decides
who paid and who shared; the AI only reads the amount, the item and the names.

```mermaid
flowchart TD
    A["coffee with Priya 200"] --> Q{"Clear who paid<br/>and who shared?"}
    Q -- yes --> W["Work out shares in paise<br/>(SplitMath)"]
    Q -- no --> ASK["🤔 How was Priya part of this?"]
    ASK --> B1["👤 Just mine"] --> E1["₹200 your spending"]
    ASK --> B2["🤝 I paid, we shared"] --> W
    ASK --> B3["🎁 I paid for Priya"] --> E3["Priya owes ₹200<br/>not your spending"]
    ASK --> B4["🙋 Priya paid for me"] --> E4["You owe Priya ₹200<br/>₹200 your spending"]
    ASK --> B5["💸 I paid Priya back"] --> E5["Settles what you owe"]
    W --> E2["Your ₹100 saved<br/>Priya owes ₹100"]

    classDef q fill:#ca8a04,stroke:#713f12,color:#fff
    class ASK q
```

### Logging in to the website

No passwords. The bot is the login.

```mermaid
sequenceDiagram
    actor You
    participant Bot as Telegram bot
    participant Web as Website
    participant API as Server
    participant R as Redis

    You->>Bot: login
    Bot->>API: make a code
    API->>R: store hash of code (5 min, once only)
    Bot-->>You: K7QM-2XPA + website link
    You->>Web: type the code
    Web->>API: POST /api/auth/login
    API->>R: take the code (limits: 10 tries / 15 min per visitor)
    API-->>Web: HttpOnly, Secure, SameSite=Strict cookie (7 days)
    Web->>API: /api/summary, /api/expenses, /api/friends …
```

### What happens to a message that fails

```mermaid
stateDiagram-v2
    [*] --> RECEIVED: stored once
    RECEIVED --> PROCESSING
    PROCESSING --> PROCESSED: done (text dropped)
    PROCESSING --> FAILED: error
    FAILED --> PROCESSING: retry job (up to 3 tries)
    FAILED --> Abandoned: 3rd failure or daily AI limit
    Abandoned --> [*]: user told, text dropped
    PROCESSED --> [*]
```

### Fair use of the free AI

```mermaid
flowchart LR
    M["Text / voice / photo"] --> P{"Under 25 today<br/>for this person?"}
    P -- no --> N1["🌙 Try again tomorrow<br/>buttons and /undo still work"]
    P -- yes --> AI["Call the AI"]
    AI --> L{"Free daily allowance<br/>used up (429 per day)?"}
    L -- yes --> N2["🌙 Used up for now<br/>answered once, no retries"]
    L -- no --> OK["Normal reply"]
```

---

## 🏗️ Architecture

```mermaid
flowchart LR
    subgraph People["👥 People"]
        U1["📱 Telegram app"]
        U2["🌐 Browser"]
    end

    subgraph Vercel["▲ Vercel"]
        SITE["React website<br/>Vite · Tailwind · Recharts · Three.js"]
    end

    subgraph Render["☁️ Render (free plan)"]
        APP["Spring Boot server<br/>Java 21 · Spring AI · Security"]
        PG[("PostgreSQL")]
        RD[("Key Value / Redis")]
    end

    subgraph AI["🤖 AI services"]
        GROQ["Groq<br/>gpt-oss-120b"]
        GEM["Google Gemini<br/>vision"]
        SAR["Sarvam<br/>speech to text"]
    end

    TGAPI["Telegram Bot API"]

    U1 <--> TGAPI
    TGAPI -- "webhook + secret" --> APP
    APP -- "replies, buttons" --> TGAPI
    U2 --> SITE
    SITE -- "/api/* + proxy secret" --> APP
    APP --> PG
    APP --> RD
    APP --> GROQ
    APP --> GEM
    APP --> SAR
```

<details>
<summary><b>Inside the server (packages)</b></summary>

```mermaid
flowchart TB
    subgraph In["Ways in"]
        TGW["telegram/<br/>webhook · poller · client"]
        WEB["webchat/<br/>website chat"]
        DASH["dashboard/ · friends/ · auth/<br/>REST API"]
    end
    MSG["messaging/<br/>store once · process · retry"]
    CONV["conversation/<br/>talks to the user · buttons · limits"]
    AG["agents/<br/>router · extraction · categorizer<br/>question · receipt · split"]
    AIP["ai/ · speech/<br/>Groq · Gemini · Sarvam · PII masking"]
    DOM["transactions/ · categories/ · budgets/<br/>insights/ · friends/ · users/"]
    AUD["audit/<br/>every AI decision"]

    TGW --> MSG
    WEB --> MSG
    MSG --> CONV
    CONV --> AG
    AG --> AIP
    AG --> AUD
    CONV --> DOM
    DASH --> DOM
```

```
backend/    Spring Boot app (com.moneyguard)
  agents/       router, extraction, categorizer, question, receipt and split agents
  ai/           LLM and vision interfaces, PII masking, daily-limit detection
  speech/       voice notes to text (Sarvam)
  messaging/    chat channel interface, inbound messages, retries
  telegram/     Telegram webhook, long polling (local), API client
  webchat/      the same bot as a chat on the website
  conversation/ replies, buttons, drafts, follow-ups, daily allowance
  users/        users and hashed + encrypted chat links
  transactions/ expenses
  categories/   categories, merchant rules, per-user overrides, startup seeder
  insights/     answers to questions, weekly summary
  budgets/      monthly budgets and warnings
  friends/      friends, shared bills and who owes whom
  dashboard/    REST API for the website
  auth/         login codes, session cookie, rate limits
  audit/        agent decision log
  common/       hashing, encryption, money helpers
  config/       security, async, website routes, proxy address
frontend/   React app (pages, dashboard, chat panel, 3D coin scene)
docs/       PLAN.md (phases) · DEPLOY.md (going online)
```

</details>

### Deployment

```mermaid
flowchart LR
    DEV["💻 Your PC<br/>no Docker"] -- "git push" --> GH["GitHub"]
    GH -- "pull request" --> CI["✅ CI<br/>backend · frontend · image · CodeRabbit"]
    GH -- "merge to main" --> VB["Vercel build<br/>npm run build"]
    GH -- "merge to main" --> RB["Render build<br/>Dockerfile"]
    VB --> VS["moneyguard-nu.vercel.app"]
    RB --> RS["moneyguard-kqzr.onrender.com"]
    VS -- "/api → with X-MoneyGuard-Proxy" --> RS
    RS -- "setWebhook at startup" --> TG["Telegram"]
```

---

## 🗃️ Data model

The JPA entities are the only source of the schema (`ddl-auto: update`): tables, foreign keys,
cascades, checks, unique keys and indexes are all annotations. No hand-written SQL.

```mermaid
erDiagram
    users ||--o{ chat_links : "has"
    users ||--o{ transactions : "spends"
    users ||--o{ budgets : "sets"
    users ||--o{ friends : "knows"
    users ||--o{ friend_entries : "keeps"
    users ||--o{ messages : "sends"
    users ||--o{ web_chat_messages : "chats"
    users ||--o{ insights : "gets"
    users ||--o{ user_overrides : "teaches"
    users ||--o{ audit_log : "about"
    categories ||--o{ categories : "parent of"
    categories ||--o{ transactions : "sorts"
    categories ||--o{ budgets : "limits"
    categories ||--o{ merchant_rules : "matched by"
    categories ||--o{ user_overrides : "chosen in"
    friends ||--o{ friend_entries : "owes / is owed"
    transactions |o--o{ friend_entries : "split into"
    messages |o--o{ transactions : "source of"

    users {
        uuid id PK
        string name
        string timezone
        timestamp consent_at
    }
    chat_links {
        string channel
        string external_id_hash "HMAC-SHA256"
        string external_id "AES-GCM encrypted"
    }
    transactions {
        uuid id PK
        decimal amount
        string merchant
        date date
        string payment_mode
    }
    friends {
        bigint id PK
        string name "encrypted"
    }
    friend_entries {
        string kind "SPLIT or SETTLEMENT"
        decimal amount "+ they owe you"
    }
    messages {
        string status
        int attempts
        string payload "encrypted, dropped when done"
    }
```

---

## 🗺️ Roadmap

```mermaid
flowchart LR
    P0["0 · Foundation"]:::done --> P1["1 · Chat logging"]:::done --> P2["2 · Dashboard & login"]:::done
    P2 --> P3["3 · Voice notes"]:::done --> P4["4 · Receipt photos"]:::done --> P5["5 · Questions & budgets"]:::done
    P5 --> P6["6 · Split with friends"]:::done --> P7["7 · Launch"]:::now
    P7 --> P8["8 · Smart features<br/>subscriptions · export · reminders"]:::next --> P9["9 · Auto-capture<br/>bank statements · email"]:::next

    classDef done fill:#16a34a,stroke:#14532d,color:#fff
    classDef now fill:#2563eb,stroke:#1e3a8a,color:#fff
    classDef next fill:#475569,stroke:#1e293b,color:#fff
```

Each phase is its own branch and pull request. Details are in [docs/PLAN.md](docs/PLAN.md).

---

## 💻 Run it on your PC

You need **Java 21+**, **Node 24+**, **PostgreSQL** and **Redis** (Memurai on Windows). Docker is not needed.

<details open>
<summary><b>1. Database</b></summary>

```bash
psql -U postgres -c "CREATE USER moneyguard WITH PASSWORD 'choose-a-password';"
psql -U postgres -c "CREATE DATABASE moneyguard OWNER moneyguard;"
```

</details>

<details open>
<summary><b>2. Server</b></summary>

```bash
cd backend
cp .env.example .env        # then fill it in: database, secrets, API keys
./mvnw spring-boot:run      # Windows: mvnw.cmd spring-boot:run
```

Hibernate creates the tables and `CategorySeeder` loads the starting categories on first start.
Check http://localhost:8090/actuator/health.

</details>

<details open>
<summary><b>3. Website</b></summary>

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. Vite passes `/api` and `/actuator` on to port 8090.

</details>

<details>
<summary><b>4. Talk to the bot</b></summary>

Set `MONEYGUARD_MESSAGING_CHANNEL=telegram` and `TELEGRAM_BOT_TOKEN` in `backend/.env` and start
the server. Polling mode (the default) needs no public address. Use a **separate test bot** from
@BotFather, so you don't take messages away from the online bot. Send "login" to the bot and type
the code at http://localhost:5173/login to open your dashboard.

</details>

<details>
<summary><b>Tests</b></summary>

```bash
cd backend && ./mvnw verify                        # unit + integration tests (embedded PostgreSQL, fake AI)
cd frontend && npm run lint && npm test && npm run build
cd backend && ./mvnw test -Plive                   # optional: real Groq/Gemini/Sarvam, uses API quota
```

- Integration tests start a real PostgreSQL from bundled binaries, so they need neither Docker nor
  your database, and a fake AI, so they need no key.
- `AccuracyLiveTest` runs labeled messages through the real agents and writes
  `backend/target/accuracy-report.txt`.
- `FriendsTourLiveTest` sends every friends example through the whole bot and prints the replies.
- On Windows, start the website tests from `D:\…` (capital letter); `d:\…` confuses Vitest.

</details>

<details>
<summary><b>Configuration</b></summary>

Every setting comes from environment variables or `backend/.env`; see
[backend/.env.example](backend/.env.example). Never commit `.env`.

| Variable | What it does |
|---|---|
| `GROQ_API_KEY` · `GEMINI_API_KEY` · `SARVAM_API_KEY` | AI for text, photos and voice |
| `TELEGRAM_BOT_TOKEN` · `MONEYGUARD_TELEGRAM_MODE` | The bot; `polling` locally, `webhook` online |
| `MONEYGUARD_HASH_SECRET` · `MONEYGUARD_ENCRYPTION_KEY` | Hashing and encryption; never change once in use |
| `MONEYGUARD_JWT_SECRET` | Signs website logins |
| `MONEYGUARD_MESSAGES_PER_DAY` | AI messages per person per day (default 25, 0 = no limit) |
| `MONEYGUARD_PROXY_SECRET` | Shared with Vercel so forwarded visitor addresses can be trusted |

</details>

## 🚀 Put it online

The website runs on **Vercel** and the server, database and Redis on **Render**, all on free plans.

| | Live address |
|---|---|
| 🌐 Website | https://moneyguard-nu.vercel.app |
| ⚙️ Server (API + Telegram webhook) | https://moneyguard-kqzr.onrender.com · [health](https://moneyguard-kqzr.onrender.com/actuator/health) |

The server sleeps after about 15 quiet minutes on the free plan, so the first request after that
can take up to a minute.

[`render.yaml`](render.yaml) and [`frontend/vercel.json`](frontend/vercel.json) describe them, and
[docs/DEPLOY.md](docs/DEPLOY.md) walks through every click.

---

## 🔒 Privacy

```mermaid
flowchart LR
    MSG["Your message<br/>'paid 500 to 9876543210'"] --> MASK["🔒 Masker"] --> AIX["AI sees<br/>'paid 500 to [phone]'"]
    AIX --> RES["Reading"] --> DB[("Stored: amount, item,<br/>category, date")]
    MSG -. "text dropped once handled" .-> X["🗑️"]
```

- Telegram chat ids are kept as an HMAC-SHA256 hash for lookup and an AES-256-GCM encrypted copy
  for replies. Messages waiting to be handled, website chats and friends' names are encrypted too.
- Phone, card and account numbers are masked before any text reaches the AI.
- Totals are worked out by the database; the AI never does the maths and never writes SQL.
- Voice notes go to Sarvam to become text; the recording is never stored.
- Receipt photos go to Google Gemini as they are, because a picture can't be masked. On Gemini's
  free plan Google may use them to improve its products, so cover anything private. Photos are
  never stored.
- Every AI decision is logged in `audit_log`, so mistakes can be found and fixed.
- `delete my data` erases the user and everything linked to them.
- The full notice is on the website at `/privacy`. Insights are information only, not financial
  advice.
