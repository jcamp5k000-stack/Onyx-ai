# ONYX key website (Vercel + Supabase)

This is a separate ONYX database and owner-only key console. It does not use Cloudflare and must not reuse the Donut project's Supabase credentials.

## 1. Create the database
1. Create a NEW Supabase project for ONYX.
2. Open SQL Editor and run `supabase/schema.sql`.
3. In Project Settings → API, copy the Project URL and the **service_role** key. Keep the service-role key private; never put it in browser code or send it in chat.

## 2. Configure Vercel
Import this GitHub repository into Vercel. Set the project Root Directory to the repository root. Add these Environment Variables for Production (and Preview if needed):
- `SUPABASE_URL` = your new ONYX Supabase project URL
- `SUPABASE_SERVICE_ROLE_KEY` = your new project's service_role secret
- `ONYX_OWNER_PASSWORD` = a long, unique owner password
- `ONYX_SESSION_SECRET` = a random secret at least 32 characters long

Redeploy after adding variables. Open your Vercel domain; the owner login is the home page.

## 3. App integration status
The key website API supports the Android app's existing `POST /api/activate` contract and the `X-ONYX-KEY` header. Set the app's BACKEND_URL to the deployed Vercel domain after deployment. The chat endpoint currently validates the key but returns 503 until an AI provider is configured. Vercel does not include a free AI model automatically. Do not claim chat is live until a provider endpoint and secret are configured and tested.

## Security
Keys are generated server-side; only SHA-256 hashes are stored. Owner routes require a short-lived HMAC-signed session. The Supabase service-role key is used only in server-side Vercel functions. No public table policies are created.
