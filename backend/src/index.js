export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET,POST,DELETE,OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, X-Admin-Password, X-ONYX-KEY"
    };
    if (request.method === "OPTIONS") return new Response(null, { headers: cors });
    const json = (data, status = 200) => Response.json(data, { status, headers: cors });
    const admin = () => Boolean(env.ADMIN_PASSWORD) &&
      request.headers.get("X-Admin-Password") === env.ADMIN_PASSWORD;

    if (url.pathname === "/" || url.pathname === "/admin") {
      return new Response(ADMIN_HTML, { headers: { "content-type": "text/html; charset=utf-8" } });
    }

    if (url.pathname === "/api/admin/keys") {
      if (!admin()) return json({ error: "Unauthorized" }, 401);

      if (request.method === "POST") {
        const body = await request.json().catch(() => ({}));
        const count = Math.max(1, Math.min(25, Number(body.count) || 1));
        const days = Math.max(0, Math.min(3650, Number(body.days) || 0));
        const keys = [];
        for (let i = 0; i < count; i++) {
          const raw = "ONYX-" + randomToken(5) + "-" + randomToken(5) + "-" + randomToken(5);
          const id = await sha256(raw);
          const record = {
            createdAt: new Date().toISOString(),
            expiresAt: days ? new Date(Date.now() + days * 86400000).toISOString() : null,
            active: true
          };
          await env.KEYS.put(id, JSON.stringify(record));
          keys.push({ key: raw, id, expiresAt: record.expiresAt });
        }
        return json({ keys });
      }

      if (request.method === "GET") {
        const listed = await env.KEYS.list();
        const keys = [];
        for (const item of listed.keys) {
          const raw = await env.KEYS.get(item.name);
          if (!raw) continue;
          try {
            const record = JSON.parse(raw);
            keys.push({ id: item.name, ...record });
          } catch (_) {}
        }
        return json({ keys, cursor: listed.cursor || null, list_complete: !listed.list_complete === false });
      }
    }

    if (url.pathname.startsWith("/api/admin/keys/") && request.method === "DELETE") {
      if (!admin()) return json({ error: "Unauthorized" }, 401);
      const id = url.pathname.split("/").pop();
      if (!/^[a-f0-9]{64}$/.test(id)) return json({ error: "Invalid key ID." }, 400);
      const raw = await env.KEYS.get(id);
      if (!raw) return json({ error: "Key not found." }, 404);
      const record = JSON.parse(raw);
      record.active = false;
      record.revokedAt = new Date().toISOString();
      await env.KEYS.put(id, JSON.stringify(record));
      return json({ success: true });
    }

    if (url.pathname === "/api/activate" && request.method === "POST") {
      const { key } = await request.json().catch(() => ({}));
      if (!key) return json({ error: "Enter your ONYX access key." }, 400);
      const raw = await env.KEYS.get(await sha256(String(key).trim()));
      if (!raw) return json({ error: "Invalid or revoked access key." }, 403);
      const record = JSON.parse(raw);
      if (!record.active || (record.expiresAt && Date.now() > Date.parse(record.expiresAt))) {
        return json({ error: "This access key is expired or revoked." }, 403);
      }
      return json({ valid: true });
    }

    if (url.pathname === "/api/chat" && request.method === "POST") {
      const key = request.headers.get("X-ONYX-KEY") || "";
      const raw = key ? await env.KEYS.get(await sha256(key.trim())) : null;
      if (!raw) return json({ error: "Your access key is invalid or revoked. Activate again." }, 403);
      const record = JSON.parse(raw);
      if (!record.active || (record.expiresAt && Date.now() > Date.parse(record.expiresAt))) {
        return json({ error: "Your access key has expired or been revoked." }, 403);
      }
      const { messages } = await request.json().catch(() => ({}));
      if (!Array.isArray(messages) || messages.length === 0) return json({ error: "No messages supplied." }, 400);
      if (JSON.stringify(messages).length > 50000) return json({ error: "Conversation is too long." }, 413);
      try {
        const result = await env.AI.run("@cf/meta/llama-3.1-8b-instruct", {
          messages: [{ role: "system", content: "You are ONYX AI, a helpful assistant. Be accurate, clear, and useful. If asked for code, provide complete working examples." }, ...messages.slice(-20)]
        });
        return json({ reply: result.response || "I couldn't generate a response. Please try again." });
      } catch (_) {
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
<style>*{box-sizing:border-box}body{margin:0;background:#09070f;color:#f7f3ff;font:15px system-ui;min-height:100vh;padding:20px}.wrap{width:min(100%,760px);margin:35px auto}.card{background:#15111f;border:1px solid #30253e;border-radius:20px;padding:22px;margin-bottom:16px}h1{margin:0;letter-spacing:3px}p{color:#aaa2b8}label{display:block;margin:15px 0 7px;color:#cfc4df}input,select,button{padding:12px;border-radius:11px;border:1px solid #49375f;background:#0d0a14;color:white;font:inherit}input,select{width:100%}button{background:linear-gradient(100deg,#9b5cff,#6335b5);border:0;font-weight:700;cursor:pointer}button:disabled{opacity:.5}.primary{width:100%;margin-top:16px}.key{background:#0d0a14;padding:12px;border:1px solid #49375f;border-radius:10px;margin-top:10px;overflow-wrap:anywhere}.keyhead{display:flex;justify-content:space-between;gap:10px;align-items:center}.small{font-size:12px;color:#aaa2b8}.danger{background:#612b42;padding:8px 12px}.keycode{display:block;margin:8px 0;color:#d9c5ff}#status{margin-top:12px;color:#ffb3b3}.grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}@media(max-width:500px){.grid{grid-template-columns:1fr}}</style></head><body><main class="wrap">
<section class="card"><h1>ONYX</h1><p>Private access-key console · Administrator only</p>
<label for="password">Admin password</label><input id="password" type="password" autocomplete="current-password" placeholder="Private admin password">
<div class="grid"><div><label for="count">Number of keys</label><select id="count"><option>1</option><option>2</option><option>5</option><option>10</option><option>25</option></select></div><div><label for="days">Expiration</label><select id="days"><option value="0">Never expires</option><option value="1">1 day</option><option value="7">7 days</option><option value="30">30 days</option><option value="90">90 days</option><option value="365">1 year</option></select></div></div>
<button class="primary" id="generate">Generate access keys</button><div id="status" role="status"></div><div id="newkeys"></div></section>
<section class="card"><div class="keyhead"><div><h2 style="margin:0">Manage keys</h2><p class="small">View status and revoke access keys.</p></div><button id="refresh">Refresh</button></div><div id="keys"></div></section>
<p class="small">Only key hashes are stored. Newly generated keys are shown once; copy them and provide them to users.</p></main>
<script>
const $=id=>document.getElementById(id);
const headers=()=>({"Content-Type":"application/json","X-Admin-Password":$("password").value});
async function api(path,opts={}){const r=await fetch(path,{...opts,headers:{...headers(),...(opts.headers||{})}});const d=await r.json();if(!r.ok)throw Error(d.error||"Request failed");return d}
function date(v){return v?new Date(v).toLocaleString():"Never"}
async function load(){ $("keys").textContent="Loading…";try{const d=await api("/api/admin/keys");$("keys").innerHTML="";if(!d.keys.length){$("keys").textContent="No keys yet.";return}d.keys.sort((a,b)=>b.createdAt.localeCompare(a.createdAt)).forEach(k=>{const el=document.createElement("div");el.className="key";const head=document.createElement("div");head.className="keyhead";const title=document.createElement("strong");const expired=k.expiresAt&&Date.now()>Date.parse(k.expiresAt);title.textContent=k.active&&!expired?"ACTIVE":k.active?"EXPIRED":"REVOKED";const btn=document.createElement("button");btn.className="danger";btn.textContent="Revoke";btn.disabled=!k.active||expired;btn.onclick=async()=>{if(!confirm("Revoke this ONYX key?"))return;try{await api("/api/admin/keys/"+k.id,{method:"DELETE"});await load()}catch(e){$("status").textContent=e.message}};head.append(title,btn);const meta=document.createElement("div");meta.className="small";meta.textContent="Created: "+date(k.createdAt)+" · Expires: "+date(k.expiresAt);el.append(head,meta);$("keys").append(el)})}catch(e){$("keys").textContent=e.message}}
$("generate").onclick=async()=>{const b=$("generate");b.disabled=true;$("status").textContent="Generating…";$("newkeys").innerHTML="";try{const d=await api("/api/admin/keys",{method:"POST",body:JSON.stringify({count:$("count").value,days:$("days").value})});d.keys.forEach(k=>{const el=document.createElement("div");el.className="key";const code=document.createElement("code");code.className="keycode";code.textContent=k.key;const copy=document.createElement("button");copy.textContent="Copy key";copy.onclick=()=>navigator.clipboard.writeText(k.key);el.append(code,copy);$("newkeys").append(el)});$("status").textContent="Created "+d.keys.length+" key(s). Copy them now; they are only displayed once.";await load()}catch(e){$("status").textContent=e.message}finally{b.disabled=false}};
$("refresh").onclick=load;
</script></body></html>`;
