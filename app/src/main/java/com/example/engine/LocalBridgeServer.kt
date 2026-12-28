package com.example.engine

import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BridgeActivity(
    val id: Long = System.nanoTime(),
    val clientIp: String,
    val action: String,
    val detail: String,
    val allowed: Boolean,
    val timeLabel: String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
)

data class BridgeState(
    val isRunning: Boolean = false,
    val port: Int = LocalBridgeServer.DEFAULT_PORT,
    val pin: String = LocalBridgeServer.generatePin(),
    val localIp: String = "127.0.0.1",
    val requestCount: Int = 0,
    val lastError: String? = null,
    val activities: List<BridgeActivity> = emptyList(),
) {
    val accessUrl: String get() = "http://$localIp:$port"
}

class LocalBridgeServer(
    private val deviceController: DeviceController,
    private val isRemoteAllowed: () -> Boolean = { true },
    private val onSpeakFromPc: (String) -> Unit,
    private val onNoteFromPc: suspend (String) -> Unit,
    private val onClientSeen: suspend (String) -> Unit,
    private val onLogCommand: suspend (String, String, Boolean) -> Unit,
    private val onSecurityEvent: suspend (String, String, String) -> Unit = { _, _, _ -> },
) {
    companion object {
        const val DEFAULT_PORT = 8765
        private val secureRandom = SecureRandom()

        fun generatePin(): String {
            val number = 100000 + secureRandom.nextInt(900000)
            return number.toString()
        }
    }

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _state = MutableStateFlow(
        BridgeState(localIp = deviceController.getLocalIpAddress())
    )
    val state: StateFlow<BridgeState> = _state.asStateFlow()

    fun regeneratePin() {
        _state.value = _state.value.copy(pin = generatePin())
    }

    fun refreshIp() {
        _state.value = _state.value.copy(localIp = deviceController.getLocalIpAddress())
    }

    fun start(port: Int = DEFAULT_PORT) {
        if (_state.value.isRunning) return
        val ip = deviceController.getLocalIpAddress()
        serverJob = scope.launch {
            try {
                val socket = ServerSocket(port, 16, InetAddress.getByName("0.0.0.0"))
                serverSocket = socket
                _state.value = _state.value.copy(
                    isRunning = true,
                    port = port,
                    localIp = ip,
                    lastError = null,
                )
                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch { handleClient(client) }
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    lastError = "Could not start local server: ${e.message ?: "port busy"}",
                )
            }
        }
    }

    fun stop() {
        serverJob?.cancel()
        serverJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        _state.value = _state.value.copy(isRunning = false)
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            try {
                client.soTimeout = 5000
                val clientIp = client.inetAddress?.hostAddress ?: "unknown"
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.ROOT)
                val fullPath = parts[1]

                val headers = mutableMapOf<String, String>()
                var contentLength = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                        val value = line.substring(colon + 1).trim()
                        headers[key] = value
                        if (key == "content-length") {
                            contentLength = value.toIntOrNull()?.coerceIn(0, 65536) ?: 0
                        }
                    }
                }

                val body = if (contentLength > 0) {
                    val buffer = CharArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val read = reader.read(buffer, readTotal, contentLength - readTotal)
                        if (read <= 0) break
                        readTotal += read
                    }
                    String(buffer, 0, readTotal)
                } else {
                    ""
                }

                val pathOnly = fullPath.substringBefore('?')
                val queryParams = parseQuery(fullPath.substringAfter('?', ""))
                val providedPin = headers["x-bridge-pin"] ?: queryParams["pin"].orEmpty()

                when {
                    method == "GET" && (pathOnly == "/" || pathOnly == "/index.html") -> {
                        writeResponse(client, 200, "text/html; charset=utf-8", buildDashboardHtml())
                        recordActivity(clientIp, "DASHBOARD", "Opened local web panel", true)
                    }

                    method == "GET" && pathOnly == "/api/status" -> {
                        if (!isRemoteAllowed()) {
                            writeJson(client, 403, JSONObject().put("error", "Admin lock or Emergency Stop active"))
                            recordActivity(clientIp, "BLOCKED", "Remote access revoked", false)
                            onSecurityEvent("WARN", "PC_BLOCKED", "Blocked /api/status from $clientIp (revoked/locked)")
                            return
                        }
                        if (providedPin != _state.value.pin) {
                            writeJson(client, 401, JSONObject().put("error", "Invalid pairing PIN"))
                            recordActivity(clientIp, "AUTH FAIL", "Wrong PIN on /api/status", false)
                            onSecurityEvent("WARN", "PC_AUTH_FAIL", "Invalid PIN on /api/status from $clientIp")
                            return
                        }
                        onClientSeen(clientIp)
                        val snap = deviceController.refreshSnapshot()
                        val json = JSONObject().apply {
                            put("battery", snap.batteryPercent)
                            put("charging", snap.isCharging)
                            put("storageFreeGb", "%.1f".format(snap.storageFreeGb))
                            put("storageTotalGb", "%.1f".format(snap.storageTotalGb))
                            put("mediaVolume", snap.mediaVolumePercent)
                            put("ringerMode", snap.ringerMode.label)
                            put("torchOn", snap.torchOn)
                            put("torchAvailable", snap.torchAvailable)
                            put("model", snap.deviceModel)
                        }
                        writeJson(client, 200, json)
                        recordActivity(clientIp, "STATUS", "Read live phone telemetry", true)
                    }

                    method == "POST" && pathOnly == "/api/action" -> {
                        if (!isRemoteAllowed()) {
                            writeJson(client, 403, JSONObject().put("error", "Admin lock or Emergency Stop active"))
                            recordActivity(clientIp, "BLOCKED", "Remote command denied", false)
                            onSecurityEvent("WARN", "PC_BLOCKED", "Blocked /api/action from $clientIp (revoked/locked)")
                            return
                        }
                        if (providedPin != _state.value.pin) {
                            writeJson(client, 401, JSONObject().put("error", "Invalid pairing PIN"))
                            recordActivity(clientIp, "AUTH FAIL", "Wrong PIN on /api/action", false)
                            onSecurityEvent("CRITICAL", "PC_AUTH_FAIL", "Invalid PIN on /api/action from $clientIp")
                            return
                        }
                        onClientSeen(clientIp)
                        val payload = try {
                            JSONObject(body)
                        } catch (_: Exception) {
                            JSONObject()
                        }
                        val action = payload.optString("action")
                        val responseJson = executePcAction(action, payload, clientIp)
                        writeJson(client, 200, responseJson)
                    }

                    else -> {
                        writeJson(client, 404, JSONObject().put("error", "Not found"))
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun executePcAction(
        action: String,
        payload: JSONObject,
        clientIp: String,
    ): JSONObject {
        return when (action) {
            "torch_toggle" -> {
                val (ok, msg) = deviceController.toggleTorch()
                onLogCommand("PC: Toggle Torch", msg, ok)
                recordActivity(clientIp, "TORCH", msg, ok)
                JSONObject().put("ok", ok).put("message", msg).put("torchOn", deviceController.torchOn.value)
            }

            "volume_set" -> {
                val level = payload.optInt("value", 50).coerceIn(0, 100)
                val actual = deviceController.setStreamVolumePercent(AudioManager.STREAM_MUSIC, level)
                val msg = "Media volume set to $actual%"
                onLogCommand("PC: Volume $level%", msg, true)
                recordActivity(clientIp, "VOLUME", msg, true)
                JSONObject().put("ok", true).put("message", msg).put("mediaVolume", actual)
            }

            "ringer_mode" -> {
                val modeStr = payload.optString("mode", "NORMAL").uppercase(Locale.ROOT)
                val mode = when (modeStr) {
                    "VIBRATE" -> RingerModeState.VIBRATE
                    "SILENT" -> RingerModeState.SILENT
                    else -> RingerModeState.NORMAL
                }
                val (ok, msg) = deviceController.setRingerMode(mode)
                onLogCommand("PC: Ringer $modeStr", msg, ok)
                recordActivity(clientIp, "RINGER", msg, ok)
                JSONObject().put("ok", ok).put("message", msg)
            }

            "speak" -> {
                val text = payload.optString("text").trim().take(240)
                if (text.isEmpty()) {
                    JSONObject().put("ok", false).put("message", "Message is empty")
                } else {
                    onSpeakFromPc(text)
                    val msg = "Spoke aloud: \"$text\""
                    onLogCommand("PC: Speak", msg, true)
                    recordActivity(clientIp, "SPEAK", msg, true)
                    JSONObject().put("ok", true).put("message", msg)
                }
            }

            "add_note" -> {
                val text = payload.optString("text").trim().take(1000)
                if (text.isEmpty()) {
                    JSONObject().put("ok", false).put("message", "Note is empty")
                } else {
                    onNoteFromPc(text)
                    val msg = "Saved private note from PC"
                    onLogCommand("PC: Note", text.take(80), true)
                    recordActivity(clientIp, "NOTE", "Received note (${text.length} chars)", true)
                    JSONObject().put("ok", true).put("message", msg)
                }
            }

            "copy_clipboard" -> {
                val text = payload.optString("text").trim().take(1000)
                deviceController.copyToClipboard("From PC", text)
                val msg = "Copied text to phone clipboard"
                onLogCommand("PC: Clipboard", msg, true)
                recordActivity(clientIp, "CLIPBOARD", "Sent text to phone clipboard", true)
                JSONObject().put("ok", true).put("message", msg)
            }

            else -> JSONObject().put("ok", false).put("message", "Unknown action")
        }
    }

    private fun recordActivity(clientIp: String, action: String, detail: String, allowed: Boolean) {
        val current = _state.value
        val nextList = (listOf(BridgeActivity(clientIp = clientIp, action = action, detail = detail, allowed = allowed)) + current.activities)
            .take(25)
        _state.value = current.copy(
            requestCount = current.requestCount + 1,
            activities = nextList,
        )
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun writeJson(client: Socket, status: Int, json: JSONObject) {
        writeResponse(client, status, "application/json; charset=utf-8", json.toString())
    }

    private fun writeResponse(client: Socket, status: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val statusText = when (status) {
            200 -> "OK"
            401 -> "Unauthorized"
            404 -> "Not Found"
            else -> "Error"
        }
        val header = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.UTF_8)
        val out = client.getOutputStream()
        out.write(header)
        out.write(bytes)
        out.flush()
    }

    private fun buildDashboardHtml(): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>VaultAssist Local PC Bridge</title>
<style>
  body { margin:0; font-family:system-ui,-apple-system,sans-serif; background:#090e17; color:#f1f5f9; display:flex; justify-content:center; padding:24px; }
  .wrap { width:100%; max-width:560px; }
  .badge { display:inline-block; background:#0d2d27; color:#10e5a1; border:1px solid #10e5a155; padding:4px 12px; border-radius:999px; font-size:12px; font-weight:600; letter-spacing:.04em; }
  h1 { margin:12px 0 4px; font-size:26px; }
  p.sub { margin:0 0 20px; color:#94a3b8; font-size:14px; }
  .card { background:#101826; border:1px solid #24344d; border-radius:16px; padding:18px; margin-bottom:14px; }
  .row { display:flex; gap:10px; flex-wrap:wrap; align-items:center; }
  input, textarea { width:100%; box-sizing:border-box; background:#090e17; color:#f1f5f9; border:1px solid #24344d; border-radius:10px; padding:11px 12px; font-size:14px; }
  button { background:#10e5a1; color:#090e17; border:none; border-radius:10px; padding:10px 16px; font-weight:700; cursor:pointer; font-size:13px; }
  button.sec { background:#162133; color:#f1f5f9; border:1px solid #24344d; }
  .grid { display:grid; grid-template-columns:1fr 1fr; gap:10px; }
  .stat { background:#090e17; border-radius:12px; padding:12px; border:1px solid #1d2b42; }
  .stat .k { color:#94a3b8; font-size:11px; text-transform:uppercase; }
  .stat .v { font-size:20px; font-weight:700; color:#38bdf8; margin-top:4px; }
  #msg { margin-top:10px; font-size:13px; color:#10e5a1; min-height:18px; }
</style>
</head>
<body>
<div class="wrap">
  <span class="badge">100% LOCAL LAN • ZERO CLOUD</span>
  <h1>VaultAssist PC Control</h1>
  <p class="sub">Direct phone connection over your private Wi-Fi network.</p>

  <div class="card">
    <label style="font-size:12px;color:#94a3b8;display:block;margin-bottom:6px">6-Digit Pairing PIN (shown in app)</label>
    <div class="row">
      <input id="pin" placeholder="Enter 6-digit PIN" maxlength="6" style="flex:1;letter-spacing:4px;font-family:monospace;font-size:16px">
      <button onclick="loadStatus()">Connect</button>
    </div>
    <div id="msg"></div>
  </div>

  <div class="card">
    <div class="grid">
      <div class="stat"><div class="k">Battery</div><div class="v" id="bat">--%</div></div>
      <div class="stat"><div class="k">Free Storage</div><div class="v" id="sto">-- GB</div></div>
      <div class="stat"><div class="k">Media Volume</div><div class="v" id="vol">--%</div></div>
      <div class="stat"><div class="k">Sound Mode</div><div class="v" id="ring">--</div></div>
    </div>
  </div>

  <div class="card">
    <div class="row" style="margin-bottom:12px">
      <button onclick="sendAction({action:'torch_toggle'})">Toggle Flashlight</button>
      <button class="sec" onclick="sendAction({action:'ringer_mode',mode:'NORMAL'})">Ring</button>
      <button class="sec" onclick="sendAction({action:'ringer_mode',mode:'VIBRATE'})">Vibrate</button>
    </div>
    <label style="font-size:12px;color:#94a3b8">Media Volume: <span id="volLbl">50</span>%</label>
    <div class="row" style="margin-top:6px">
      <input type="range" id="volSlider" min="0" max="100" value="50" style="flex:1" oninput="volLbl.textContent=this.value">
      <button class="sec" onclick="sendAction({action:'volume_set',value:Number(volSlider.value)})">Apply</button>
    </div>
  </div>

  <div class="card">
    <textarea id="txt" rows="3" placeholder="Type text to speak on phone, copy to clipboard, or save as a private note..."></textarea>
    <div class="row" style="margin-top:10px">
      <button onclick="sendText('add_note')">Save Note</button>
      <button class="sec" onclick="sendText('copy_clipboard')">Copy to Phone</button>
      <button class="sec" onclick="sendText('speak')">Speak Aloud</button>
    </div>
  </div>
</div>
<script>
const p = () => document.getElementById('pin').value.trim();
const show = (t, ok=true) => { const m=document.getElementById('msg'); m.style.color=ok?'#10e5a1':'#fb7185'; m.textContent=t; };
async function loadStatus() {
  const res = await fetch('/api/status?pin='+encodeURIComponent(p()));
  const data = await res.json();
  if (!res.ok) { show(data.error||'Wrong PIN', false); return; }
  bat.textContent = data.battery + '%' + (data.charging?' ⚡':'');
  sto.textContent = data.storageFreeGb + ' GB';
  vol.textContent = data.mediaVolume + '%';
  volSlider.value = data.mediaVolume;
  volLbl.textContent = data.mediaVolume;
  ring.textContent = data.ringerMode;
  show('Connected to ' + data.model + ' (local LAN)');
}
async function sendAction(body) {
  const res = await fetch('/api/action?pin='+encodeURIComponent(p()), {
    method:'POST', headers:{'Content-Type':'application/json','X-Bridge-Pin':p()}, body:JSON.stringify(body)
  });
  const data = await res.json();
  if (!res.ok) { show(data.error||'Action blocked', false); return; }
  show(data.message||'Done', data.ok!==false);
  loadStatus();
}
function sendText(action) {
  const text = document.getElementById('txt').value.trim();
  if (!text) { show('Type a message first.', false); return; }
  sendAction({action, text});
}
</script>
</body>
</html>
""".trimIndent()
}
