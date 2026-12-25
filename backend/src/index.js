export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Methods": "GET,POST,OPTIONS", "Access-Control-Allow-Headers": "Content-Type, X-Admin-Password" };
    if (request.method === "OPTIONS") return new Response(null, { headers: cors });
    const json = (data, status=200) => Response.json(data, { status, headers: cors });

    if (url.pathname === "/" || url.pathname === "/admin") {
      return new Response(ADMIN_HTML, { headers: { "content-type": "text/html; charset=utf-8" } });
    }

    if (url.pathname === "/api/admin/keys" && request.method === "POST") {
      if (!env.ADMIN_PASSWORD || request.headers.get("X-Admin-Password") !== env.ADMIN_PASSWORD) return json({ error: "Unauthorized" }, 401);
      const body = await request.json().catch(() => ({}));
      const count = Math.max(1, Math.min(25, Number(body.count) || 1));
      const keys = [];
      for (let i=0; i<count; i++) {
        const raw = "ONYX-" + randomToken(5) + "-" + randomToken(5) + "-" + randomToken(5);
        await env.KEYS.put(await sha256(raw), JSON.stringify({ createdAt: new Date().toISOString(), active: true }));
        keys.push(raw);
      }
      return json({ keys });
    }

    if (url.pathname === "/api/admin/keys" && request.method === "GET") {
      if (!env.ADMIN_PASSWORD || request.headers.get("X-Admin-Password") !== env.ADMIN_PASSWORD) return json({ error: "Unauthorized" }, 401);
      return json({ note: "Only hashed keys are stored. Issue a new key if a user loses theirs." });
    }

    if (url.pathname === "/api/activate" && request.method === "POST") {
      const { key } = await request.json().catch(() => ({}));
      if (!key) return json({ error: "Enter your ONYX access key." }, 400);
      const record = await env.KEYS.get(await sha256(String(key).trim()));
      if (!record || !JSON.parse(record).active) return json({ error: "Invalid or revoked access key." }, 403);
      return json({ valid: true });
    }

    if (url.pathname === "/api/chat" && request.method === "POST") {
      const key = request.headers.get("X-ONYX-KEY") || "";
      const record = key ? await env.KEYS.get(await sha256(key.trim())) : null;
      if (!record || !JSON.parse(record).active) return json({ error: "Your access key is invalid or revoked. Activate again." }, 403);
      const { messages } = await request.json().catch(() => ({}));
      if (!Array.isArray(messages) || messages.length === 0) return json({ error: "No messages supplied." }, 400);
      if (JSON.stringify(messages).length > 50000) return json({ error: "Conversation is too long." }, 413);
      try {
        const result = await env.AI.run("@cf/meta/llama-3.1-8b-instruct", {
          messages: [{ role: "system", content: "You are ONYX AI, a helpful assistant. Be accurate, clear, and useful. If asked for code, provide complete working examples." }, ...messages.slice(-20)]
        });
        return json({ reply: result.response || "I couldn't generate a response. Please try again." });
      } catch (e) {
        return json({ error: "The free AI service is temporarily unavailable or its daily allowance has been reached. Try again later." }, 503);
      }
    }
    return json({ error: "Not found" }, 404);
  }
};

function randomToken(n) {
  const bytes = crypto.getRandomValues(new Uint8Array(n));
  return Array.from(bytes, b => "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[b % 32]).join("");
}
async function sha256(value) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, "0")).join("");
}

const ADMIN_HTML = `<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>ONYX Key Console</title>
<style>*{box-sizing:border-box}body{margin:0;background:#09070f;color:#f7f3ff;font:15px system-ui;min-height:100vh;display:grid;place-items:center;padding:20px}.card{width:min(100%,480px);background:#15111f;border:1px solid #30253e;border-radius:22px;padding:26px;box-shadow:0 24px 80px #0008}h1{margin:0 0 6px;letter-spacing:3px}p{color:#aaa2b8}label{display:block;margin:18px 0 7px;color:#cfc4df}input,select,button{width:100%;padding:13px;border-radius:12px;border:1px solid #49375f;background:#0d0a14;color:white;font:inherit}button{margin-top:18px;background:linear-gradient(100deg,#9b5cff,#6335b5);border:0;font-weight:700;cursor:pointer}.key{background:#0d0a14;padding:12px;border:1px solid #49375f;border-radius:10px;margin-top:10px;overflow-wrap:anywhere}.muted{font-size:12px;color:#aaa2b8}#status{margin-top:12px;color:#ffb3b3}#results{margin-top:18px}</style></head><body><main class="card"><h1>ONYX</h1><p>Private access-key console · Administrator only</p>
<label for="password">Admin password</label><input id="password" type="password" autocomplete="current-password" placeholder="Your private admin password">
<label for="count">Number of keys</label><select id="count"><option>1</option><option>2</option><option>5</option><option>10</option><option>25</option></select>
<button id="generate">Generate access keys</button><div id="status" role="status"></div><div id="results"></div><p class="muted">Keys are shown once. The server stores only SHA-256 hashes. Keep this admin password private.</p></main>
<script>const $=id=>document.getElementById(id);$("generate").onclick=async()=>{const btn=$("generate");btn.disabled=true;$("status").textContent="Generating…";$("results").innerHTML="";try{const r=await fetch("/api/admin/keys",{method:"POST",headers:{"Content-Type":"application/json","X-Admin-Password":$("password").value},body:JSON.stringify({count:$("count").value})});const d=await r.json();if(!r.ok)throw Error(d.error||"Request failed");d.keys.forEach(k=>{const row=document.createElement("div");row.className="key";const code=document.createElement("code");code.textContent=k;const copy=document.createElement("button");copy.textContent="Copy key";copy.onclick=()=>navigator.clipboard.writeText(k);row.append(code,copy);$("results").append(row)});$("status").textContent="Keys created. Copy them now; they won't be shown again."}catch(e){$("status").textContent=e.message}finally{btn.disabled=false}};</script></body></html>`;
