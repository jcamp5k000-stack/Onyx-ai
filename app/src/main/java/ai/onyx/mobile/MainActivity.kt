package ai.onyx.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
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

private const val BACKEND_URL = "https://nrurhpjvpkagnsnetkir.supabase.co/functions/v1/onyx"

private val Ink = Color(0xFF101010)
private val SurfaceDark = Color(0xFF191919)
private val SurfaceRaised = Color(0xFF222222)
private val Line = Color(0xFF303030)
private val Accent = Color(0xFFB69CFF)
private val Muted = Color(0xFFA5A5A5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("onyx_settings", MODE_PRIVATE)
        prefs.edit().remove("api_key").remove("endpoint").remove("model").apply()
        setContent {
            var accessKey by remember { mutableStateOf(prefs.getString("access_key", "") ?: "") }
            var keyInput by remember { mutableStateOf("") }
            var activated by remember { mutableStateOf(accessKey.isNotBlank()) }
            var verifying by remember { mutableStateOf(false) }
            var busy by remember { mutableStateOf(false) }
            var prompt by remember { mutableStateOf("") }
            var notice by remember { mutableStateOf("") }
            var drawerOpen by remember { mutableStateOf(false) }
            val messages = remember { mutableStateListOf<Pair<String, String>>() }
            val scope = rememberCoroutineScope()

            fun saveMessages() {
                val array = JSONArray()
                messages.forEach { (role, body) ->
                    array.put(JSONObject().put("role", role).put("text", body))
                }
                prefs.edit().putString("chat_messages", array.toString()).apply()
            }

            LaunchedEffect(Unit) {
                if (accessKey.isNotBlank()) {
                    try {
                        withContext(Dispatchers.IO) {
                            postJson("/activate", JSONObject().put("key", accessKey), null)
                        }
                    } catch (e: Exception) {
                        activated = false
                        accessKey = ""
                        prefs.edit().remove("access_key").apply()
                        notice = e.message ?: "Your access key is no longer valid."
                    }
                }
                try {
                    val saved = JSONArray(prefs.getString("chat_messages", "[]") ?: "[]")
                    for (i in 0 until saved.length()) {
                        val item = saved.getJSONObject(i)
                        messages.add(item.getString("role") to item.getString("text"))
                    }
                } catch (_: Exception) { }
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Ink,
                    surface = SurfaceDark,
                    surfaceVariant = SurfaceRaised,
                    primary = Accent,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                if (!activated) {
                    Column(
                        Modifier.fillMaxSize().background(Ink).padding(26.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(58.dp).background(Accent, RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Code, null, tint = Ink, modifier = Modifier.size(30.dp)) }
                        Spacer(Modifier.height(20.dp))
                        Text("ONYX", fontSize = 29.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("Your private coding assistant", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(32.dp))
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Access key") },
                            placeholder = { Text("Enter your ONYX key") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Accent, focusedLabelColor = Accent)
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            enabled = keyInput.isNotBlank() && !verifying,
                            onClick = {
                                verifying = true
                                notice = ""
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            postJson("/activate", JSONObject().put("key", keyInput.trim()), null)
                                        }
                                        accessKey = keyInput.trim()
                                        prefs.edit().putString("access_key", accessKey).apply()
                                        activated = true
                                    } catch (e: Exception) {
                                        notice = e.message ?: "Could not verify key."
                                    } finally { verifying = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Ink)
                        ) { Text(if (verifying) "Checking key…" else "Continue", fontWeight = FontWeight.Bold) }
                        if (notice.isNotBlank()) Text(notice, color = Color(0xFFFF8585), modifier = Modifier.padding(top = 12.dp))
                    }
                } else {
                    ModalNavigationDrawer(
                        drawerState = rememberDrawerState(if (drawerOpen) DrawerValue.Open else DrawerValue.Closed),
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerContainerColor = Color(0xFF171717),
                                drawerContentColor = Color.White
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(34.dp).background(Accent, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Code, null, tint = Ink)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text("ONYX", fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 19.sp)
                                }
                                NavigationDrawerItem(
                                    label = { Text("New chat") },
                                    selected = false,
                                    onClick = {
                                        messages.clear()
                                        notice = ""
                                        prefs.edit().remove("chat_messages").apply()
                                        drawerOpen = false
                                    },
                                    icon = { Icon(Icons.Default.Add, null) }
                                )
                                NavigationDrawerItem(
                                    label = { Text("Recent conversation") },
                                    selected = false,
                                    onClick = { drawerOpen = false },
                                    icon = { Icon(Icons.Default.Terminal, null) }
                                )
                                Spacer(Modifier.weight(1f))
                                NavigationDrawerItem(
                                    label = { Text("Settings") },
                                    selected = false,
                                    onClick = { drawerOpen = false },
                                    icon = { Icon(Icons.Default.Settings, null) }
                                )
                                Text("ONYX AI · Private access", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(18.dp))
                            }
                        }
                    ) {
                        Column(Modifier.fillMaxSize().background(Ink)) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { drawerOpen = true }) {
                                    Icon(Icons.Default.Menu, "Open menu", tint = Color.White)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("ONYX", fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                    Text("Code anything.", color = Muted, fontSize = 11.sp)
                                }
                                IconButton(onClick = {
                                    messages.clear()
                                    notice = ""
                                    prefs.edit().remove("chat_messages").apply()
                                }) { Icon(Icons.Default.Add, "New chat", tint = Color.White) }
                            }
                            HorizontalDivider(color = Line)

                            if (messages.isEmpty()) {
                                LazyColumn(
                                    Modifier.weight(1f).fillMaxWidth(),
                                    contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 48.dp, bottom = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    item {
                                        Text("◈", color = Accent, fontSize = 34.sp)
                                        Spacer(Modifier.height(12.dp))
                                        Text("What are we building?", fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.height(7.dp))
                                        Text("Your AI workspace for code, Android apps, scripts, and game modding.", color = Muted, fontSize = 14.sp)
                                        Spacer(Modifier.height(18.dp))
                                    }
                                    item { Text("START WITH A PROJECT", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp) }
                                    item {
                                        PromptCard("Build an Android APK", "Create an app, project structure, and build workflow.") { prompt = "Help me build an Android APK. Ask what the app should do, then provide complete project files and build steps." }
                                    }
                                    item {
                                        PromptCard("Write a game mod or script", "For offline games, private testing, and permitted modding.") { prompt = "Help me create a game mod or script for an offline game or a game where modding is permitted. Explain the setup and provide the code." }
                                    }
                                    item {
                                        PromptCard("Debug code", "Find errors and explain how to fix them.") { prompt = "Help me debug this code. Explain the issue and return the corrected complete code: " }
                                    }
                                    item {
                                        PromptCard("Create a coding tool", "Build utilities, launchers, and developer tools.") { prompt = "Help me build a useful coding tool. Suggest a clean Android implementation and provide the complete code." }
                                    }
                                    if (notice.isNotBlank()) item { Text(notice, color = Color(0xFFFF8585), fontSize = 12.sp) }
                                }
                            } else {
                                LazyColumn(
                                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                                    contentPadding = PaddingValues(vertical = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(20.dp)
                                ) {
                                    items(messages) { message ->
                                        Column(Modifier.fillMaxWidth()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    Modifier.size(25.dp).background(if (message.first == "user") SurfaceRaised else Accent, CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (message.first == "user") Text("Y", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    else Icon(Icons.Default.Code, null, tint = Ink, modifier = Modifier.size(15.dp))
                                                }
                                                Spacer(Modifier.width(9.dp))
                                                Text(if (message.first == "user") "You" else "ONYX", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            }
                                            Spacer(Modifier.height(9.dp))
                                            Text(message.second, color = Color(0xFFE8E8E8), fontSize = 14.sp, lineHeight = 21.sp)
                                        }
                                    }
                                    if (busy) item { Text("ONYX is working…", color = Muted, fontSize = 13.sp) }
                                    if (notice.isNotBlank()) item { Text(notice, color = Color(0xFFFF8585), fontSize = 12.sp) }
                                }
                            }

                            Surface(color = Ink, shadowElevation = 8.dp) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth().background(SurfaceRaised, RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        TextField(
                                            value = prompt,
                                            onValueChange = { prompt = it },
                                            modifier = Modifier.weight(1f),
                                            placeholder = { Text("Message ONYX…", color = Muted) },
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = Color.Transparent,
                                                unfocusedContainerColor = Color.Transparent,
                                                focusedIndicatorColor = Color.Transparent,
                                                unfocusedIndicatorColor = Color.Transparent,
                                                cursorColor = Accent
                                            ),
                                            maxLines = 6
                                        )
                                        IconButton(
                                            enabled = !busy && prompt.isNotBlank(),
                                            onClick = {
                                                val question = prompt.trim()
                                                prompt = ""
                                                notice = ""
                                                messages.add("user" to question)
                                                saveMessages()
                                                busy = true
                                                scope.launch {
                                                    try {
                                                        val requestMessages = messages.map { (role, body) ->
                                                            JSONObject().put("role", role).put("content", body)
                                                        }
                                                        val result = withContext(Dispatchers.IO) {
                                                            postJson("/chat", JSONObject().put("messages", JSONArray(requestMessages)).put("key", accessKey), accessKey)
                                                        }
                                                        messages.add("assistant" to result.getString("reply"))
                                                        saveMessages()
                                                    } catch (e: Exception) {
                                                        notice = e.message ?: "AI request failed."
                                                    } finally { busy = false }
                                                }
                                            }
                                        ) {
                                            Box(Modifier.size(38.dp).background(if (busy || prompt.isBlank()) Color(0xFF444444) else Accent, CircleShape), contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.ArrowUpward, "Send", tint = if (busy || prompt.isBlank()) Muted else Ink)
                                            }
                                        }
                                    }
                                    Text("ONYX can make mistakes. Review code before running it.", color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 7.dp, bottom = 3.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptCard(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = SurfaceDark,
        shape = RoundedCornerShape(17.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
    }
}

private fun postJson(path: String, payload: JSONObject, accessKey: String?): JSONObject {
    val connection = (URL(BACKEND_URL.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15000
        readTimeout = 90000
        doOutput = true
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
