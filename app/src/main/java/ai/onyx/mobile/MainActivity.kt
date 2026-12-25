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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Ink = Color(0xFF09070F)
private val Panel = Color(0xFF15111F)
private val Purple = Color(0xFF9B5CFF)
private val Muted = Color(0xFFAAA2B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("onyx_settings", MODE_PRIVATE)
        setContent {
            var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
            var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1") ?: "") }
            var model by remember { mutableStateOf(prefs.getString("model", "gpt-4o-mini") ?: "") }
            var showSettings by remember { mutableStateOf(false) }
            var prompt by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf("") }
            val messages = remember { mutableStateListOf<Pair<String, String>>() }
            val scope = rememberCoroutineScope()

            MaterialTheme(colorScheme = darkColorScheme(
                background = Ink, surface = Panel, primary = Purple,
                onBackground = Color.White, onSurface = Color.White
            )) {
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF130D20), Ink)))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(Brush.linearGradient(listOf(Purple, Color(0xFF4D2B86))), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Code, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text("ONYX AI", fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("Your AI coding workspace", color = Muted, fontSize = 11.sp)
                        }
                        IconButton(onClick = { messages.clear(); error = "" }) { Icon(Icons.Default.Add, "New chat", tint = Muted) }
                        IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Settings", tint = Muted) }
                    }
                    HorizontalDivider(color = Color(0xFF30253E))
                    if (messages.isEmpty()) {
                        Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("✦", color = Purple, fontSize = 42.sp)
                            Spacer(Modifier.height(12.dp))
                            Text("What are we building?", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("Ask ONYX to write code, explain errors, or plan your next project.", color = Muted, fontSize = 13.sp)
                            Spacer(Modifier.height(25.dp))
                            listOf("Build me an Android app", "Debug this code", "Explain a programming concept").forEach { suggestion ->
                                OutlinedButton(onClick = { prompt = suggestion }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text(suggestion) }
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(messages) { item ->
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (item.first == "You") Alignment.End else Alignment.Start) {
                                    Text(item.first.uppercase(), color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(5.dp))
                                    Surface(color = if (item.first == "You") Color(0xFF302044) else Panel, shape = RoundedCornerShape(16.dp)) {
                                        Text(item.second, Modifier.padding(14.dp), color = Color.White, fontSize = 14.sp)
                                    }
                                }
                            }
                            if (busy) item { Text("ONYX is thinking…", color = Muted, modifier = Modifier.padding(8.dp)) }
                            if (error.isNotBlank()) item { Text(error, color = Color(0xFFFF8585), fontSize = 12.sp) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(12.dp).background(Panel, RoundedCornerShape(22.dp)).padding(8.dp), verticalAlignment = Alignment.Bottom) {
                        BasicTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.weight(1f).padding(12.dp), textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp), cursorBrush = Brush.verticalGradient(listOf(Purple, Purple)), decorationBox = { inner ->
                            Box { if (prompt.isEmpty()) Text("Message ONYX…", color = Muted); inner() }
                        })
                        IconButton(enabled = !busy && prompt.isNotBlank(), onClick = {
                            val question = prompt.trim()
                            prompt = ""
                            messages.add("You" to question)
                            if (apiKey.isBlank()) { error = "Add your API key in Settings to connect an AI model." }
                            else {
                                busy = true; error = ""
                                scope.launch {
                                    try {
                                        val answer = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { askModel(endpoint, model, apiKey, messages.dropLast(0).map { it.first to it.second }) }
                                        messages.add("ONYX" to answer)
                                    } catch (e: Exception) { error = "Connection failed: ${e.message ?: "check your API settings"}" }
                                    finally { busy = false }
                                }
                            }
                        }) {
                            Icon(Icons.Default.ArrowUpward, "Send", tint = Color.White, modifier = Modifier.background(Purple, RoundedCornerShape(14.dp)).padding(10.dp))
                        }
                    }
                    Text("AI can make mistakes. Review generated code before running it.", color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 7.dp))
                }
                if (showSettings) AlertDialog(
                    onDismissRequest = { showSettings = false },
                    title = { Text("AI connection") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("OpenAI-compatible API", color = Muted, fontSize = 12.sp)
                            OutlinedTextField(endpoint, { endpoint = it }, label = { Text("API base URL") }, singleLine = true)
                            OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true)
                            OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API key") }, singleLine = true)
                            Text("Your key is saved in this app's private preferences. For production, use a trusted backend proxy rather than shipping a shared key.", color = Muted, fontSize = 11.sp)
                        }
                    },
                    confirmButton = { TextButton(onClick = {
                        prefs.edit().putString("api_key", apiKey).putString("endpoint", endpoint.trimEnd('/')).putString("model", model).apply()
                        endpoint = endpoint.trimEnd('/'); showSettings = false
                    }) { Text("Save") } },
                    dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Cancel") } },
                    containerColor = Panel
                )
            }
        }
    }
}

private fun askModel(base: String, model: String, key: String, history: List<Pair<String, String>>): String {
    val url = URL(base.trimEnd('/') + "/chat/completions")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 20000; readTimeout = 60000
        doOutput = true
        setRequestProperty("Authorization", "Bearer $key")
        setRequestProperty("Content-Type", "application/json")
    }
    val msgs = JSONArray()
    msgs.put(JSONObject().put("role", "system").put("content", "You are ONYX AI, a helpful coding assistant. Provide clear explanations and correct code."))
    history.forEach { (who, body) -> msgs.put(JSONObject().put("role", if (who == "You") "user" else "assistant").put("content", body)) }
    val payload = JSONObject().put("model", model).put("messages", msgs).put("temperature", 0.4)
    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
    val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
    val response = stream.bufferedReader().use { it.readText() }
    if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}: ${response.take(300)}")
    return JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
}
