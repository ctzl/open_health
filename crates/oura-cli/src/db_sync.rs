//! The desktop side of the shared-database contract (docs/clients.md).
//!
//! The LAN share holds the AUTHORITATIVE copy; the desktop works on a local
//! mirror — never SQLite over SMB (WAL relies on mmap'd sidecars that network
//! filesystems do not handle reliably). Same protocol as the phone's
//! `store/SmbDb.kt`, deliberately identical in shape and naming:
//!
//!   pull  — at dashboard start (before the database is opened) download the
//!           share's database and work on that local copy;
//!   push  — after a SUCCESSFUL ring sync, upload a consistent snapshot made
//!           with the same `VACUUM INTO` the shared core's `backup_database`
//!           performs for the phone (a raw copy of a live WAL database would
//!           not be consistent), replacing the share's copy atomically via a
//!           `.upload` temp name + rename.
//!
//! Conflict rule: the server wins. A push whose remote fingerprint
//! (`size:mtime_epoch_s`, the same string format the phone stores) moved
//! since our last pull/known state is refused — losing local ring data is
//! recoverable by the next sync; trampling another client's published work is
//! not.
//!
//! SMB access uses the Windows redirector (`net use \\host\share /user:...`)
//! rather than an SMB library: the desktop is the Windows side of this
//! contract, credentials stay with the OS (credential manager / mapped drive)
//! when the user leaves the user/password fields empty, and file IO stays
//! plain `std::fs`. Nothing secret is ever logged.

use serde::{Deserialize, Serialize};
use std::path::Path;
use std::path::PathBuf;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct SmbSettings {
    #[serde(default)]
    pub enabled: bool,
    /// Server name or IP, e.g. "192.0.2.10" (a documentation-range example).
    #[serde(default)]
    pub host: String,
    /// Share name, e.g. "share".
    #[serde(default)]
    pub share: String,
    /// Database path INSIDE the share, e.g. "Oura/oura.db" — the same field
    /// the phone's settings page asks for.
    #[serde(default)]
    pub file: String,
    /// Empty means: use whatever session Windows already has (mapped drive,
    /// cached credentials, or guest).
    #[serde(default)]
    pub user: String,
    /// Plaintext in the gitignored settings file; never returned by any GET,
    /// never logged.
    #[serde(default)]
    pub password: String,
}

/// Mirrors SmbDb.config(): disabled unless enabled with the three structural
/// fields filled in.
pub fn configured(s: &SmbSettings) -> bool {
    s.enabled
        && !s.host.trim().is_empty()
        && !s.share.trim().is_empty()
        && !s.file.trim().is_empty()
}

/// UNC path of the authoritative file: \\host\share\file.
pub fn remote_file(s: &SmbSettings) -> PathBuf {
    let file = s
        .file
        .trim()
        .replace(['/', '\\'], std::path::MAIN_SEPARATOR_STR)
        .trim_start_matches(std::path::MAIN_SEPARATOR)
        .to_string();
    let mut p = PathBuf::from(format!("\\\\{}\\{}", s.host.trim(), s.share.trim()));
    p.push(file);
    p
}

/// The share-change fingerprint: "(end-of-file size, last-write epoch
/// seconds)" — the exact string the phone stores as its server fp.
pub fn fingerprint(path: &Path) -> Option<String> {
    let md = std::fs::metadata(path).ok()?;
    if !md.is_file() {
        return None;
    }
    let secs = md
        .modified()
        .ok()
        .and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok())
        .map(|d| d.as_secs())
        .unwrap_or(0);
    Some(format!("{}:{}", md.len(), secs))
}

pub enum Outcome {
    Skipped(String),
    Pulled(u64),
    Pushed(u64),
    Conflict(String),
    Failed(String),
}

impl Outcome {
    pub fn label(&self) -> &'static str {
        match self {
            Outcome::Skipped(_) => "skipped",
            Outcome::Pulled(_) | Outcome::Pushed(_) => "ok",
            Outcome::Conflict(_) => "refused",
            Outcome::Failed(_) => "failed",
        }
    }
    pub fn detail(&self) -> String {
        match self {
            Outcome::Skipped(w) => w.clone(),
            Outcome::Pulled(b) => format!("pulled {} KiB", b / 1024),
            Outcome::Pushed(b) => format!("pushed {} KiB", b / 1024),
            Outcome::Conflict(w) => w.clone(),
            Outcome::Failed(e) => e.clone(),
        }
    }
}

/// Connect the share under explicit credentials if the user filled them in.
/// An empty user is not an error: it means "use the session Windows already
/// has", verified implicitly by touching the share. Returns an actionable
/// message on failure.
pub fn ensure_session(s: &SmbSettings) -> Result<(), String> {
    let unc = format!("\\\\{}\\{}", s.host.trim(), s.share.trim());
    if s.user.trim().is_empty() {
        return match std::fs::read_dir(&unc) {
            Ok(_) => Ok(()),
            Err(e) => Err(format!("cannot reach {unc}: {e}")),
        };
    }
    let run = |args: Vec<&str>| -> (i32, String) {
        match std::process::Command::new("net").args(&args).output() {
            Ok(out) => {
                let mut text = String::from_utf8_lossy(&out.stdout).into_owned();
                text.push_str(&String::from_utf8_lossy(&out.stderr));
                (out.status.code().unwrap_or(-1), text)
            }
            Err(e) => (-1, e.to_string()),
        }
    };
    // Password never enters the returned strings from `net use` — it echoes
    // only the command form, which we do not print back verbatim on success.
    let (code, text) = run(vec!["use", &unc, &format!("/user:{}", s.user.trim()), &s.password]);
    if code == 0 {
        return Ok(());
    }
    // 1219 = that server is already connected under DIFFERENT credentials
    // (possibly the user's own mapped drive). Never delete it behind their
    // back; make them reconcile deliberately instead.
    if text.contains("1219") {
        return Err(format!(
            "{unc} is already connected with different credentials; \
             drop the old connection (net use) or match these settings"
        ));
    }
    Err(format!("could not connect {unc}: {}", text.trim()))
}

pub fn pull(s: &SmbSettings, local: &Path, stored_fp: Option<&str>) -> (Outcome, Option<String>) {
    pull_file(&remote_file(s), local, stored_fp)
}

/// The real pull, paths explicit so it is testable without a redirector.
/// Replacing a local file the running server has open is safe on Windows
/// (SQLite opens with delete-share); the server picks the new file up at its
/// next start — same as a path change.
pub fn pull_file(remote: &Path, local: &Path, stored_fp: Option<&str>) -> (Outcome, Option<String>) {
    let fp = match fingerprint(remote) {
        Some(f) => f,
        None => return (Outcome::Failed(format!("no database on the share at {}", remote.display())), None),
    };
    if stored_fp.as_deref() == Some(fp.as_str()) && local.exists() {
        return (Outcome::Skipped("up to date".into()), Some(fp));
    }
    let tmp = local.with_file_name(format!(
        "{}.smb-tmp",
        local.file_name().unwrap_or_default().to_string_lossy()
    ));
    if let Some(dir) = local.parent() {
        let _ = std::fs::create_dir_all(dir);
    }
    let copied = match std::fs::copy(remote, &tmp) {
        Ok(n) => n,
        Err(e) => return (Outcome::Failed(format!("download failed: {e}")), None),
    };
    let expected = fp.split(':').next().and_then(|n| n.parse().ok()).unwrap_or(0u64);
    if copied != expected {
        let _ = std::fs::remove_file(&tmp);
        return (Outcome::Failed(format!("short read: {copied} of {expected} bytes")), None);
    }
    // The sidecars belong to the file being replaced, not the fresh one
    // (same rule as the phone).
    for suffix in ["-wal", "-shm"] {
        let _ = std::fs::remove_file(PathBuf::from(format!("{}{}", local.display(), suffix)));
    }
    let _ = std::fs::remove_file(local);
    if let Err(e) = std::fs::rename(&tmp, local) {
        let _ = std::fs::remove_file(&tmp);
        return (Outcome::Failed(format!("could not install: {e}")), None);
    }
    (Outcome::Pulled(copied), Some(fp))
}

/// Same statement as the shared core's `backup_database` (oura-core), which
/// the phone calls over UniFFI: `VACUUM INTO`, not a file copy — the store
/// runs in WAL mode, so the `.db` alone can be missing the most recent
/// events; `VACUUM INTO` folds the WAL in and produces one consistent,
/// defragmented file, reading the source without modifying it.
fn snapshot_consistent(local: &Path, snap: &Path) -> Result<(), String> {
    let _ = std::fs::remove_file(snap); // VACUUM INTO refuses an existing target
    let conn = rusqlite::Connection::open_with_flags(
        local,
        rusqlite::OpenFlags::SQLITE_OPEN_READ_ONLY | rusqlite::OpenFlags::SQLITE_OPEN_URI,
    )
    .map_err(|e| format!("opening {}: {e}", local.display()))?;
    conn.execute("VACUUM INTO ?1", [snap.display().to_string()])
        .map_err(|e| format!("writing the snapshot: {e}"))?;
    Ok(())
}

pub fn push(s: &SmbSettings, local: &Path, stored_fp: Option<&str>) -> (Outcome, Option<String>) {
    push_file(&remote_file(s), local, stored_fp)
}

/// The real push, paths explicit for tests.
pub fn push_file(remote: &Path, local: &Path, stored_fp: Option<&str>) -> (Outcome, Option<String>) {
    if !local.exists() {
        return (Outcome::Skipped("no local database".into()), None);
    }
    let snap = local.with_file_name(format!(
        "{}.smb-push",
        local.file_name().unwrap_or_default().to_string_lossy()
    ));
    if let Err(e) = snapshot_consistent(local, &snap) {
        return (Outcome::Failed(format!("snapshot failed: {e}")), None);
    }
    if let (Some(remote_fp), Some(stored)) = (fingerprint(remote), stored_fp) {
        if remote_fp != stored {
            let _ = std::fs::remove_file(&snap);
            return (
                Outcome::Conflict("the share changed since the last pull; pull first".into()),
                None,
            );
        }
    }
    let upload = PathBuf::from(format!("{}.upload", remote.display()));
    let uploaded = match std::fs::copy(&snap, &upload) {
        Ok(n) => n,
        Err(e) => {
            let _ = std::fs::remove_file(&snap);
            return (Outcome::Failed(format!("upload failed: {e}")), None);
        }
    };
    // std::fs::rename on Windows replaces an existing target (MoveFileEx
    // REPLACE_EXISTING): the other client never sees a half-written file.
    if let Err(e) = std::fs::rename(&upload, remote) {
        let _ = std::fs::remove_file(&snap);
        let _ = std::fs::remove_file(&upload);
        return (Outcome::Failed(format!("rename into place failed: {e}")), None);
    }
    let _ = std::fs::remove_file(&snap);
    let new_fp = fingerprint(remote);
    (Outcome::Pushed(uploaded), new_fp)
}

/// Best-effort publish after `oura sync` — never fails the sync itself, and
/// prints one line so the CLI user sees what happened to the share.
pub fn publish_after_cli_sync(local: &Path) {
    let mut settings = crate::db_settings::read_settings();
    if !configured(&settings.smb) {
        return;
    }
    if let Err(e) = ensure_session(&settings.smb) {
        eprintln!("db push: share unreachable: {e}");
        return;
    }
    let (outcome, new_fp) = push(&settings.smb, local, settings.server_fp.as_deref());
    eprintln!("db push: {} — {}", outcome.label(), outcome.detail());
    if let Some(fp) = new_fp {
        settings.server_fp = Some(fp);
        let _ = crate::db_settings::write_settings(&settings);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tmpdir(tag: &str) -> PathBuf {
        let d = std::env::temp_dir().join(format!(
            "oura-dbsync-{tag}-{}",
            std::process::id()
        ));
        std::fs::create_dir_all(&d).unwrap();
        d
    }

    #[test]
    fn fingerprint_format_is_size_colon_mtime() {
        let d = tmpdir("fp");
        let f = d.join("x.db");
        std::fs::write(&f, b"1234").unwrap();
        let fp = fingerprint(&f).unwrap();
        assert!(fp.starts_with("4:"), "unexpected fp {fp}");
        assert_eq!(fingerprint(&d.join("nope.db")), None);
        std::fs::remove_dir_all(&d).ok();
    }

    #[test]
    fn configured_requires_the_structural_fields() {
        let mut s = SmbSettings {
            enabled: true,
            host: "h".into(),
            share: "s".into(),
            file: "Oura/oura.db".into(),
            ..Default::default()
        };
        assert!(configured(&s));
        s.file = " ".into();
        assert!(!configured(&s));
        s.file = "Oura/oura.db".into();
        s.enabled = false;
        assert!(!configured(&s));
    }

    #[test]
    fn remote_file_builds_a_unc_path() {
        let s = SmbSettings {
            host: "10.0.0.5".into(),
            share: "share".into(),
            file: "/Oura/oura.db".into(),
            ..Default::default()
        };
        let p = remote_file(&s);
        let got = p.to_string_lossy().replace('/', "\\");
        assert_eq!(got, "\\\\10.0.0.5\\share\\Oura\\oura.db");
    }

    #[test]
    fn pull_installs_over_local_and_skips_when_current() {
        let d = tmpdir("pull");
        let remote = d.join("share.db");
        std::fs::write(&remote, b"authoritative").unwrap();
        let local = d.join("local.db");
        std::fs::write(&local, b"stale").unwrap();
        std::fs::write(format!("{}-wal", local.display()), b"junk").unwrap();

        let (out, fp) = pull_file(&remote, &local, None);
        assert!(matches!(out, Outcome::Pulled(n) if n == 13), "got {}", out.detail());
        assert_eq!(std::fs::read(&local).unwrap(), b"authoritative");
        assert!(!Path::new(&format!("{}-wal", local.display())).exists());
        let fp = fp.unwrap();
        let (out2, _) = pull_file(&remote, &local, Some(&fp));
        assert!(matches!(out2, Outcome::Skipped(_)));
        std::fs::remove_dir_all(&d).ok();
    }

    #[test]
    fn push_refuses_when_the_remote_moved() {
        let d = tmpdir("conflict");
        let remote = d.join("remote.db");
        std::fs::write(&remote, b"someone else published this").unwrap();
        let local = d.join("local.db");
        make_sqlite_db(&local);
        let (out, _) = push_file(&remote, &local, Some("0:0"));
        assert!(matches!(out, Outcome::Conflict(_)), "expected Conflict, got {:?}", out.detail());
        // The remote was not trampled.
        assert_eq!(std::fs::read(&remote).unwrap(), b"someone else published this");
        std::fs::remove_dir_all(&d).ok();
    }

    #[test]
    fn push_uploads_a_consistent_snapshot_atomically() {
        let d = tmpdir("push");
        let remote = d.join("r.db");
        let local = d.join("l.db");
        make_sqlite_db(&local);
        let (out, fp) = push_file(&remote, &local, None);
        assert!(matches!(out, Outcome::Pushed(n) if n > 0), "got {}", out.detail());
        assert!(!Path::new(&format!("{}.upload", remote.display())).exists());
        let bytes = std::fs::read(&remote).unwrap();
        assert_eq!(&bytes[..15], b"SQLite format 3");
        assert!(fp.is_some());
        // Round-trip: the pushed file opens and holds the data.
        let conn = rusqlite::Connection::open(&remote).unwrap();
        let n: i64 = conn.query_row("SELECT count(*) FROM t", [], |r| r.get(0)).unwrap();
        assert_eq!(n, 2);
        std::fs::remove_dir_all(&d).ok();
    }

    fn make_sqlite_db(path: &Path) {
        let conn = rusqlite::Connection::open(path).unwrap();
        conn.execute("CREATE TABLE t (a INTEGER)", []).unwrap();
        conn.execute("INSERT INTO t VALUES (1), (2)", []).unwrap();
    }
}
