// Dashboard settings: where the database lives, and in shared mode which LAN
// server it mirrors. Paths only — this page never reads or sends health
// values, and the stored SMB password is never shown back to us.
// Contract (docs/clients.md): in shared mode the server's share holds the
// AUTHORITATIVE copy; the dashboard pulls at startup, works on a local mirror,
// and publishes after a successful sync. The share wins conflicts on both
// this client and the phone.
const $ = (id) => document.getElementById(id);
const hdrs = { "x-oura-dash": "1", "content-type": "application/json" };

let current = "";
let settings = {};

function mode() {
  const r = document.querySelector('input[name="st-mode"]:checked');
  return r ? r.value : "local";
}

function setMode(m) {
  const radio = document.querySelector(`input[name="st-mode"][value="${m}"]`);
  if (radio) radio.checked = true;
  $("st-pick").hidden = m !== "local";
  $("st-share").hidden = m !== "smb";
}

function smbFields() {
  return {
    enabled: mode() === "smb",
    host: $("st-host").value.trim(),
    share: $("st-share-name").value.trim(),
    file: $("st-file").value.trim(),
    user: $("st-user").value.trim(),
  };
}

function renderStatus(s) {
  const el = $("st-status");
  if (!s) { el.textContent = ""; return; }
  if (!s.configured) { el.textContent = "Shared mode is not configured — fill the fields and Save."; return; }
  const one = (o) => o ? `${o.path}  ${o.fp || "(no file there)"}` : "(?)";
  const lines = [
    `local: ${one(s.local)}`,
    `share: ${one(s.remote)}`,
    `seen:  ${s.seen || "(never — Pull will fetch the server copy)"}`,
  ];
  if (s.remote && typeof s.remote.journals === "number") {
    lines.push(s.remote.journals
      ? `journals: ${s.remote.journals} delta file(s) beside the base — Compact folds them in`
      : "journals: none pending");
  }
  if (s.remote && s.remote.fp && s.seen === s.remote.fp && s.local && s.local.fp === s.remote.fp) {
    lines.push("in sync");
  } else if (s.remote && s.remote.fp && s.seen !== s.remote.fp) {
    lines.push("the share changed since our last look — Pull first (the share wins)");
  }
  el.textContent = lines.join("\n");
}

function fill(st) {
  settings = st;
  current = st.current || "";
  $("st-current").textContent = current || "(unknown)";
  $("st-settings-file").textContent = st.settings_file || "dashboard-settings.json";
  setMode(st.shared_mode ? "smb" : "local");

  // Local-mode picker (unchanged behavior).
  const saved = st.saved || current;
  const list = $("st-list");
  list.innerHTML = "";
  const seen = new Set();
  for (const d of st.discovered || []) {
    if (seen.has(d.path)) continue;
    seen.add(d.path);
    const opt = document.createElement("option");
    opt.value = d.path;
    opt.textContent = `${d.path}  —  ${d.label}`;
    if (d.path === (st.saved || "")) opt.selected = true;
    list.appendChild(opt);
  }
  if (!seen.size) {
    const opt = document.createElement("option");
    opt.value = "";
    opt.textContent = "(no databases found — type a path instead)";
    list.appendChild(opt);
  }
  if (!st.shared_mode && saved && !list.value) $("st-path").value = saved;

  // Shared-mode fields. The password never comes back from the server; an
  // empty field means "keep the stored one".
  const smb = st.smb || {};
  $("st-host").value = smb.host || "";
  $("st-share-name").value = smb.share || "";
  $("st-file").value = smb.file || "";
  $("st-user").value = smb.user || "";
  $("st-pass").value = "";
  $("st-pass").placeholder = smb.password_set ? "(stored — blank keeps it)" : "(none)";
  if (st.saved) $("st-mirror").value = st.saved;
}

async function load() {
  try {
    const r = await fetch("/api/settings");
    fill(await r.json());
  } catch (e) {
    $("st-msg").textContent = "could not load settings: " + e;
  }
}

async function loadStatus() {
  try {
    renderStatus(await (await fetch("/api/db/status")).json());
  } catch (e) {
    renderStatus(null);
  }
}

async function save(useDefault) {
  const msg = $("st-msg");
  const body = {};
  if (useDefault) {
    body.path = "";
  } else if (mode() === "smb") {
    // The local mirror may not exist yet — the first pull creates it.
    body.path = $("st-mirror").value.trim();
  } else {
    body.path = ($("st-path").value.trim() || $("st-list").value || "").trim();
  }
  const smb = smbFields();
  const pass = $("st-pass").value;
  if (pass !== "") smb.password = pass; // blank = keep the stored password
  body.smb = smb;
  try {
    const r = await fetch("/api/settings", { method: "POST", headers: hdrs, body: JSON.stringify(body) });
    const out = await r.json();
    if (out.ok) {
      msg.textContent = out.shared_mode
        ? "Saved. The share is authoritative; pull/push happen at each start and sync — or use the buttons now."
        : useDefault
          ? "Saved — defaults will be used after the next restart."
          : `Saved — ${out.path} will be used after the next restart.`;
    } else {
      msg.textContent = "Not saved: " + (out.error || "unknown error");
    }
  } catch (e) {
    msg.textContent = "Not saved: " + e;
  }
  await load();
  await loadStatus();
}

async function act(which) {
  const msg = $("st-msg");
  msg.textContent = `${which}…`;
  try {
    const out = await (await fetch(`/api/db/${which}`, { method: "POST", headers: hdrs })).json();
    msg.textContent = out.ok
      ? `${which}: ${out.detail || "done"}`
      : `${which} refused: ${out.detail || "error"}`;
  } catch (e) {
    msg.textContent = `${which} failed: ` + e;
  }
  await load();
  await loadStatus();
}

$("st-save").addEventListener("click", () => save(false));
$("st-reset").addEventListener("click", () => save(true));
$("st-check").addEventListener("click", loadStatus);
$("st-pull").addEventListener("click", () => act("pull"));
$("st-push").addEventListener("click", () => act("push"));
$("st-compact").addEventListener("click", () => act("compact"));
document.querySelectorAll('input[name="st-mode"]').forEach((radio) =>
  radio.addEventListener("change", () => {
    setMode(radio.value);
    if (radio.value === "local" && current) $("st-path").value = current;
    if (radio.value === "smb") { $("st-host").focus(); loadStatus(); }
  })
);
load().then(loadStatus);
