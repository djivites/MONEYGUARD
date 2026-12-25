# Putting MoneyGuard online (Render, free plan)

MoneyGuard runs on Render as three free parts, all described in [`render.yaml`](../render.yaml):

| Part | What it is |
|------|------------|
| `moneyguard` | One web service: the website, the API and the Telegram webhook, built from the [`Dockerfile`](../Dockerfile) |
| `moneyguard-db` | PostgreSQL: users, expenses, friends |
| `moneyguard-redis` | Key Value (Redis): login codes, drafts, rate limits |

You do not need Docker on your PC. Render builds the image itself, and CI builds it on every pull
request so a broken Dockerfile shows up there first.

## What the free plan means

- **The server sleeps** after about 15 minutes with no visitors or messages. The next message
  wakes it, and that first reply can take up to a minute. Telegram keeps the message and delivers it
  once the server is up.
- **Weekly summaries** only go out while the server is awake, so on a quiet Monday they can be late
  or missed.
- **The free database expires after about 30 days**. Render emails before that. To keep the data,
  move it to a paid database before then; otherwise everyone starts again.
- **AI limits**: Groq's free plan allows about 100 AI requests a day for everyone together. Each
  person can send 25 messages a day that the AI reads (`MONEYGUARD_MESSAGES_PER_DAY`). When the
  shared allowance runs out, the bot says so and nothing is saved.
- **Photos** go to Google Gemini's free plan, where Google may use them to improve its products.
  The privacy page and the bot's welcome say this.

Check Render's current free plan terms when you sign up; they can change.

## One-time setup

1. **Make two secrets** on your PC. In PowerShell, run each line and keep the output somewhere
   safe, such as a password manager. Never put these in git.

   ```powershell
   # MONEYGUARD_ENCRYPTION_KEY (32 random bytes, base64)
   $b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
   # TELEGRAM_WEBHOOK_SECRET (letters and digits only)
   $b = New-Object byte[] 24; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); -join ($b | % { $_.ToString('x2') })
   ```

   If the encryption key is ever lost or changed, stored chat ids and chats can no longer be read.

2. **Sign up at render.com** with your GitHub account and allow it to see the MoneyGuard repository.

3. **Create the Blueprint**: Render dashboard → **New** → **Blueprint** → pick the repository, branch
   `main`. Render reads `render.yaml` and asks for the values marked `sync: false`:

   | Name | Where it comes from |
   |------|---------------------|
   | `MONEYGUARD_ENCRYPTION_KEY` | step 1 |
   | `TELEGRAM_WEBHOOK_SECRET` | step 1 |
   | `TELEGRAM_BOT_TOKEN` | @BotFather, the bot people will use |
   | `GROQ_API_KEY` | console.groq.com (the same key as in `backend/.env` is fine) |
   | `GEMINI_API_KEY` | aistudio.google.com |
   | `SARVAM_API_KEY` | dashboard.sarvam.ai |

   Render makes the hashing and login secrets itself. Do not change them later: changing the
   hashing secret makes everyone a new user, and changing the login secret logs everyone out.

4. **Wait for the first build** (about 10 minutes). When the service shows *Live*, open its address
   (like `https://moneyguard-xxxx.onrender.com`):
   - `/actuator/health` should say `"status":"UP"`.
   - The home page and `/privacy` should open.

5. **Try the bot**: send `/start` to it in Telegram. The server tells Telegram its address every
   time it starts, so nothing else is needed. The log line `Telegram will send messages to …`
   confirms it.

6. **Log in to the website**: send `login` to the bot and enter the code on the website.

## After launch

- **Updates**: merging to `main` makes Render build and deploy again. Data stays; the server is
  offline for a minute or two while it restarts.
- **Testing on your PC**: running the bot locally (polling mode) takes the bot's messages away from
  the online server until the server next restarts. Use a **second test bot** from @BotFather for
  local work: put its token in `backend/.env`, and `VITE_TELEGRAM_BOT=<its username>` in
  `frontend/.env.local`. If the real bot ever stops answering, restart the service in Render
  (**Manual Deploy** → **Restart service**).
- **Something wrong?** Render → `moneyguard` → **Logs**. Messages are not logged, only what
  happened to them.
- **Settings you can change** in Render → `moneyguard` → **Environment**:
  `MONEYGUARD_MESSAGES_PER_DAY` (0 means no limit).
