package ai.onyx.mobile

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.History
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
import java.util.UUID
import java.util.zip.ZipInputStream
import android.util.Base64

private val Ink = Color(0xFF09070F)
private val Panel = Color(0xFF15111F)
private val Purple = Color(0xFF9B5CFF)
private val Muted = Color(0xFFAAA2B8)

private data class Attachment(val name: String, val mime: String, val text: String = "", val imageData: String = "")
private data class ChatMessage(val role: String, val text: String, val files: List<Attachment> = emptyList())
private data class ChatSession(val id: String, val title: String, val messages: List<ChatMessage>)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appResolver = contentResolver
        val prefs = getSharedPreferences("onyx_settings", MODE_PRIVATE)
        setContent {
            var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
            var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1") ?: "") }
            var model by remember { mutableStateOf(prefs.getString("model", "gpt-4o-mini") ?: "") }
            var systemPrompt by remember { mutableStateOf(prefs.getString("system_prompt", "You are ONYX AI, a helpful and capable assistant. Be accurate, useful, and clear.") ?: "") }
            var temperature by remember { mutableFloatStateOf(prefs.getFloat("temperature", 0.4f)) }
            var darkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", true)) }
            var saveHistory by remember { mutableStateOf(prefs.getBoolean("save_history", true)) }
            var showModelDetails by remember { mutableStateOf(prefs.getBoolean("show_model", true)) }
            var activeTab by remember { mutableStateOf("Chat") }
            var prompt by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf("") }
            var pendingFiles by remember { mutableStateOf(listOf<Attachment>()) }
            var sessions by remember { mutableStateOf(loadSessions(prefs.getString("chats", "[]") ?: "[]")) }
            var currentId by remember { mutableStateOf(sessions.firstOrNull()?.id ?: UUID.randomUUID().toString()) }
            val scope = rememberCoroutineScope()
            val current = sessions.firstOrNull { it.id == currentId }
            val messages = current?.messages ?: emptyList()

            fun persist() {
                if (saveHistory) prefs.edit().putString("chats", sessionsToJson(sessions)).apply()
            }
            fun updateMessages(newMessages: List<ChatMessage>) {
                val old = sessions.firstOrNull { it.id == currentId }
                val title = old?.title ?: newMessages.firstOrNull()?.text?.take(36)?.ifBlank { "New chat" } ?: "New chat"
                val session = ChatSession(currentId, title, newMessages)
                sessions = listOf(session) + sessions.filterNot { it.id == currentId }
                persist()
            }
            fun newChat() {
                currentId = UUID.randomUUID().toString()
                sessions = listOf(ChatSession(currentId, "New chat", emptyList())) + sessions
                activeTab = "Chat"
                error = ""
                pendingFiles = emptyList()
                persist()
            }

            val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                scope.launch {
                    val loaded = withContext(Dispatchers.IO) { uris.mapNotNull { readAttachment(it) } }
                    pendingFiles = pendingFiles + loaded
                    if (loaded.isEmpty() && uris.isNotEmpty()) error = "Couldn't read those files. Try a smaller file."
                }
            }

            MaterialTheme(colorScheme = if (darkMode) darkColorScheme(background = Ink, surface = Panel, primary = Purple) else lightColorScheme(primary = Purple)) {
                val bg = if (darkMode) Ink else Color(0xFFF5F2FA)
                val fg = if (darkMode) Color.White else Color(0xFF17121F)
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(if (darkMode) listOf(Color(0xFF130D20), Ink) else listOf(Color.White, bg)))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(Brush.linearGradient(listOf(Purple, Color(0xFF4D2B86))), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Code, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("ONYX AI", color = fg, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text(if (apiKey.isBlank()) "Add an API key to start" else if (showModelDetails) "AI workspace • $model" else "AI workspace", color = Muted, fontSize = 11.sp)
                        }
                        IconButton(onClick = { newChat() }) { Icon(Icons.Default.Add, "New chat", tint = Muted) }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Chat", "History", "Settings").forEach { tab ->
                            val icon = when (tab) { "Chat" -> Icons.Default.Chat; "History" -> Icons.Default.History; else -> Icons.Default.Settings }
                            FilterChip(selected = activeTab == tab, onClick = { activeTab = tab }, label = { Text(tab) }, leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) })
                        }
                    }
                    HorizontalDivider(color = Color(0xFF30253E), modifier = Modifier.padding(top = 8.dp))

                    when (activeTab) {
                        "Settings" -> {
                            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                item { Text("Settings", color = fg, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
                                item { Text("AI MODEL", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                item { OutlinedTextField(endpoint, { endpoint = it }, modifier = Modifier.fillMaxWidth(), label = { Text("API base URL") }, singleLine = true) }
                                item { OutlinedTextField(model, { model = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Model name") }, singleLine = true) }
                                item { OutlinedTextField(apiKey, { apiKey = it }, modifier = Modifier.fillMaxWidth(), label = { Text("API key") }, singleLine = true) }
                                item { OutlinedTextField(systemPrompt, { systemPrompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Custom instructions") }, minLines = 3) }
                                item { Text("Temperature: ${"%.1f".format(temperature)}", color = fg) }
                                item { Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..1.5f) }
                                item { HorizontalDivider(color = Color(0xFF30253E)) }
                                item { Text("APP PREFERENCES", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                item { SettingSwitch("Dark appearance", darkMode) { darkMode = it } }
                                item { SettingSwitch("Save chat history", saveHistory) { saveHistory = it; if (it) persist() } }
                                item { SettingSwitch("Show model in header", showModelDetails) { showModelDetails = it } }
                                item {
                                    Button(onClick = {
                                        endpoint = endpoint.trim().trimEnd('/')
                                        prefs.edit().putString("api_key", apiKey).putString("endpoint", endpoint)
                                            .putString("model", model.trim()).putString("system_prompt", systemPrompt)
                                            .putFloat("temperature", temperature).putBoolean("dark_mode", darkMode)
                                            .putBoolean("save_history", saveHistory).putBoolean("show_model", showModelDetails).apply()
                                        error = "Settings saved on this device."
                                    }, modifier = Modifier.fillMaxWidth()) { Text("Save settings") }
                                }
                                item { Text("API keys are stored in app-private preferences on this device. For a public release, use a secure backend proxy instead of embedding a shared key.", color = Muted, fontSize = 11.sp) }
                                item { OutlinedButton(onClick = { sessions = emptyList(); currentId = UUID.randomUUID().toString(); persist() }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Delete, null); Spacer(Modifier.width(8.dp)); Text("Clear all saved chats") } }
                            }
                        }
                        "History" -> {
                            Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
                                Text("Chat history", color = fg, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                Text("Your conversations stay on this device.", color = Muted, fontSize = 12.sp)
                                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
                                    items(sessions, key = { it.id }) { chat ->
                                        Row(Modifier.fillMaxWidth().clickable { currentId = chat.id; activeTab = "Chat" }.padding(vertical = 6.dp).background(if (chat.id == currentId) Color(0xFF302044) else Panel, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(chat.title, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                Text("${chat.messages.size} messages", color = Muted, fontSize = 11.sp)
                                            }
                                            IconButton(onClick = { sessions = sessions.filterNot { it.id == chat.id }; if (currentId == chat.id) currentId = sessions.firstOrNull()?.id ?: UUID.randomUUID().toString(); persist() }) { Icon(Icons.Default.Delete, "Delete chat", tint = Muted) }
                                        }
                                    }
                                }
                                Button(onClick = { newChat() }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Text(" New chat") }
                            }
                        }
                        else -> {
                            if (messages.isEmpty()) {
                                Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("✦", color = Purple, fontSize = 42.sp)
                                    Spacer(Modifier.height(12.dp))
                                    Text("What are we building?", color = fg, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                    Text("Ask questions, write code, or attach images and project files.", color = Muted, fontSize = 13.sp)
                                    Spacer(Modifier.height(22.dp))
                                    listOf("Build me an Android app", "Debug this code", "Explain a programming concept").forEach { suggestion ->
                                        OutlinedButton(onClick = { prompt = suggestion }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(14.dp)) { Text(suggestion) }
                                    }
                                }
                            } else {
                                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(messages) { item ->
                                        Column(Modifier.fillMaxWidth(), horizontalAlignment = if (item.role == "user") Alignment.End else Alignment.Start) {
                                            Text(if (item.role == "user") "YOU" else "ONYX", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Surface(color = if (item.role == "user") Color(0xFF302044) else Panel, shape = RoundedCornerShape(16.dp)) {
                                                Column(Modifier.padding(14.dp)) {
                                                    Text(item.text, color = fg, fontSize = 14.sp)
                                                    item.files.forEach { Text("📎 ${it.name}", color = Muted, fontSize = 11.sp) }
                                                }
                                            }
                                        }
                                    }
                                    if (busy) item { Text("ONYX is thinking…", color = Muted, modifier = Modifier.padding(8.dp)) }
                                    if (error.isNotBlank()) item { Text(error, color = Color(0xFFFF8585), fontSize = 12.sp) }
                                }
                            }
                            if (pendingFiles.isNotEmpty()) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pendingFiles.forEach { file -> AssistChip(onClick = { pendingFiles = pendingFiles - file }, label = { Text(file.name, maxLines = 1) }, leadingIcon = { Icon(Icons.Default.AttachFile, null) }) }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(12.dp).background(Panel, RoundedCornerShape(22.dp)).padding(8.dp), verticalAlignment = Alignment.Bottom) {
                                IconButton(onClick = { filePicker.launch(arrayOf("*/*")) }) { Icon(Icons.Default.AttachFile, "Attach files", tint = Muted) }
                                BasicTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.weight(1f).padding(12.dp), textStyle = androidx.compose.ui.text.TextStyle(color = fg, fontSize = 14.sp), cursorBrush = Brush.verticalGradient(listOf(Purple, Purple)), decorationBox = { inner -> Box { if (prompt.isEmpty()) Text("Message ONYX…", color = Muted); inner() } })
                                IconButton(enabled = !busy && (prompt.isNotBlank() || pendingFiles.isNotEmpty()), onClick = {
                                    val question = prompt.trim().ifBlank { "Please analyze the attached file(s)." }
                                    val userMessage = ChatMessage("user", question, pendingFiles)
                                    val updated = messages + userMessage
                                    prompt = ""; pendingFiles = emptyList(); updateMessages(updated)
                                    if (apiKey.isBlank()) error = "Add your API key in Settings to connect an AI model."
                                    else {
                                        busy = true; error = ""
                                        scope.launch {
                                            try {
                                                val answer = withContext(Dispatchers.IO) { askModel(endpoint, model, apiKey, systemPrompt, temperature, updated) }
                                                updateMessages(updated + ChatMessage("assistant", answer))
                                            } catch (e: Exception) { error = "Connection failed: ${e.message ?: "check your API settings"}" }
                                            finally { busy = false }
                                        }
                                    }
                                }) { Icon(Icons.Default.ArrowUpward, "Send", tint = Color.White, modifier = Modifier.background(Purple, RoundedCornerShape(14.dp)).padding(10.dp)) }
                            }
                            Text("AI can make mistakes. Check generated code before running it.", color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 7.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun readAttachment(uri: Uri): Attachment? {
    return try {
        val resolver = appResolver ?: return null
        val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "attachment"
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 8 * 1024 * 1024) return Attachment(name, mime, "[File too large to include: ${bytes.size / 1024} KB]")
        when {
            mime.startsWith("image/") -> Attachment(name, mime, imageData = Base64.encodeToString(bytes, Base64.NO_WRAP))
            name.endsWith(".zip", true) -> {
                val details = StringBuilder("ZIP archive contents:\n")
                ZipInputStream(bytes.inputStream()).use { zip ->
                    var entry = zip.nextEntry
                    var count = 0
                    while (entry != null && count < 80) {
                        details.append(if (entry.isDirectory) "Folder: " else "File: ").append(entry.name).append('\n')
                        if (!entry.isDirectory && isTextFile(entry.name)) {
                            val content = zip.readBytes().toString(Charsets.UTF_8).take(12000)
                            details.append(content).append("\n---\n")
                        }
                        zip.closeEntry(); entry = zip.nextEntry; count++
                    }
                }
                Attachment(name, mime, details.toString())
            }
            isTextFile(name) || mime.startsWith("text/") || mime.contains("json") || mime.contains("xml") ->
                Attachment(name, mime, bytes.toString(Charsets.UTF_8).take(30000))
            else -> Attachment(name, mime, "[Attached file: $mime, ${bytes.size} bytes. This file type is attached by name; text extraction is not available.]")
        }
    } catch (_: Exception) { null }
}

private var appResolver: android.content.ContentResolver? = null

private fun isTextFile(name: String) = listOf(".txt", ".md", ".kt", ".java", ".py", ".js", ".ts", ".html", ".css", ".json", ".xml", ".yml", ".yaml", ".gradle", ".kts", ".csv", ".log", ".sh", ".properties").any { name.endsWith(it, true) }

private fun askModel(base: String, model: String, key: String, instructions: String, temperature: Float, history: List<ChatMessage>): String {
    val conn = (URL(base.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 25000; readTimeout = 90000; doOutput = true
        setRequestProperty("Authorization", "Bearer $key"); setRequestProperty("Content-Type", "application/json")
    }
    val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", instructions))
    history.forEach { msg ->
        val content = if (msg.files.isEmpty()) msg.text else {
            val parts = JSONArray().put(JSONObject().put("type", "text").put("text", msg.text))
            msg.files.forEach { file ->
                if (file.imageData.isNotBlank()) parts.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:${file.mime};base64,${file.imageData}")))
                else parts.put(JSONObject().put("type", "text").put("text", "\n\n[File: ${file.name}]\n${file.text}"))
            }
            parts
        }
        msgs.put(JSONObject().put("role", msg.role).put("content", content))
    }
    val payload = JSONObject().put("model", model).put("messages", msgs).put("temperature", temperature.toDouble())
    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val response = stream.bufferedReader().use { it.readText() }
    if (code !in 200..299) throw IllegalStateException("HTTP $code: ${response.take(400)}")
    return JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
}

private fun sessionsToJson(sessions: List<ChatSession>): String {
    val array = JSONArray()
    sessions.forEach { session ->
        val msgs = JSONArray()
        session.messages.forEach { msg ->
            val files = JSONArray()
            msg.files.forEach { files.put(JSONObject().put("name", it.name).put("mime", it.mime).put("text", it.text).put("image", it.imageData)) }
            msgs.put(JSONObject().put("role", msg.role).put("text", msg.text).put("files", files))
        }
        array.put(JSONObject().put("id", session.id).put("title", session.title).put("messages", msgs))
    }
    return array.toString()
}

private fun loadSessions(raw: String): List<ChatSession> = try {
    val array = JSONArray(raw)
    (0 until array.length()).map { i ->
        val obj = array.getJSONObject(i); val msgs = obj.getJSONArray("messages")
        ChatSession(obj.getString("id"), obj.optString("title", "Chat"), (0 until msgs.length()).map { j ->
            val m = msgs.getJSONObject(j); val files = m.optJSONArray("files") ?: JSONArray()
            ChatMessage(m.getString("role"), m.getString("text"), (0 until files.length()).map { k ->
                val f = files.getJSONObject(k); Attachment(f.getString("name"), f.getString("mime"), f.optString("text"), f.optString("image"))
            })
        })
    }
} catch (_: Exception) { emptyList() }
