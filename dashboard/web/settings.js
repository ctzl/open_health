// Dashboard settings: where the shared database lives. Paths only — this page
// never reads or sends health values.
const $ = (id) => document.getElementById(id);
const hdrs = { "x-oura-dash": "1", "content-type": "application/json" };

let current = "";

function isNetworkPath(p) {
  return !!p && (p.startsWith("\\\\") || p.startsWith("//"));
}

function setMode(mode) {
  const radio = document.querySelector(`input[name="st-mode"][value="${mode}"]`);
  if (radio) radio.checked = true;
  $("st-pick").hidden = false;
}

function fill(st) {
  current = st.current || "";
  $("st-current").textContent = current || "(unknown)";
  $("st-settings-file").textContent = st.settings_file || "dashboard-settings.json";
  const saved = st.saved || current;
  setMode(isNetworkPath(saved) ? "smb" : "local");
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
}

async function load() {
  try {
    const r = await fetch("/api/settings");
    fill(await r.json());
  } catch (e) {
    $("st-msg").textContent = "could not load settings: " + e;
  }
}

async function save(useDefault) {
  const msg = $("st-msg");
  let path = "";
  if (!useDefault) {
    path = ($("st-path").value.trim() || $("st-list").value || "").trim();
  }
  try {
    const r = await fetch("/api/settings", {
      method: "POST",
      headers: hdrs,
      body: JSON.stringify({ path }),
    });
    const out = await r.json();
    if (out.ok) {
      msg.textContent = useDefault
        ? "Saved — defaults will be used after the next restart."
        : `Saved — ${out.path} will be used after the next restart.`;
    } else {
      msg.textContent = "Not saved: " + (out.error || "unknown error");
    }
  } catch (e) {
    msg.textContent = "Not saved: " + e;
  }
  await load();
}

$("st-save").addEventListener("click", () => save(false));
$("st-reset").addEventListener("click", () => save(true));
document.querySelectorAll('input[name="st-mode"]').forEach((radio) =>
  radio.addEventListener("change", () => {
    setMode(radio.value);
    if (radio.value === "local" && current && !isNetworkPath(current)) {
      $("st-path").value = current;
    } else if (radio.value === "smb") {
      $("st-path").focus();
    }
  })
);
load();
