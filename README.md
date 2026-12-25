# ONYX AI

ONYX is an Android AI assistant with private access keys and a ChatGPT-inspired interface.

## Free AI backend and private key website

The backend uses Cloudflare Workers AI (Llama 3.1 8B) and KV. It does not require an OpenAI API key. Cloudflare offers a limited free daily AI allowance; requests can pause when that allowance is exhausted. This is not unlimited free compute.

### Deploy the backend

1. Create a Cloudflare account and install Wrangler: `npm install -g wrangler`.
2. From the `backend` directory run `wrangler login`.
3. Create a KV namespace: `wrangler kv namespace create KEYS`.
4. Put the returned namespace ID in `backend/wrangler.toml`.
5. Set your private admin password: `wrangler secret put ADMIN_PASSWORD`. Never put this password in the app or GitHub.
6. Deploy: `wrangler deploy`.
7. Open your Worker URL in a browser. The private admin console is at that URL. Only someone with your admin password can generate keys.

Keys are random, stored as SHA-256 hashes, and displayed only once. The app checks keys against the backend. Never share your admin password.

### Connect the Android app

Set the deployed Worker URL in `app/src/main/java/ai/onyx/mobile/MainActivity.kt` as `BACKEND_URL`, then push to GitHub. The Actions workflow builds the APK.

## Android build

Push to GitHub or run the Build ONYX AI APK workflow manually. Download the `ONYX-AI-build` artifact from Actions.

## Limits and security

- No OpenAI key or paid OpenAI account is needed.
- Free AI usage is subject to Cloudflare's published limits and availability.
- The admin website must be deployed before app activation/chat can work.
- Use HTTPS (the Worker URL provides it). Keep `ADMIN_PASSWORD` private.
- This is a functional starting point, not unlimited free inference.
