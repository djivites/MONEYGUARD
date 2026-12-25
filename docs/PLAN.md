# MoneyGuard build plan

Decisions (2026-12-16): chat channel is **Telegram only** (the PRD's WhatsApp channel is dropped;
since 2026-12-22 the website has the same bot as a chat for logged-in users);
AI is **Groq** for text agents and **Gemini** for receipt photos; **Sarvam** for voice notes
(chosen in Phase 3 over Gemini and Groq Whisper).

Nine phases. Each phase is built on its own branch, cut from `main` after the previous phase
has merged. A phase merges to `main` through a pull request only when its exit check passes,
and is tagged (`v0.1`, `v0.2`, ...).

| # | Branch | Scope | PRD items | Exit check |
|---|--------|-------|-----------|------------|
| 0 | `phase-0-foundation` | Project skeleton, schema, module interfaces, tests | — | Tests pass; app runs on local PostgreSQL |
| 1 | `phase-1-core-logging` | Telegram webhook/polling, de-dup, router, text extraction, categorizer, confirm/undo/edit, audit, PII masking, "delete my data" | FR-1, 2, 5, 6, 7, 8, 13, 14, 15 | 90% text accuracy on labeled set |
| 2 | `phase-2-dashboard-login` | OTP login over chat, JWT, REST API, React dashboard with Recharts | FR-9, 10 | User sees own data end to end |
| 3 | `phase-3-voice-notes` | Speech-to-text (compare Sarvam, Google, Whisper) | FR-4 | Voice amounts confirmed correctly, reply < 20 s |
| 4 | `phase-4-receipt-photos` | Vision extraction for bills and UPI screenshots | FR-3 | 80% of receipts need no edit |
| 5 | `phase-5-chat-insights` | Spending Q&A via safe tools, weekly summary, budgets | FR-11, 12 | Answers match SQL totals |
| 6 | `phase-6-split-with-friends` | Shared bills and paybacks with friends, in both chats and on the dashboard | — | Only the user's share counts as spending; balances add up |
| 7 | `phase-7-launch` | Production Telegram bot, deploy to Render, rate limits, privacy page | — | Pilot users logging daily |
| 8 | `phase-8-smart-features` | Subscriptions, unusual spend, CSV/PDF export, reminders | FR-16, 17, 18 | — |
| 9 | `phase-9-auto-capture` | Bank statements, email/Gmail, Account Aggregator, family sharing | FR-19, 20 | No duplicates with chat entries |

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

## Phase 1 deliverables

- Telegram Bot API client; updates arrive by long polling (development) or a webhook checked
  with a secret header (production). Only private chats with people are accepted.
- Durable intake: each update is stored once (de-duplicated by update id), its content
  encrypted, then processed on a virtual thread; failures retry up to 3 times, then the user
  is asked to resend. Chat ids are kept as an HMAC hash plus an AES-GCM encrypted copy.
- Agents, each decision written to `audit_log`:
  - Router: rules first (commands, greetings, questions, corrections, any digit means an
    expense), the LLM only when the rules cannot tell.
  - Extraction: Groq (`openai/gpt-oss-120b`) with structured output; amounts must appear in the
    text, dates are resolved in the user's zone, several expenses per message are split.
  - Categorizer: the user's own correction, then merchant rules, then the model's hint, then Other.
- Personal details (phone, email, card, account, UPI ids) are masked before every LLM call.
- Confidence of at least 0.8 is saved at once with Undo / Category buttons; anything less is kept
  as an encrypted draft in Redis (24 h) and confirmed with Save / Cancel / Amount / Category.
- A changed category is learned for that merchant and that user.
- Commands: `help`, `undo`, `delete my data` (with confirmation; cascades to every table). It
  moved here from Phase 5 because the welcome message promises it from the first chat.
- Accuracy check: 101 labeled English and Hinglish messages in
  `backend/src/test/resources/eval/expense-messages.tsv`, scored by `AccuracyLiveTest`.
  Result on 2026-12-18: 100/101 fully right (99.0%), all 88 expense messages with the right
  amounts; the first run scored 88.1%. The prompt and rules were tuned on the misses of this
  same set, so expect a lower score on new messages; add real ones to the set as they come in.

## Phase 2 deliverables

- Login without passwords: "login" in the chat returns a one-time code (8 characters, 5 minutes,
  single use, stored only as a hash in Redis). The website swaps it for a signed token (JWT) in
  an HttpOnly, SameSite=Strict cookie that lasts 7 days. Asking for codes and trying them are
  both rate-limited. "delete my data" ends every session.
- API, always limited to the logged-in user: `/api/summary` (total, categories, six-month trend,
  comparison with the previous month), `/api/expenses` (filter, search, page, edit, delete),
  `/api/categories`, `/api/me`.
- Website: month by month total and trend, spending by category, and the expense list with
  search, filter, edit and delete. Works on phones and in dark mode, and reloads its data when
  the tab is opened again.
- For Phase 7: the website and the API must share one address (a Render rewrite of `/api`), or
  the login cookie will not be sent. Behind Render's proxy, set
  `server.forward-headers-strategy` so login limits count real visitor addresses.

## Phase 3 deliverables

- Voice notes: download from Telegram, turn into text with Sarvam (`saaras:v4`), then the same
  router, extraction and categorizer as typed messages. The recording is kept in memory only;
  the audit log gets its language and length, not the words.
- Every answer quotes what was heard, and a spoken expense is **always** confirmed with
  Save / Cancel: a misheard amount looks just as certain as a right one. To fix only the amount,
  tap Amount and send or say the right one within 10 minutes; the bot then asks again.
- Notes over 30 seconds (Sarvam's limit per request) and notes without words get a friendly
  reply. If Sarvam is down, the normal 3 attempts apply.
- The router understands Hindi script, and merchants are always named in English letters so that
  merchant rules and learned categories keep matching.
- How Sarvam was chosen (2026-12-18): 18 English, Hindi and Hinglish phrases, each clean and with
  background noise. The voices were computer-made, half of them by Sarvam itself, so real
  speech may score lower.

  | Service | Amounts right | Typical time |
  |---------|---------------|--------------|
  | Sarvam `saaras:v4` | 36/36 | 0.4 s |
  | Gemini `gemini-3.5-flash-lite` | 35/36 | 1.3 s |
  | Groq `whisper-large-v3` | 30/36 | 0.4 s |
  | Groq `whisper-large-v3-turbo` | 25/36 | 0.4 s |

- Accuracy check: `VoiceAccuracyLiveTest` sends the 18 noisy recordings in
  `backend/src/test/resources/eval/voice/` to Sarvam and takes six of them all the way to an
  expense. On 2026-12-19 those six took 1.5 to 5.3 seconds, without Telegram's own sending time.

## Phase 4 deliverables

- Receipt photos and payment screenshots, sent as a photo or as an image file. Gemini
  (`gemini-3.5-flash-lite`) reads the shop, final total, date, payment mode and category in one
  request; Groq is not used, so photos do not count towards its daily limit.
- The model copies the total and never calculates. It also returns the total as printed; if the
  two differ, the bot says the photo is hard to read. Every photo is confirmed before saving.
- Money received, failed payments, payment lists and other pictures are explained, not logged.
  A bill whose total cannot be read is never guessed.
- A caption can set the category or the user's own share ("my share 200"). A caption under a
  picture that is no bill ("lunch 250") is treated as a typed message.
- How the model was chosen (2026-12-19): 20 fictional, computer-made photos (printed, handwritten
  and Hindi bills, payment screens), most of them tilted, shaded and blurred. The prompt was
  written for this set, and real photos may score lower.

  | Model | Fully right | Typical time | Free photos |
  |-------|-------------|--------------|-------------|
  | `gemini-3.5-flash-lite` | 20/20 | 1.6 s | 15 a minute (daily limit not reached in our tests) |
  | `gemini-3.1-flash-lite` | 20/20 | 1.5 s | not measured |
  | `gemini-3.5-flash` | 6/6, then out of quota | 19 s | 20 a day |

- Accuracy check: `ReceiptAccuracyLiveTest` with the photos in
  `backend/src/test/resources/eval/receipts/`. On 2026-12-19, 16 of 16 bills needed no edit and
  none of the 4 other photos was taken for an expense.
- For Phase 7: check Google's terms for the free Gemini plan before inviting users. Photos cannot
  be masked, and free-plan content may be used to improve Google's products.

## Website redesign (before Phase 6 split with friends, branch `ui-redesign`)

- One dark look for every page: theme colors and shared styles in `frontend/src/index.css`
  (Tailwind CSS 4), Outfit as the typeface, served from our own site.
- Landing page, `frontend/src/pages/Home.tsx`: one Three.js scene behind the page
  (`frontend/src/scene/coinScene.ts`). Small coins circle a big rupee coin, then build one stack
  per category, a spiral around the chat and the logo's shield as the page scrolls. The category
  nodes are real buttons, so they work with a mouse, touch or keyboard. The login page reuses it.
- The 3D library loads only on the landing and login pages, after the text. Phones get fewer coins
  and no glow, and a slow computer drops the glow and then some sharpness by itself.
- Cards lean towards the mouse, numbers count up and the dashboard's coin flips when the total
  changes (`frontend/src/lib/motion.ts`). Under "reduce motion" everything stands still.
- In the hero, a message is typed, spoken or photographed, the bot answers, and its category
  lights up around the coin. Below it, the dashboard's own components show an example month.
- Dashboard: cards, an icon for each category, the number of expenses, daily average and top
  category, and this month's budgets (`GET /api/budgets`; they are still changed only in chat).

## Website chat (before Phase 6 split with friends, branch `website-chat`)

- The dashboard has the same bot as Telegram: a chat button opens it (also "Log an expense" in the
  header and `/dashboard?chat=1`). Text, voice notes recorded in the browser, photos of bills, and
  the buttons under each answer all work, for the logged-in user only. On phones it fills the screen.
- Messages go through the same `MessageIngestService` as Telegram (stored encrypted, retried, every
  agent decision audited), as channel `WEB`, linked to the user's existing account by
  `UserLinkService.linkWebsite`. No second account is ever made.
- `RoutingMessagingChannel` is the one channel the agents talk to: replies to `web:<user id>` go to
  `WebChat`, everything else to Telegram (or the console). A question asked in one chat and answered
  in the other is never edited across.
- The website's lines are kept encrypted in `web_chat_messages` for 30 days, so the chat window can
  show them; they go with the account on "delete my data". Uploads wait in Redis, encrypted, for at
  most an hour; short notes such as "Saved" for 30 seconds.
- API: `GET /api/chat` (the last 60 lines, whether an answer is on its way, and a note), `POST
  /api/chat/messages`, `/api/chat/photos`, `/api/chat/voice`, `/api/chat/taps`. 20 messages per
  5 minutes per user. Photos are shrunk to 1600 px in the browser; voice notes are WebM (Chrome,
  Firefox) or MP4 (Safari), up to 30 seconds. Sarvam read a WebM recording correctly on 2026-12-22.
- The page asks for news every 0.9 s while an answer is on its way, otherwise every 6 s, and only
  while the chat is open. When an answer arrives, the totals, budgets and list reload.
- "login" in the website chat answers that you are already logged in.

## Phase 5 deliverables

- Questions in the chat, typed or spoken ("how much on food last month?", "biggest expenses last
  week", "did I spend more than last month?"). Groq turns the question into a small search plan
  (what, which dates, which category, shop or payment mode); fixed database queries produce every
  number and the code writes the sentence. The AI never sees the amounts. One Groq request each.
- Every answer names the period it used, so a misunderstood question is easy to spot.
- Follow-ups ("and last month?") work for 30 minutes: the last plan, without amounts, is kept
  encrypted in Redis.
- Budgets per calendar month, for everything or one category ("monthly budget 20000", "food budget
  5000", "budget", "remove food budget"), understood by rules without AI. Saving an expense says so
  once when it takes a budget past 80%, and every time while the budget is exceeded. They are kept in the `budgets` table.
- Weekly summary every Monday from 9 am in the user's time zone, sent once and kept in the
  `insights` table. If the server was off, it goes out until Wednesday evening. "weekly off" stops
  it; "summary" shows the last seven days at any time. It carries a "not financial advice" note.
- Exit check: `SpendingAnswersIntegrationTest` adds up 150 random expenses a second time in plain
  Java and compares them with the answers for every category, period and payment mode.
- Understanding: `QuestionAccuracyLiveTest`, 20 questions and 2 follow-ups in English, Hindi and
  Hinglish. On 2026-12-20, 20 of 22 were understood. One miss is fixed in code (a shop name was
  also limited to a category nobody mentioned) and was not measured again; the other used all time
  instead of this month.

## Phase 6 deliverables (split with friends)

- In either chat: "lunch 1200 split with Rahul, Priya and Sam", "dinner 900, my part 200, Rahul
  400, Priya the rest", "Rahul paid auto 80 for me", "I paid 500 for Sam's ticket", "paid Rahul
  80", "Priya gave me back 200", "who owes me?", "settle with Rahul". Hinglish words such as udhaar,
  hisaab and "mere liye" work too.
- Only the user's own share is saved as an expense, with a note such as "Split ₹1,200 with Rahul,
  Priya and Sam" or "Paid by Rahul". Paying for friends alone, and paying back, is not spending.
- Friends are just names, kept privately for one user (`friends`, encrypted). What each one owes is
  a list of lines (`friend_entries`): positive means the friend owes the user. A line made with an
  expense is removed with it (Undo in chat, or delete on the website).
- Bills are divided equally unless parts are given; `SplitMath` works in paise and gives leftover
  paise one by one, the user first. Parts that do not add up are refused with a plain reason.
- `RouterAgent` sends a message to `SplitAgent` on words such as split, owe, settle, udhaar, a
  friend paying ("Rahul paid …"), or the name of a friend already in the list. If the model says it
  is not about friends after all ("dinner with Rahul 300"), it is logged as an ordinary expense.
  Every reading is checked (amounts must be in the message, names must look like names) and
  doubtful ones are not saved. One Groq request each.
- When it is unclear how someone was part of an expense, the bot asks instead of guessing: "How
  was Kevin part of this?" with five buttons (just mine; I paid, we shared; I paid for Kevin; Kevin
  paid for me; I paid Kevin back). Nothing is saved until the tap, and the tap decides who paid and
  who shared; the model only reads the amount, the item and the names. It asks when the friends
  agent can't tell, when a bill only says who was there ("coffee with Kevin 120"), and when an
  ordinary expense mentions another person or relation ("dinner with Ankit 300", "mom's medicine";
  the expense reader reports this in the same request).
- After an unsure answer the message is kept encrypted in Redis for 10 minutes, so a short reply
  ("I paid", "Rahul paid") is read together with it.
- Checked with the real model: `SplitLiveTest` (the bot's examples and the button answers) and
  `FriendsTourLiveTest`, which sends the examples through the whole bot and prints the replies. On
  2026-12-22 the tour found and fixed four misreadings; it uses 10-25 Groq requests a run.
- Website: a Friends card on the dashboard with each balance in words, the last ten lines, and a
  Settle dialog with the amount filled in (`GET /api/friends`, `POST /api/friends/{id}/payments`).
- Not yet: renaming or merging friends; editing a shared expense's amount on the website does not
  change what friends owe for it.

## Phase 7 deliverables (launch)

Decided 2026-12-25: Vercel for the website and Render's free plan for the rest, the free Groq and Gemini plans, and a pilot with a few
friends. How to deploy is in [DEPLOY.md](DEPLOY.md).

- The website is on Vercel (`frontend/vercel.json`), which passes `/api` calls on to Render, so
  the browser sees one address and the login cookie is sent. Vercel adds a secret header
  (`MONEYGUARD_PROXY_SECRET`); only with it does the server trust the visitor's address Vercel
  forwards, so login limits count each visitor. Forwarded answers are never cached.
- One Render web service holds the API (and a fallback copy of the website). The `Dockerfile` builds the website, puts it inside the Spring Boot jar, and runs
  it within the free plan's 512 MB (about 300 MB used when idle). Only Render and CI build it.
- `render.yaml` (Blueprint) adds a free PostgreSQL and a free Key Value; the database address is
  read from Render's parts (`DB_HOST`, `DB_PORT`, `DB_NAME`). Login limits count the visitor's
  real address behind Render's proxy (`SERVER_FORWARD_HEADERS_STRATEGY=native`).
- Telegram runs in webhook mode; the server gives Telegram its address (`RENDER_EXTERNAL_URL`) at
  every start.
- AI limits: each person may send 25 messages a day that the AI reads
  (`MONEYGUARD_MESSAGES_PER_DAY`); button taps and "/" commands don't count. When Groq's or
  Gemini's free daily allowance is used up, the bot says so once instead of retrying.
- A privacy page (`/privacy`) says what is kept, who reads messages, that Google's free plan may
  use photos, and how to delete everything; the bot's welcome links to it.
- Free plan limits: the server sleeps after about 15 minutes (first reply up to a minute), weekly
  summaries can be late, and the free database expires after about 30 days.

## Rules that hold in every phase

- The schema lives in the JPA entities; no hand-written DDL or seed SQL. One exception:
  `EnumColumnChecks` rebuilds an enum column's list of allowed values from the Java enum, because
  `ddl-auto: update` never widens that list (needed when `WEB` was added to the chat channels).

- The LLM never calculates totals and never writes SQL; totals come from SQL queries.
- PII in text is masked before any LLM call (photos and recordings cannot be); every agent decision is written to `audit_log`.
- Low-confidence results are confirmed with the user, never silently saved.
