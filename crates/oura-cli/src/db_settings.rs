//! Where the CLI and dashboard find their SQLite database.
//!
//! Resolution order (first hit wins):
//!   1. an explicit `--db` flag,
//!   2. the `OURA_DB_FILE` environment variable,
//!   3. `dashboard-settings.json` in the repo root — written by the dashboard's
//!      `/settings` page, which lets the DB live on a LAN/SMB share
//!      (e.g. `\\server\share\Oura\oura.db` or a mapped drive) instead of next
//!      to the checkout,
//!   4. the historical defaults: `./oura.db`, then the sibling open_oura checkout.
//!
//! The settings file is machine configuration, not data: it is gitignored and
//! contains no personal health values. Switching the path takes effect on the
//! next launch — the running server keeps serving the database it opened.

use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};

#[derive(Debug, Default, Serialize, Deserialize)]
pub struct DbSettings {
    /// Path to the database file this client works on. With `smb` enabled this
    /// is the LOCAL working mirror (the share stays authoritative); it may
    /// point at a file that does not exist yet — the first pull creates it.
    #[serde(default)]
    pub db_path: Option<String>,
    /// Shared-database settings (docs/clients.md): the always-on LAN server
    /// holds the authoritative copy; we pull at start and push after sync.
    #[serde(default)]
    pub smb: crate::db_sync::SmbSettings,
    /// Fingerprint (`size:mtime`) of the share's file as we last saw it — the
    /// push conflict check. Cleared whenever the settings are edited (same
    /// rule as the phone: a settings change means the next start pulls again).
    #[serde(default)]
    pub server_fp: Option<String>,
}

/// The repo root: this module's checkout when running from `target/…` (the exe
/// lives at `<repo>/target/<profile>/…`), else the current directory.
fn repo_root() -> PathBuf {
    if let Ok(exe) = std::env::current_exe() {
        // oura.exe -> release -> target -> repo
        if let Some(root) = exe.parent().and_then(|p| p.parent()).and_then(|p| p.parent()) {
            if root.join("Cargo.toml").exists() {
                return root.to_path_buf();
            }
        }
    }
    std::env::current_dir().unwrap_or_else(|_| PathBuf::from("."))
}

pub fn settings_path() -> PathBuf {
    repo_root().join("dashboard-settings.json")
}

pub fn read_settings() -> DbSettings {
    match std::fs::read_to_string(settings_path()) {
        Ok(text) => serde_json::from_str(&text).unwrap_or_default(),
        Err(_) => DbSettings::default(),
    }
}

pub fn write_settings(settings: &DbSettings) -> Result<()> {
    let text = serde_json::to_string_pretty(settings).context("serialize settings")?;
    std::fs::write(settings_path(), text).with_context(|| {
        format!(
            "write {} (is it writable?)",
            settings_path().display()
        )
    })
}

/// Paths worth offering on the settings page: the historical locations plus
/// any network share this machine already has a session for — enumerated
/// live from the Windows redirector, so nothing about a particular LAN is
/// hardcoded into the shipped code.
pub fn discover_dbs() -> Vec<(String, String)> {
    let mut found = Vec::new();
    let mut dirs: Vec<(String, PathBuf)> = vec![
        (". (this checkout)".into(), repo_root()),
        (
            "sibling open_oura checkout".into(),
            repo_root().parent().map(|p| p.join("open_oura")).unwrap_or_default(),
        ),
    ];
    // `net use` rows look like:  OK   Y:   \\host\share
    // (drive letters and bare UNC connections both appear).
    if let Ok(out) = std::process::Command::new("net").arg("use").output() {
        let text = String::from_utf8_lossy(&out.stdout).into_owned();
        for line in text.lines() {
            let unc = line
                .split_whitespace()
                .find(|t| t.starts_with("\\\\") && t.matches('\\').count() == 3);
            let Some(unc) = unc else { continue };
            let unc = unc.trim_end_matches(['\\']);
            dirs.push((format!("network share {unc}"), PathBuf::from(unc)));
            // The mapped drive letter for the same share, when present.
            // Note the trailing separator: "Y:" alone is a drive-relative
            // path in Windows ("Y:Oura" != "Y:\Oura").
            let drive = line
                .split_whitespace()
                .find(|t| {
                    t.len() == 2 && t.as_bytes()[1] == b':' && t.as_bytes()[0].is_ascii_alphabetic()
                })
                .map(|d| d.to_string());
            if let Some(drive) = drive {
                let label = if drive.len() == 2 {
                    format!("network share {drive}\\ ({unc})")
                } else {
                    format!("network share {unc}")
                };
                dirs.push((label, PathBuf::from(format!("{drive}\\"))));
            }
        }
    }
    for (label, dir) in dirs {
        let Ok(rd) = std::fs::read_dir(&dir) else { continue };
        let network = label.starts_with("network share");
        for entry in rd.flatten() {
            let p = entry.path();
            let is_oura = p
                .file_name()
                .map(|n| n.eq_ignore_ascii_case("oura.db"))
                .unwrap_or(false);
            if p.extension().and_then(|e| e.to_str()) == Some("db") && (!network || is_oura) {
                found.push((label.clone(), p.display().to_string()));
            } else if network && p.is_dir() {
                // Share roots usually hold subfolders (`Oura/oura.db`).
                // Network scans offer only `oura.db` — a share root is full
                // of unrelated .db files (Thumbs.db, app caches).
                if let Ok(rd2) = std::fs::read_dir(&p) {
                    for e2 in rd2.flatten() {
                        let p2 = e2.path();
                        if p2
                            .file_name()
                            .map(|n| n.eq_ignore_ascii_case("oura.db"))
                            .unwrap_or(false)
                        {
                            found.push((label.clone(), p2.display().to_string()));
                        }
                    }
                }
            }
        }
    }
    found.sort_by(|a, b| a.1.cmp(&b.1));
    found.dedup_by(|a, b| a.1 == b.1);
    found
}

/// Resolve the effective database path for a command. `explicit` is the raw
/// `--db` value when the user passed one (clap's env/default plumbing is
/// deliberately bypassed so the settings file can participate).
pub fn resolve_db(explicit: Option<&Path>) -> PathBuf {
    if let Some(p) = explicit {
        return p.to_path_buf();
    }
    if let Some(v) = std::env::var_os("OURA_DB_FILE") {
        let p = PathBuf::from(v);
        if !p.as_os_str().is_empty() {
            return p;
        }
    }
    if let Some(saved) = read_settings().db_path {
        let p = PathBuf::from(&saved);
        if !p.as_os_str().is_empty() {
            return p;
        }
    }
    let cwd = std::env::current_dir().unwrap_or_else(|_| PathBuf::from("."));
    let candidates = [cwd.join("oura.db"), cwd.join("../open_oura/oura.db")];
    for c in candidates {
        if c.exists() {
            return c;
        }
    }
    // Same behavior as the old hard default: let the caller create/open it.
    PathBuf::from("oura.db")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn settings_round_trip_and_priority_chain() {
        let dir = std::env::temp_dir().join(format!("oura-settings-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let db_in_share = dir.join("share").join("oura.db");
        std::fs::create_dir_all(db_in_share.parent().unwrap()).unwrap();
        std::fs::write(&db_in_share, b"x").unwrap();

        // A saved setting resolves when there is no flag and no env override.
        let saved = DbSettings {
            db_path: Some(db_in_share.display().to_string()),
            ..Default::default()
        };
        let text = serde_json::to_string(&saved).unwrap();
        let parsed: DbSettings = serde_json::from_str(&text).unwrap();
        assert_eq!(parsed.db_path.as_deref(), Some(db_in_share.to_str().unwrap()));

        // An explicit path always wins over the saved one.
        let other = dir.join("other.db");
        assert_eq!(resolve_db(Some(&other)), other);

        std::fs::remove_dir_all(&dir).ok();
    }
}
