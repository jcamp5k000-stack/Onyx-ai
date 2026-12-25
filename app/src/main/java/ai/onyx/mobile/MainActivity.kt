package ai.onyx.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// Set this to the HTTPS URL printed after deploying the Cloudflare Worker.
private const val BACKEND_URL = "https://YOUR-WORKER-NAME.YOUR-SUBDOMAIN.workers.dev"

private val Ink = Color(0xFF09070F)
private val Panel = Color(0xFF15111F)
private val Purple = Color(0xFF9B5CFF)
private val Muted = Color(0xFFAAA2B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("onyx_settings", MODE_PRIVATE)
        // Remove legacy provider credentials from the previous API-key build.
        prefs.edit().remove("api_key").remove("endpoint").remove("model").apply()
        setContent {
            var accessKey by remember { mutableStateOf(prefs.getString("access_key", "") ?: "") }
            var keyInput by remember { mutableStateOf("") }
            var activated by remember { mutableStateOf(accessKey.isNotBlank()) }
            var verifying by remember { mutableStateOf(false) }
            var busy by remember { mutableStateOf(false) }
            var prompt by remember { mutableStateOf("") }
            var notice by remember { mutableStateOf("") }
            val messages = remember { mutableStateListOf<Pair<String, String>>() }
            val scope = rememberCoroutineScope()

            fun saveMessages() {
                val array = JSONArray()
                messages.forEach { (role, text) -> array.put(JSONObject().put("role", role).put("text", text)) }
                prefs.edit().putString("chat_messages", array.toString()).apply()
            }
            LaunchedEffect(Unit) {
                if (accessKey.isNotBlank()) {
                    try {
                        withContext(Dispatchers.IO) {
                            postJson("/api/activate", JSONObject().put("key", accessKey), null)
                        }
                    } catch (e: Exception) {
                        activated = false
                        accessKey = ""
                        prefs.edit().remove("access_key").apply()
                        notice = e.message ?: "Your ONYX access key is no longer valid."
                    }
                }
                val saved = prefs.getString("chat_messages", "[]") ?: "[]"
                try {
                    val array = JSONArray(saved)
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        messages.add(item.getString("role") to item.getString("text"))
                    }
                } catch (_: Exception) { }
            }

            MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Purple, onBackground = Color.White, onSurface = Color.White)) {
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF130D20), Ink)))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(Brush.linearGradient(listOf(Purple, Color(0xFF4D2B86))), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Code, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text("ONYX", fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("AI assistant", color = Muted, fontSize = 11.sp)
                        }
                        if (activated) IconButton(onClick = {
                            messages.clear(); notice = ""; prefs.edit().remove("chat_messages").apply()
                        }) { Icon(Icons.Default.Add, "New chat", tint = Muted) }
                    }
                    HorizontalDivider(color = Color(0xFF30253E))

                    if (!activated) {
                        Column(Modifier.weight(1f).fillMaxWidth().padding(26.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Key, null, tint = Purple, modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(18.dp))
                            Text("Welcome to ONYX", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text("Enter the access key provided by the ONYX administrator.", color = Muted, fontSize = 13.sp)
                            Spacer(Modifier.height(24.dp))
                            OutlinedTextField(value = keyInput, onValueChange = { keyInput = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("ONYX access key") }, placeholder = { Text("ONYX-XXXXX-XXXXX-XXXXX") }, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, focusedLabelColor = Purple))
                            Spacer(Modifier.height(14.dp))
                            Button(enabled = keyInput.isNotBlank() && !verifying, onClick = {
                                verifying = true; notice = ""
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { postJson("/api/activate", JSONObject().put("key", keyInput.trim()), null) }
                                        accessKey = keyInput.trim()
                                        prefs.edit().putString("access_key", accessKey).apply()
                                        activated = true
                                    } catch (e: Exception) { notice = e.message ?: "Could not verify key." }
                                    finally { verifying = false }
                                }
                            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text(if (verifying) "Verifying…" else "Activate ONYX") }
                            if (notice.isNotBlank()) Text(notice, color = Color(0xFFFF8585), modifier = Modifier.padding(top = 12.dp), fontSize = 12.sp)
                        }
                    } else {
                        if (messages.isEmpty()) {
                            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("✦", color = Purple, fontSize = 42.sp)
                                Spacer(Modifier.height(12.dp))
                                Text("What can I help with?", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                Text("Ask anything. Build, learn, write, and explore.", color = Muted, fontSize = 13.sp)
                                Spacer(Modifier.height(24.dp))
                                listOf("Help me build an Android app", "Explain a coding error", "Write a Python script").forEach { suggestion ->
                                    OutlinedButton(onClick = { prompt = suggestion }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text(suggestion) }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(messages) { item ->
                                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (item.first == "user") Alignment.End else Alignment.Start) {
                                        Text(if (item.first == "user") "YOU" else "ONYX", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(5.dp))
                                        Surface(color = if (item.first == "user") Color(0xFF302044) else Panel, shape = RoundedCornerShape(16.dp)) {
                                            Text(item.second, Modifier.padding(14.dp), color = Color.White, fontSize = 14.sp)
                                        }
                                    }
                                }
                                if (busy) item { Text("ONYX is thinking…", color = Muted, modifier = Modifier.padding(8.dp)) }
                                if (notice.isNotBlank()) item { Text(notice, color = Color(0xFFFF8585), fontSize = 12.sp) }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(12.dp).background(Panel, RoundedCornerShape(22.dp)).padding(8.dp), verticalAlignment = Alignment.Bottom) {
                            BasicTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.weight(1f).padding(12.dp), textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp), cursorBrush = Brush.verticalGradient(listOf(Purple, Purple)), decorationBox = { inner ->
                                Box { if (prompt.isEmpty()) Text("Message ONYX…", color = Muted); inner() }
                            })
                            IconButton(enabled = !busy && prompt.isNotBlank(), onClick = {
                                val question = prompt.trim(); prompt = ""; notice = ""
                                messages.add("user" to question); saveMessages(); busy = true
                                scope.launch {
                                    try {
                                        val requestMessages = messages.map { (role, body) -> JSONObject().put("role", role).put("content", body) }
                                        val result = withContext(Dispatchers.IO) { postJson("/api/chat", JSONObject().put("messages", JSONArray(requestMessages)), accessKey) }
                                        messages.add("assistant" to result.getString("reply")); saveMessages()
                                    } catch (e: Exception) { notice = e.message ?: "AI request failed." }
                                    finally { busy = false }
                                }
                            }) {
                                Icon(Icons.Default.ArrowUpward, "Send", tint = Color.White, modifier = Modifier.background(Purple, RoundedCornerShape(14.dp)).padding(10.dp))
                            }
                        }
                        Text("ONYX may make mistakes. Check important information.", color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 7.dp))
                    }
                }
            }
        }
    }
}

private fun postJson(path: String, payload: JSONObject, accessKey: String?): JSONObject {
    require(!BACKEND_URL.contains("YOUR-WORKER-NAME")) { "ONYX backend isn't configured yet. Set BACKEND_URL after deploying the backend." }
    val connection = (URL(BACKEND_URL.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 15000; readTimeout = 90000; doOutput = true
        setRequestProperty("Content-Type", "application/json")
        if (!accessKey.isNullOrBlank()) setRequestProperty("X-ONYX-KEY", accessKey)
    }
    connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val body = stream.bufferedReader().use { it.readText() }
    if (code !in 200..299) {
        val message = try { JSONObject(body).optString("error", "Request failed ($code)") } catch (_: Exception) { "Request failed ($code)" }
        throw IllegalStateException(message)
    }
    return JSONObject(body)
}
