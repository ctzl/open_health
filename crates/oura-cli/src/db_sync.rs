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
use sha2::{Digest, Sha256};
use std::io::{Read, Seek, SeekFrom, Write};
use std::path::Path;
use std::path::PathBuf;

// ---------------------------------------------------------------------------
// Incremental mirror: a chunk manifest beside the shared database.
//
// Whenever a client replaces the share's database, it best-effort publishes
// `<file>.sync.json`: one SHA-256 per fixed 64 KiB-aligned block, plus the
// file fingerprint it describes. A puller that holds a valid local manifest
// for its current copy fetches only the blocks whose hash differs (ranged
// reads) and reuses its own unchanged blocks. Everything here is strictly an
// optimization: any missing/stale/inconsistent manifest falls back to the
// full copy, and the byte-level result is identical either way.
//
// 64 KiB blocks are page-aligned for the usual 4 KiB SQLite page size, so an
// append-mostly workload changes only its own tail; VACUUM output of an
// already-compact database is stable enough that a re-publish diffs clean.
// The JSON format (field names, lowercase hex digests) is mirrored by the
// phone's SmbDb.kt — the shared fixture test pins the two implementations.

pub const SYNC_CHUNK: u64 = 65_536;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct SyncManifest {
    pub v: u32,
    pub algo: String,
    pub chunk: u64,
    pub fp: String,
    pub size: u64,
    pub hashes: Vec<String>,
}

/// `<db>.sync.json` beside the database — used for the share copy AND the
/// local mirror (the local one records what OUR copy is, keyed to its fp).
pub fn sync_manifest_path(db: &Path) -> PathBuf {
    PathBuf::from(format!("{}.sync.json", db.display()))
}

fn expected_blocks(size: u64) -> usize {
    ((size + SYNC_CHUNK - 1) / SYNC_CHUNK) as usize
}

/// Stream the file, SHA-256 per 64 KiB-aligned block. `fp` must be the
/// fingerprint of the SAME bytes just hashed (callers stat around the write).
pub fn compute_manifest(path: &Path) -> Option<SyncManifest> {
    let md = std::fs::metadata(path).ok()?;
    if !md.is_file() {
        return None;
    }
    let size = md.len();
    let mut file = std::fs::File::open(path).ok()?;
    let mut buf = vec![0u8; SYNC_CHUNK as usize];
    let mut hashes = Vec::with_capacity(expected_blocks(size));
    let mut pos = 0u64;
    while pos < size {
        let want = std::cmp::min(SYNC_CHUNK, size - pos) as usize;
        let mut got = 0usize;
        while got < want {
            match file.read(&mut buf[got..want]) {
                Ok(0) => break,
                Ok(n) => got += n,
                Err(_) => return None,
            }
        }
        if got != want {
            return None; // file shrank mid-read: treat as no manifest
        }
        let mut h = Sha256::new();
        h.update(&buf[..want]);
        hashes.push(hex(&h.finalize()));
        pos += want as u64;
    }
    Some(SyncManifest {
        v: 1,
        algo: "sha2-256".into(),
        chunk: SYNC_CHUNK,
        fp: fingerprint(path)?,
        size,
        hashes,
    })
}

fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

/// Load and validate; None on ANY inconsistency (version drift, block-count
/// mismatch, missing file) — callers then fall back to a full copy.
pub fn load_manifest(path: &Path) -> Option<SyncManifest> {
    let text = std::fs::read_to_string(path).ok()?;
    let m: SyncManifest = serde_json::from_str(&text).ok()?;
    if m.v != 1 || m.algo != "sha2-256" || m.chunk != SYNC_CHUNK {
        return None;
    }
    if m.hashes.len() != expected_blocks(m.size) {
        return None;
    }
    Some(m)
}

fn save_manifest(path: &Path, m: &SyncManifest) {
    if let Ok(text) = serde_json::to_string(m) {
        let _ = std::fs::write(path, text);
    }
}

/// Ranges (offset,len) that NEW changed against OLD — differing blocks plus
/// any size growth, merged across adjacent blocks.
pub fn delta_plan(old: &SyncManifest, new: &SyncManifest) -> Vec<(u64, u64)> {
    let mut out: Vec<(u64, u64)> = Vec::new();
    for i in 0..new.hashes.len() {
        let changed = i >= old.hashes.len() || old.hashes[i] != new.hashes[i];
        if !changed {
            continue;
        }
        let start = (i as u64) * SYNC_CHUNK;
        let len = std::cmp::min(SYNC_CHUNK, new.size - start);
        match out.last_mut() {
            Some(last) if last.0 + last.1 == start => last.1 += len,
            _ => out.push((start, len)),
        }
    }
    out
}

/// Materialize NEW's bytes into `tmp` from the remote file (ranged reads) and
/// the existing local copy (unchanged ranges). Returns bytes actually read
/// over the wire from `remote`. Any error aborts; the caller retries full.
fn apply_delta(
    remote: &Path,
    local: &Path,
    tmp: &Path,
    plan: &[(u64, u64)],
    new_size: u64,
) -> std::io::Result<u64> {
    let mut rem = std::fs::File::open(remote)?;
    let mut loc = match std::fs::File::open(local) {
        Ok(f) => Some(f),
        Err(_) => None, // no base to reuse: every range reads from remote
    };
    let mut out = std::fs::File::create(tmp)?;
    let mut wire = 0u64;
    let mut cursor = 0u64;
    let copy_slice = |src: &mut std::fs::File, from: u64, len: u64, out: &mut std::fs::File| {
        src.seek(SeekFrom::Start(from))?;
        let mut buf = vec![0u8; 64 * 1024];
        let mut left = len;
        while left > 0 {
            let want = std::cmp::min(buf.len() as u64, left) as usize;
            let mut got = 0usize;
            while got < want {
                let n = src.read(&mut buf[got..want])?;
                if n == 0 {
                    return Err(std::io::Error::from(std::io::ErrorKind::UnexpectedEof));
                }
                got += n;
            }
            out.write_all(&buf[..want])?;
            left -= want as u64;
        }
        Ok::<(), std::io::Error>(())
    };
    for &(start, len) in plan {
        if start > cursor {
            // unchanged stretch: reuse our own bytes, no network read
            if let Some(loc) = loc.as_mut() {
                copy_slice(loc, cursor, start - cursor, &mut out)?;
            } else {
                copy_slice(&mut rem, cursor, start - cursor, &mut out)?;
                wire += start - cursor;
            }
        }
        copy_slice(&mut rem, start, len, &mut out)?;
        wire += len;
        cursor = start + len;
    }
    if cursor < new_size {
        if let Some(loc) = loc.as_mut() {
            copy_slice(loc, cursor, new_size - cursor, &mut out)?;
        } else {
            copy_slice(&mut rem, cursor, new_size - cursor, &mut out)?;
            wire += new_size - cursor;
        }
    }
    Ok(wire)
}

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
    Pulled { bytes: u64, wire: u64, delta: bool },
    Pushed(u64),
    Conflict(String),
    Failed(String),
}

impl Outcome {
    pub fn label(&self) -> &'static str {
        match self {
            Outcome::Skipped(_) => "skipped",
            Outcome::Pulled { .. } | Outcome::Pushed(_) => "ok",
            Outcome::Conflict(_) => "refused",
            Outcome::Failed(_) => "failed",
        }
    }
    pub fn detail(&self) -> String {
        match self {
            Outcome::Skipped(w) => w.clone(),
            Outcome::Pulled { bytes, wire, delta: true } => format!(
                "pulled {} KiB ({} KiB delta, file {} KiB)",
                wire / 1024,
                wire / 1024,
                bytes / 1024
            ),
            Outcome::Pulled { bytes, delta: false, .. } => format!("pulled {} KiB", bytes / 1024),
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
    let expected = fp.split(':').next().and_then(|n| n.parse().ok()).unwrap_or(0u64);

    // --- incremental attempt: both manifests must be valid, and each must
    // describe the CURRENT bytes of its own file. Anything off → full copy.
    let remote_manifest = load_manifest(&sync_manifest_path(remote))
        .filter(|rm| rm.fp == fp && rm.size == expected);
    let mut installed_via_delta: Option<(u64, SyncManifest)> = None; // wire bytes
    if let Some(rm) = remote_manifest.as_ref() {
        let local_fp = fingerprint(local);
        let base_ok = load_manifest(&sync_manifest_path(local))
            .filter(|lm| local_fp.as_deref() == Some(lm.fp.as_str())) // describes our current copy
            .and_then(|lm| {
                let plan = delta_plan(&lm, rm);
                match apply_delta(remote, local, &tmp, &plan, rm.size) {
                    Ok(wire) if file_size(&tmp) == Some(rm.size) => Some((wire, rm.clone())),
                    _ => {
                        let _ = std::fs::remove_file(&tmp);
                        None
                    }
                }
            });
        installed_via_delta = base_ok;
    }
    let (wire, delta) = match &installed_via_delta {
        Some((w, _)) => (*w, true),
        None => {
            let copied = match std::fs::copy(remote, &tmp) {
                Ok(n) => n,
                Err(e) => return (Outcome::Failed(format!("download failed: {e}")), None),
            };
            if copied != expected {
                let _ = std::fs::remove_file(&tmp);
                return (Outcome::Failed(format!("short read: {copied} of {expected} bytes")), None);
            }
            (copied, false)
        }
    };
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
    // Remember what our local copy IS, so the next pull can diff against it.
    // The manifest's fp field always fingerprints ITS OWN file, so re-stamp
    // it with the local file's fp after install.
    match installed_via_delta {
        Some((_, mut rm)) => {
            rm.fp = fingerprint(local).unwrap_or_default();
            save_manifest(&sync_manifest_path(local), &rm);
        }
        None => {
            if let Some(m) = compute_manifest(local) {
                save_manifest(&sync_manifest_path(local), &m);
            }
        }
    }
    (Outcome::Pulled { bytes: expected, wire, delta }, Some(fp))
}

fn file_size(p: &Path) -> Option<u64> {
    std::fs::metadata(p).ok().map(|m| m.len())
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
    // Publish the manifest of the NEW authoritative bytes best-effort: the
    // snapshot we just renamed IS the share's content, so hash it locally
    // and upload the small JSON; readers diff against it. Absent/late
    // manifests only cost the next pull a full copy, never correctness.
    if let Some(mut m) = compute_manifest(&snap) {
        m.fp = fingerprint(remote).unwrap_or_default();
        save_manifest(&sync_manifest_path(remote), &m);
    }
    let _ = std::fs::remove_file(&snap);
    let new_fp = fingerprint(remote);
    (Outcome::Pushed(uploaded), new_fp)
}

/// Best-effort publish after `oura sync` — never fails the sync itself, and
/// prints one line so the CLI user sees what happened to the share. Returns
/// true when the push was REFUSED (another client published mid-sync), so the
/// caller can re-pull and resume instead of leaving fresh ring data stranded
/// locally until some later start.
pub fn publish_after_cli_sync(local: &Path) -> bool {
    let mut settings = crate::db_settings::read_settings();
    if !configured(&settings.smb) {
        return false;
    }
    if let Err(e) = ensure_session(&settings.smb) {
        eprintln!("db push: share unreachable: {e}");
        return false;
    }
    let (outcome, new_fp) = push(&settings.smb, local, settings.server_fp.as_deref());
    eprintln!("db push: {} — {}", outcome.label(), outcome.detail());
    if let Some(fp) = new_fp {
        settings.server_fp = Some(fp);
        let _ = crate::db_settings::write_settings(&settings);
    }
    matches!(outcome, Outcome::Conflict(_))
}

/// Re-pull the share into the local mirror (the recovery half of a refused
/// push). The sync cursor travels inside the pulled file, so a subsequent
/// `sync` resumes exactly where the authoritative lineage ended.
pub fn repull_after_refusal(local: &Path) {
    let mut settings = crate::db_settings::read_settings();
    if !configured(&settings.smb) {
        return;
    }
    if let Err(e) = ensure_session(&settings.smb) {
        eprintln!("db pull: share unreachable: {e}");
        return;
    }
    let (outcome, new_fp) = pull(&settings.smb, local, settings.server_fp.as_deref());
    eprintln!("db pull: {} — {}", outcome.label(), outcome.detail());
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
        assert!(matches!(out, Outcome::Pulled { bytes: 13, .. }), "got {}", out.detail());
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

    #[test]
    fn delta_pull_fetches_only_changed_blocks() {
        let d = tmpdir("delta");
        let remote = d.join("share.db");
        let local = d.join("local.db");
        let block = |b: u8| vec![b; SYNC_CHUNK as usize];
        std::fs::write(&remote, [block(b'a'), block(b'b'), block(b'c')].concat()).unwrap();

        // First pull: no manifests exist yet → full copy, and the local
        // manifest + share manifest are established for the next round.
        let (out, fp1) = pull_file(&remote, &local, None);
        assert!(matches!(out, Outcome::Pulled { delta: false, .. }), "{}", out.detail());
        // Simulate the writer publishing its manifest (push does this):
        let mut m = compute_manifest(&remote).unwrap();
        save_manifest(&sync_manifest_path(&remote), &m);

        // The share gains one block and rewrites its first; publish again.
        std::fs::write(&remote, [block(b'A'), block(b'b'), block(b'c'), block(b'd')].concat())
            .unwrap();
        m = compute_manifest(&remote).unwrap();
        save_manifest(&sync_manifest_path(&remote), &m);

        let (out, _fp2) = pull_file(&remote, &local, Some(fp1.as_deref().unwrap()));
        let four = 4 * SYNC_CHUNK;
        match out {
            Outcome::Pulled { bytes, wire, delta: true } => {
                assert_eq!(bytes, four);
                // Only the rewritten first block + the appended one cross the
                // wire; the untouched middle blocks are reused locally.
                assert_eq!(wire, 2 * SYNC_CHUNK, "delta moved {wire} bytes");
            }
            other => panic!("expected a delta Pulled, got {}", other.detail()),
        }
        assert_eq!(std::fs::read(&remote).unwrap(), std::fs::read(&local).unwrap());

        // Stale remote manifest (fp no longer matches) → full copy, same bytes.
        std::fs::write(&remote, [block(b'z')].concat()).unwrap(); // no re-publish
        let local_manifest = sync_manifest_path(&local);
        let (out, _) = pull_file(&remote, &local, Some("stale".into()));
        assert!(matches!(out, Outcome::Pulled { delta: false, .. }), "{}", out.detail());
        assert_eq!(std::fs::read(&remote).unwrap(), std::fs::read(&local).unwrap());
        let _ = std::fs::remove_file(&local_manifest);
        std::fs::remove_dir_all(&d).ok();
    }

    #[test]
    fn manifest_validation_refuses_inconsistent_files() {
        let d = tmpdir("manifest");
        let f = d.join("m.db");
        std::fs::write(&f, vec![7u8; (SYNC_CHUNK + 5) as usize]).unwrap();
        let m = compute_manifest(&f).unwrap();
        assert_eq!(m.hashes.len(), 2, "partial tail block must be counted");
        assert_eq!(m.size, SYNC_CHUNK + 5);
        save_manifest(&sync_manifest_path(&f), &m);
        assert_eq!(load_manifest(&sync_manifest_path(&f)).unwrap(), m);
        // Hand-corrupted hash list → rejected.
        let mut bad = m.clone();
        bad.hashes.pop();
        save_manifest(&sync_manifest_path(&f), &bad);
        assert!(load_manifest(&sync_manifest_path(&f)).is_none());
        // Fixture pinning the cross-language format: the SHA-256 of a 64 KiB
        // block of zeros must equal this exact lowercase-hex string (the phone
        // test asserts the same constant).
        let z = d.join("z.db");
        std::fs::write(&z, vec![0u8; SYNC_CHUNK as usize]).unwrap();
        let zm = compute_manifest(&z).unwrap();
        assert_eq!(
            zm.hashes[0],
            "de2f256064a0af797747c2b97505dc0b9f3df0de4f489eac731c23ae9ca9cc31"
        );
        std::fs::remove_dir_all(&d).ok();
    }

    fn make_sqlite_db(path: &Path) {
        let conn = rusqlite::Connection::open(path).unwrap();
        conn.execute("CREATE TABLE t (a INTEGER)", []).unwrap();
        conn.execute("INSERT INTO t VALUES (1), (2)", []).unwrap();
    }
}
