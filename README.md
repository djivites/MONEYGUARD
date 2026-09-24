# MONEYGUARD - Phase 1

MONEYGUARD is a premium AI-powered personal finance web application. Phase 1 establishes a secure, polished foundation focused on User Authentication and Security, paving the way for future finance, AI-agent, and analytics modules.

## Features (Phase 1)
- **Premium UI:** Dark-first, responsive interface built with Tailwind CSS.
- **Authentication:** Secure login and registration powered by Supabase Auth.
- **Security Dashboard:** Manage data permissions and account security.
- **Web Session Lock:** Application-level inactivity timeout to protect sensitive data.
- **Privacy Mode:** Global toggle to hide sensitive financial figures (e.g., balances).
- **Secure Vault Foundation:** Placeholder for future encrypted document storage.

## Tech Stack
- **Frontend:** React, TypeScript, Vite, Tailwind CSS, React Router, Lucide React
- **Backend:** FastAPI, Python, Pydantic
- **Database & Auth:** Supabase PostgreSQL & Auth

---

## Getting Started

### 1. Supabase Setup
1. Create a project at [Supabase](https://supabase.com).
2. Run the SQL script found in `supabase/migrations/00001_init.sql` in your Supabase SQL Editor to set up tables and Row Level Security (RLS).
3. Grab your `Project URL` and `anon public key` from Project Settings -> API.

### 2. Frontend Setup
```bash
cd frontend
cp .env.example .env
# Edit .env and add your Supabase URL and Anon Key

npm install
npm run dev
```
The frontend will be available at `http://localhost:5173`.

### 3. Backend Setup
```bash
cd backend
python -m venv venv

# Activate virtual environment
# Windows:
venv\Scripts\activate
# Mac/Linux:
source venv/bin/activate

pip install -r requirements.txt
cp .env.example .env
# Edit .env with your Supabase credentials

uvicorn app.main:app --reload
```
The FastAPI backend will be available at `http://localhost:8000`. API documentation can be found at `http://localhost:8000/docs`.
