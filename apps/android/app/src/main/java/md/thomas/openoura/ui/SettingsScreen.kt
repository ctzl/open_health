package md.thomas.openoura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import md.thomas.openoura.core.Core
import md.thomas.openoura.ble.SyncScheduler
import md.thomas.openoura.store.Prefs
import md.thomas.openoura.store.SmbDb
import md.thomas.openoura.store.SummaryCache
import md.thomas.openoura.store.Crypto

/** Serial labels are long hex; the picker shows a memorable tail. */
private fun truncate(serial: String): String =
    if (serial.length <= 10) serial else serial.take(4) + "…" + serial.takeLast(4)

/**
 * Settings: where this phone's database lives. Local (always the working copy)
 * plus the optional LAN/SMB authoritative share (SmbDb): the share holds the
 * file the desktop dashboard and other clients use; the phone pulls it at app
 * start and pushes a consistent snapshot after each ring sync.
 */
@Composable
fun SettingsScreen(vm: SummaryViewModel, onBack: () -> Unit) {
    val colors = Obs.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val p = Prefs.of(context)
    var enabled by remember { mutableStateOf(p.getBoolean(SmbDb.PREF_ENABLED, false)) }
    var host by remember { mutableStateOf(p.getString(SmbDb.PREF_HOST, "") ?: "") }
    var share by remember { mutableStateOf(p.getString(SmbDb.PREF_SHARE, "") ?: "") }
    var file by remember { mutableStateOf(p.getString(SmbDb.PREF_FILE, "") ?: "oura.db") }
    var user by remember { mutableStateOf(p.getString(SmbDb.PREF_USER, "") ?: "") }
    var password by remember { mutableStateOf(
        try {
            p.getString(SmbDb.PREF_PASS_ENC, "")?.takeIf { it.isNotEmpty() }
                ?.let { String(Crypto.decrypt(it), Charsets.UTF_8) } ?: ""
        } catch (_: Exception) { "" }
    ) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(SyncScheduler.autoSyncEnabled(context)) }
    var hours by remember { mutableStateOf(SyncScheduler.autoSyncIntervalHours(context)) }
    var ring by remember { mutableStateOf(p.getString(Prefs.RING_SERIAL, "") ?: "") }
    var rings by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) { rings = withContext(Dispatchers.IO) { Core.rings(context) } }

    Sheet("Settings", onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "The phone always works on a local copy of the shared database. " +
                    "Enable the LAN share to keep the authoritative `oura.db` on your " +
                    "server (SMB): the app downloads it when it opens, and uploads a " +
                    "consistent snapshot after every ring sync — the same file the " +
                    "desktop dashboard uses; its settings page asks for the same " +
                    "host, share and path.",
                fontFamily = Obs.prose, fontSize = 14.sp, color = colors.ink2,
            )

            Row(
                Modifier.fillMaxWidth().clickable { enabled = !enabled }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.padding(top = 4.dp)
                        .background(
                            if (enabled) colors.good else colors.rule,
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(if (enabled) "on" else "off",
                        fontFamily = Obs.mono, fontSize = 11.sp,
                        color = colors.ink)
                }
                Text("Keep the database on the LAN/SMB server",
                    fontFamily = Obs.prose, fontSize = 14.sp, color = colors.ink)
            }

            Rule("server")
            Field("host", host, { host = it }, "192.0.2.10 or a server name")
            Field("share", share, { share = it }, "share")
            Field("path in share", file, { file = it }, "Oura/oura.db")
            Field("user", user, { user = it }, "guest")
            Field("password", password, { password = it }, "", password = true)

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Action("save") {
                    SmbDb.saveConfig(context, enabled, host, share, file, user, password)
                    status = "saved"
                }
                Action("pull now") {
                    busy = true; status = "queued — this phone is busy with the local db (a sync or model pass); the pull starts when it is free…"
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            md.thomas.openoura.DbGate.lock.withLock {
                                SmbDb.pullManual(context) { msg -> scope.launch { status = msg } }
                            }
                        }
                        status = describe(r); busy = false
                    }
                }
                Action("push now") {
                    busy = true; status = "queued — this phone is busy with the local db (a sync or model pass); the push starts when it is free…"
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            md.thomas.openoura.DbGate.lock.withLock {
                                SmbDb.pushAfterSync(context) { msg -> scope.launch { status = msg } }
                            }
                        }
                        status = describe(r); busy = false
                    }
                }
            }

            Text(
                if (busy) (status ?: "…") else status ?: "",
                fontFamily = Obs.mono, fontSize = 12.sp, color = colors.ink2,
            )

            // Background auto-sync control: the periodic ring sync the app has
            // always run on a fixed 6 h cadence — now user-owned (off, or a
            // chosen interval). Applies immediately, no save button.
            Rule("background sync")
            Text(
                "The app syncs your ring in the background on a schedule, so data " +
                    "is fresh when you next open it. Turn it off to sync only " +
                    "from the Sync screen.",
                fontFamily = Obs.prose, fontSize = 13.sp, color = colors.ink2,
            )
            Row(
                Modifier.fillMaxWidth().clickable {
                    auto = !auto
                    SyncScheduler.setAutoSync(context, auto, hours)
                    status = if (auto) "background sync on — every $hours h" else "background sync off"
                }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.padding(top = 4.dp)
                        .background(
                            if (auto) colors.good else colors.rule,
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(if (auto) "on" else "off",
                        fontFamily = Obs.mono, fontSize = 11.sp,
                        color = colors.ink)
                }
                Text("Sync the ring in the background",
                    fontFamily = Obs.prose, fontSize = 14.sp, color = colors.ink)
            }
            if (auto) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SyncScheduler.INTERVAL_CHOICES_HOURS.forEach { h ->
                        Action(if (hours == h) "${h} h ✓" else "${h} h") {
                            hours = h
                            SyncScheduler.setAutoSync(context, true, h)
                            status = "background sync — every $h h (the wait restarts from now)"
                        }
                    }
                }
            }

            // Ring picker: a shared DB can hold more than one ring (docs/clients.md
            // → resolve_summary_serial). Writing the pref immediately keeps this
            // independent of the SMB "save" button above.
            if (rings.size > 1 || ring.isNotEmpty()) {
                Rule("ring")
                Text(
                    if (rings.size > 1)
                        "This database holds ${rings.size} rings. Pick which one the app " +
                        "describes; it is used for the summary immediately."
                    else
                        "The selected ring is used for the summary.",
                    fontFamily = Obs.prose, fontSize = 13.sp, color = colors.ink2,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action(if (ring.isEmpty()) "auto ✓" else "auto") {
                        ring = ""; Prefs.of(context).edit().remove(Prefs.RING_SERIAL).apply()
                        SummaryCache.clear(context); vm.reload()
                        status = "auto (single-ring databases only)"
                    }
                    rings.forEach { serial ->
                        Action(if (ring == serial) truncate(serial) + " ✓" else truncate(serial)) {
                            ring = serial
                            Prefs.of(context).edit().putString(Prefs.RING_SERIAL, serial).apply()
                            SummaryCache.clear(context); vm.reload()
                            status = "ring → ${truncate(serial)}"
                        }
                    }
                }
            }

            Text(
                "Conflict rule: the server copy wins. If the share changed since this " +
                    "phone last synced, the phone re-pulls instead of overwriting — " +
                    "sync one ring from one device at a time.",
                fontFamily = Obs.prose, fontSize = 12.sp, color = colors.muted,
            )
            Spacer(Modifier.padding(4.dp))
        }
    }
}

private fun describe(o: SmbDb.Outcome): String = when (o) {
    is SmbDb.Outcome.Disabled -> "share disabled or incomplete — fill host, share, path"
    is SmbDb.Outcome.Skipped -> "skipped: ${o.why}"
    is SmbDb.Outcome.Pulled -> if (o.delta)
            "pulled ${(o.wire + 512) / 1024} KiB delta of ${(o.bytes + 512) / 1024} KiB"
        else
            "pulled ${(o.bytes + 512) / 1024} KiB"
    is SmbDb.Outcome.Pushed -> "pushed ${(o.bytes + 512) / 1024} KiB"
    is SmbDb.Outcome.Conflict -> "conflict: ${o.why}"
    is SmbDb.Outcome.Failed -> "failed: ${o.error}"
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, placeholder: String, password: Boolean = false) {
    val colors = Obs.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Rule(label)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = TextStyle(fontFamily = Obs.mono, fontSize = 14.sp, color = colors.ink),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.ink),
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.rule.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    val colors = Obs.colors
    Text(
        text,
        fontFamily = Obs.mono, fontSize = 12.sp, color = colors.ink,
        modifier = Modifier
            .background(colors.rule.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
