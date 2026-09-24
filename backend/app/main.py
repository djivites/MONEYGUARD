from fastapi import FastAPI, Depends, HTTPException, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
import os
import httpx
from dotenv import load_dotenv
load_dotenv()

import jwt
from fastapi.security import HTTPBearer, HTTPAuthorizationCredentials
from app.auth import router as auth_router

app = FastAPI(title="MONEYGUARD API")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(auth_router)


@app.on_event("startup")
async def ensure_tables_exist():
    """Create the app_users table in Supabase if it doesn't exist."""
    supabase_url = os.getenv("SUPABASE_URL", "")
    service_key = os.getenv("SUPABASE_SERVICE_ROLE_KEY", "")
    if not supabase_url or not service_key:
        print("⚠️  SUPABASE_URL or SUPABASE_SERVICE_ROLE_KEY not set, skipping table creation.")
        return

    sql = """
    CREATE TABLE IF NOT EXISTS public.app_users (
        id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
        email TEXT UNIQUE NOT NULL,
        password_hash TEXT NOT NULL,
        full_name TEXT NOT NULL,
        otp_code TEXT,
        is_verified BOOLEAN DEFAULT FALSE,
        created_at TIMESTAMP WITH TIME ZONE DEFAULT timezone('utc'::text, now()) NOT NULL
    );
    ALTER TABLE public.app_users DISABLE ROW LEVEL SECURITY;
    NOTIFY pgrst, 'reload schema';
    """

    headers = {
        "apikey": service_key,
        "Authorization": f"Bearer {service_key}",
        "Content-Type": "application/json",
    }

    try:
        resp = httpx.post(
            f"{supabase_url}/rest/v1/rpc/exec_sql",
            headers=headers,
            json={"query": sql},
            timeout=10,
        )
        if resp.status_code in (200, 201, 204):
            print("✅ app_users table ensured via rpc/exec_sql.")
            return

        # Fallback: try the pg-meta query endpoint
        resp2 = httpx.post(
            f"{supabase_url}/pg/query",
            headers=headers,
            json={"query": sql},
            timeout=10,
        )
        if resp2.status_code in (200, 201, 204):
            print("✅ app_users table ensured via /pg/query.")
            return

        print(f"⚠️  Auto-table creation failed ({resp.status_code} / {resp2.status_code}).")
        print("   Please create the app_users table manually in the Supabase SQL Editor.")
        print("   SQL:\n" + sql)
    except Exception as e:
        print(f"⚠️  Could not auto-create table: {e}")
        print("   Please create the app_users table manually in the Supabase SQL Editor.")

security = HTTPBearer()

async def get_current_user(credentials: HTTPAuthorizationCredentials = Depends(security)):
    token = credentials.credentials
    try:
        payload = jwt.decode(token, os.getenv("JWT_SECRET", "supersecretkey"), algorithms=["HS256"])
        return {"user_id": payload.get("sub")}
    except jwt.ExpiredSignatureError:
        raise HTTPException(status_code=401, detail="Token has expired")
    except jwt.InvalidTokenError:
        raise HTTPException(status_code=401, detail="Invalid token")

@app.get("/api/health")
async def health_check():
    return {"status": "ok", "message": "MONEYGUARD API is running"}

@app.get("/api/profile")
async def get_profile(user: dict = Depends(get_current_user)):
    return {"status": "success", "data": {"user_id": user["user_id"], "full_name": "User"}}

@app.get("/api/security/settings")
async def get_security_settings(user: dict = Depends(get_current_user)):
    return {"status": "success", "data": {"privacy_mode": False}}

@app.get("/api/consents")
async def get_consents(user: dict = Depends(get_current_user)):
    return {"status": "success", "data": [{"type": "analytics", "granted": True}]}

@app.get("/api/vault")
async def get_vault_items(user: dict = Depends(get_current_user)):
    return {"status": "success", "data": []}
