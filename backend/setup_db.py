"""
One-time script to create the app_users table in your hosted Supabase project.
Run with: python setup_db.py
"""
import os
import requests
from dotenv import load_dotenv

load_dotenv()

SUPABASE_URL = os.getenv("SUPABASE_URL")
SERVICE_ROLE_KEY = os.getenv("SUPABASE_SERVICE_ROLE_KEY")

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

-- Make sure RLS is disabled so the anon key can access the table
ALTER TABLE public.app_users DISABLE ROW LEVEL SECURITY;

-- Notify PostgREST to reload its schema cache
NOTIFY pgrst, 'reload schema';
"""

headers = {
    "apikey": SERVICE_ROLE_KEY,
    "Authorization": f"Bearer {SERVICE_ROLE_KEY}",
    "Content-Type": "application/json",
}

# Use the Supabase REST SQL endpoint
resp = requests.post(
    f"{SUPABASE_URL}/rest/v1/rpc/",
    headers=headers,
    json={"query": sql},
)

# If the rpc endpoint doesn't exist, fall back to the pg-meta SQL endpoint
if resp.status_code != 200:
    # Try the /pg/ SQL query endpoint (available on hosted Supabase)
    resp2 = requests.post(
        f"{SUPABASE_URL}/pg/query",
        headers={
            "apikey": SERVICE_ROLE_KEY,
            "Authorization": f"Bearer {SERVICE_ROLE_KEY}",
            "Content-Type": "application/json",
        },
        json={"query": sql},
    )
    if resp2.status_code in (200, 201):
        print("✅ app_users table created successfully via pg endpoint!")
    else:
        print(f"⚠️  Could not create table automatically (status {resp2.status_code}).")
        print(f"Response: {resp2.text}")
        print("\n👉 Please run the following SQL manually in your Supabase Dashboard SQL Editor:\n")
        print(sql)
else:
    print("✅ app_users table created successfully!")
