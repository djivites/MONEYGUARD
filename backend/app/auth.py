from fastapi import APIRouter, HTTPException, Depends
from pydantic import BaseModel, EmailStr
import bcrypt
import random
import jwt
from datetime import datetime, timedelta
import os
from dotenv import load_dotenv
import smtplib
from email.mime.text import MIMEText
from email.mime.multipart import MIMEMultipart

load_dotenv()

# Note: Need to import supabase client. In a real app, it should be passed from main or a dependencies file.
from supabase import create_client, Client

supabase_url = os.getenv("SUPABASE_URL", "")
supabase_key = os.getenv("SUPABASE_SERVICE_ROLE_KEY", "")
supabase: Client = create_client(supabase_url, supabase_key)

router = APIRouter(prefix="/api/auth", tags=["auth"])


def hash_password(password: str) -> str:
    return bcrypt.hashpw(password.encode("utf-8"), bcrypt.gensalt()).decode("utf-8")


def verify_password(password: str, hashed: str) -> bool:
    return bcrypt.checkpw(password.encode("utf-8"), hashed.encode("utf-8"))
JWT_SECRET = os.getenv("JWT_SECRET", "supersecretkey")

class RegisterSchema(BaseModel):
    email: EmailStr
    password: str
    full_name: str

class VerifySchema(BaseModel):
    email: EmailStr
    otp: str

class LoginSchema(BaseModel):
    email: EmailStr
    password: str

def send_otp_email(email: str, otp: str):
    smtp_host = os.getenv("EMAIL_HOST", "smtp.gmail.com")
    smtp_port = int(os.getenv("EMAIL_PORT", 587))
    smtp_user = os.getenv("EMAIL_USER")
    smtp_pass = os.getenv("EMAIL_PASS")

    if not smtp_user or not smtp_pass:
        print(f"MOCK EMAIL SENT TO: {email} (OTP: {otp}) - SMTP NOT CONFIGURED")
        return

    msg = MIMEMultipart()
    msg['From'] = smtp_user
    msg['To'] = email
    msg['Subject'] = "Your MONEYGUARD Verification Code"
    
    body = f"Welcome to MONEYGUARD!\n\nYour verification code is: {otp}\n\nPlease enter this code to complete your registration."
    msg.attach(MIMEText(body, 'plain'))
    
    try:
        server = smtplib.SMTP(smtp_host, smtp_port)
        server.starttls()
        server.login(smtp_user, smtp_pass)
        text = msg.as_string()
        server.sendmail(smtp_user, email, text)
        server.quit()
        print(f"Real email sent to {email}")
    except Exception as e:
        print(f"Failed to send email: {e}")

@router.post("/register")
async def register(data: RegisterSchema):
    import traceback
    try:
        # Check if user already exists
        existing = supabase.table("app_users").select("*").eq("email", data.email).execute()
        if existing.data:
            raise HTTPException(status_code=400, detail="Email already registered")

        hashed = hash_password(data.password)
        otp = str(random.randint(100000, 999999))
        
        try:
            supabase.table("app_users").insert({
                "email": data.email, 
                "password_hash": hashed, 
                "full_name": data.full_name, 
                "otp_code": otp,
                "is_verified": False
            }).execute()
        except Exception as e:
            print(f"DB INSERT ERROR: {e}")
            traceback.print_exc()
            raise HTTPException(status_code=500, detail="Database error")
        
        send_otp_email(data.email, otp)
        return {"message": "OTP sent"}
    except HTTPException:
        raise
    except Exception as e:
        print(f"REGISTER ERROR: {e}")
        traceback.print_exc()
        raise HTTPException(status_code=500, detail=str(e))

@router.post("/verify-otp")
async def verify_otp(data: VerifySchema):
    user_res = supabase.table("app_users").select("*").eq("email", data.email).execute()
    if not user_res.data:
        raise HTTPException(status_code=404, detail="User not found")
    
    user = user_res.data[0]
    if user["otp_code"] != data.otp:
        raise HTTPException(status_code=400, detail="Invalid OTP code")
    
    supabase.table("app_users").update({"is_verified": True, "otp_code": None}).eq("id", user["id"]).execute()
    
    token = jwt.encode({"sub": user["id"], "exp": datetime.utcnow() + timedelta(days=7)}, JWT_SECRET, algorithm="HS256")
    return {"message": "Account verified successfully", "token": token}

@router.post("/login")
async def login(data: LoginSchema):
    user_res = supabase.table("app_users").select("*").eq("email", data.email).execute()
    if not user_res.data:
        raise HTTPException(status_code=400, detail="Invalid credentials")
    
    user = user_res.data[0]
    if not verify_password(data.password, user["password_hash"]):
        raise HTTPException(status_code=400, detail="Invalid credentials")
        
    if not user["is_verified"]:
        raise HTTPException(status_code=400, detail="Please verify your email first")
    
    token = jwt.encode({"sub": user["id"], "exp": datetime.utcnow() + timedelta(days=7)}, JWT_SECRET, algorithm="HS256")
    return {"token": token, "user": {"id": user["id"], "email": user["email"], "full_name": user["full_name"]}}
