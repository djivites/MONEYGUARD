from fastapi import FastAPI, Depends, HTTPException, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
import os
from dotenv import load_dotenv

load_dotenv()

app = FastAPI(title="MONEYGUARD API")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Mock Authentication Dependency
async def get_current_user(token: str = None):
    # In a real app, this would verify the Supabase JWT
    if not token:
        # Mocking auth for Phase 1 skeleton
        pass
    return {"user_id": "mock-user-id"}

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
