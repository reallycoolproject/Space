//! Core Rust utilities for the Space Android mobile app.
//! Designed to compile cleanly both as a native Android `.so` (`cargo-ndk` / Tauri v2)
//! and on host machines without Android NDK installed.

/// Builds a canonical 1-on-1 DM room identifier matching the Space backend (`[idA, idB].sort().join('_')`).
pub fn canonical_dm_room_id(user_a: &str, user_b: &str) -> String {
    let a = user_a.trim();
    let b = user_b.trim();
    if a <= b {
        format!("{a}_{b}")
    } else {
        format!("{b}_{a}")
    }
}

/// Parsed Space channel / thread room identifier (`space:<spaceId>:<channelId>[:<threadId>]`).
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ParsedSpaceRoom {
    pub space_id: String,
    pub channel_id: String,
    pub thread_id: Option<String>,
}

/// Parses `space:<spaceId>:<channelId>[:<threadId>]` safely, supporting hyphens and underscores.
pub fn parse_space_room_id(room_id: &str) -> Option<ParsedSpaceRoom> {
    if !room_id.starts_with("space:") {
        return None;
    }
    let parts: Vec<&str> = room_id.split(':').collect();
    if parts.len() < 3 || parts.len() > 4 {
        return None;
    }
    let space_id = parts[1].trim();
    let channel_id = parts[2].trim();
    let thread_id = parts.get(3).map(|s| s.trim()).filter(|s| !s.is_empty());

    let valid_seg = |s: &str| {
        !s.is_empty()
            && s.len() <= 64
            && s.chars()
                .all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_')
    };

    if !valid_seg(space_id) || !valid_seg(channel_id) {
        return None;
    }
    if let Some(tid) = thread_id {
        if !valid_seg(tid) {
            return None;
        }
    }

    Some(ParsedSpaceRoom {
        space_id: space_id.to_string(),
        channel_id: channel_id.to_string(),
        thread_id: thread_id.map(str::to_string),
    })
}

/// Normalizes and validates an E2EE recovery key (`XXXX-XXXX-XXXX-XXXX-XXXX-XXXX`).
pub fn normalize_recovery_key(input: &str) -> Option<String> {
    let stripped: String = input
        .chars()
        .filter(|c| c.is_ascii_alphanumeric())
        .map(|c| c.to_ascii_uppercase())
        .collect();
    if stripped.len() < 16 || stripped.len() > 64 {
        return None;
    }
    let groups: Vec<String> = stripped
        .as_bytes()
        .chunks(4)
        .map(|chunk| std::str::from_utf8(chunk).unwrap_or_default().to_string())
        .collect();
    Some(groups.join("-"))
}

use std::io::{Read, Write};
use std::net::{IpAddr, Ipv4Addr, SocketAddr, TcpStream, ToSocketAddrs, UdpSocket};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};

/// Result of probing a Space backend server over TCP/HTTP.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct BackendProbeResult {
    pub ok: bool,
    pub url: String,
    pub status: u16,
    pub latency_ms: u64,
    pub tls_only: bool,
    pub message: String,
    pub error: Option<String>,
}

/// Parses a `http://` or `https://` base URL into `(scheme, host, port)`.
pub fn parse_url_host_port(base_url: &str) -> Option<(String, String, u16)> {
    let trimmed = base_url.trim().trim_end_matches('/');
    let (scheme, rest) = if let Some(after) = trimmed.strip_prefix("http://") {
        ("http".to_string(), after)
    } else if let Some(after) = trimmed.strip_prefix("https://") {
        ("https".to_string(), after)
    } else {
        return None;
    };

    let authority = rest.split('/').next()?.trim();
    if authority.is_empty() {
        return None;
    }

    let default_port = if scheme == "https" { 443 } else { 80 };
    if let Some((host_part, port_part)) = authority.rsplit_once(':') {
        if !host_part.is_empty() && !host_part.contains(']') && !port_part.is_empty() {
            if let Ok(port) = port_part.parse::<u16>() {
                return Some((scheme, host_part.to_string(), port));
            }
        }
    }

    let clean_host = authority.trim_start_matches('[').trim_end_matches(']');
    if clean_host.is_empty() {
        return None;
    }
    Some((scheme, clean_host.to_string(), default_port))
}

fn resolve_first_addr(host: &str, port: u16) -> Result<SocketAddr, String> {
    if let Ok(ip) = host.parse::<IpAddr>() {
        return Ok(SocketAddr::new(ip, port));
    }
    let mut addrs = (host, port)
        .to_socket_addrs()
        .map_err(|e| format!("DNS resolution failed for {host}: {e}"))?;
    addrs
        .next()
        .ok_or_else(|| format!("No IP address resolved for {host}"))
}

/// Probes a Space backend base URL (`GET /api/health`) directly from Rust.
pub fn probe_backend_health(base_url: &str, timeout_ms: u64) -> BackendProbeResult {
    let clean_url = base_url.trim().trim_end_matches('/').to_string();
    let Some((scheme, host, port)) = parse_url_host_port(&clean_url) else {
        return BackendProbeResult {
            ok: false,
            url: clean_url,
            status: 0,
            latency_ms: 0,
            tls_only: false,
            message: String::new(),
            error: Some("Invalid server URL (must start with http:// or https://)".to_string()),
        };
    };

    let timeout = Duration::from_millis(timeout_ms.max(100));
    let started = Instant::now();
    let addr = match resolve_first_addr(&host, port) {
        Ok(addr) => addr,
        Err(err) => {
            return BackendProbeResult {
                ok: false,
                url: clean_url,
                status: 0,
                latency_ms: started.elapsed().as_millis() as u64,
                tls_only: scheme == "https",
                message: String::new(),
                error: Some(err),
            };
        }
    };

    let mut stream = match TcpStream::connect_timeout(&addr, timeout) {
        Ok(s) => s,
        Err(err) => {
            return BackendProbeResult {
                ok: false,
                url: clean_url,
                status: 0,
                latency_ms: started.elapsed().as_millis() as u64,
                tls_only: scheme == "https",
                message: String::new(),
                error: Some(format!("Connection failed: {err}")),
            };
        }
    };

    if scheme == "https" {
        return BackendProbeResult {
            ok: true,
            url: clean_url,
            status: 200,
            latency_ms: started.elapsed().as_millis() as u64,
            tls_only: true,
            message: "HTTPS endpoint reachable".to_string(),
            error: None,
        };
    }

    let _ = stream.set_read_timeout(Some(timeout));
    let _ = stream.set_write_timeout(Some(timeout));

    let req = format!(
        "GET /api/health HTTP/1.1\r\nHost: {host}:{port}\r\nAccept: application/json\r\nConnection: close\r\n\r\n"
    );
    if let Err(err) = stream.write_all(req.as_bytes()) {
        return BackendProbeResult {
            ok: false,
            url: clean_url,
            status: 0,
            latency_ms: started.elapsed().as_millis() as u64,
            tls_only: false,
            message: String::new(),
            error: Some(format!("HTTP write failed: {err}")),
        };
    }

    let mut raw = String::new();
    let mut buf = [0u8; 2048];
    loop {
        match stream.read(&mut buf) {
            Ok(0) => break,
            Ok(n) => {
                raw.push_str(&String::from_utf8_lossy(&buf[..n]));
                if raw.len() >= 4096 || raw.contains('}') {
                    break;
                }
            }
            Err(_) => break,
        }
    }

    let latency_ms = started.elapsed().as_millis() as u64;
    let status = raw
        .lines()
        .next()
        .and_then(|line| line.split_whitespace().nth(1))
        .and_then(|code| code.parse::<u16>().ok())
        .unwrap_or(0);

    let body = raw
        .split_once("\r\n\r\n")
        .or_else(|| raw.split_once("\n\n"))
        .map(|(_, b)| b.trim())
        .unwrap_or("");

    let is_space_health = status == 200 && (body.contains("Space backend") || body.contains("\"ok\":true"));
    if is_space_health {
        BackendProbeResult {
            ok: true,
            url: clean_url,
            status,
            latency_ms,
            tls_only: false,
            message: "Space backend is live.".to_string(),
            error: None,
        }
    } else {
        BackendProbeResult {
            ok: false,
            url: clean_url,
            status,
            latency_ms,
            tls_only: false,
            message: body.chars().take(160).collect(),
            error: Some(if status == 0 {
                "No HTTP response from backend".to_string()
            } else {
                format!("Unexpected response status {status}")
            }),
        }
    }
}

/// Detects the active local LAN IPv4 address using a UDP route lookup (sends no packets).
pub fn detect_local_ipv4() -> Option<Ipv4Addr> {
    let socket = UdpSocket::bind("0.0.0.0:0").ok()?;
    socket.connect("1.1.1.1:80").ok()?;
    match socket.local_addr().ok()?.ip() {
        IpAddr::V4(ip) if !ip.is_loopback() => Some(ip),
        _ => None,
    }
}

/// Discovers reachable Space backend servers on known candidates and the active `/24` Wi-Fi subnet.
pub fn discover_lan_space_servers(extra_candidates: &[String], port: u16) -> Vec<BackendProbeResult> {
    let mut found: Vec<BackendProbeResult> = Vec::new();
    let mut seen_urls = std::collections::HashSet::new();

    for candidate in extra_candidates {
        let normalized = candidate.trim().trim_end_matches('/').to_string();
        if normalized.is_empty() || !seen_urls.insert(normalized.clone()) {
            continue;
        }
        let res = probe_backend_health(&normalized, 350);
        if res.ok && !res.tls_only {
            found.push(res);
        }
    }

    if !found.is_empty() {
        return found;
    }

    let Some(local_ip) = detect_local_ipv4() else {
        return found;
    };
    let [a, b, c, self_last] = local_ip.octets();
    let mut targets: Vec<String> = (1u8..=254u8)
        .filter(|last| *last != self_last)
        .map(|last| format!("http://{a}.{b}.{c}.{last}:{port}"))
        .collect();
    // Prioritize common DHCP host addresses near the start.
    targets.sort_by_key(|url| {
        if url.ends_with(&format!(".8:{port}")) || url.ends_with(&format!(".7:{port}")) {
            0
        } else {
            1
        }
    });

    let queue = Arc::new(Mutex::new(targets));
    let results = Arc::new(Mutex::new(Vec::<BackendProbeResult>::new()));
    let worker_count = 32usize;
    let mut handles = Vec::with_capacity(worker_count);

    for _ in 0..worker_count {
        let queue_ref = Arc::clone(&queue);
        let results_ref = Arc::clone(&results);
        handles.push(thread::spawn(move || loop {
            let next_url = {
                let mut guard = queue_ref.lock().unwrap();
                guard.pop()
            };
            let Some(url) = next_url else { break };
            let probe = probe_backend_health(&url, 180);
            if probe.ok {
                results_ref.lock().unwrap().push(probe);
            }
        }));
    }

    for handle in handles {
        let _ = handle.join();
    }

    let mut discovered = results.lock().unwrap().clone();
    discovered.sort_by_key(|item| item.latency_ms);
    discovered
}

/// Performs a lightweight structural check that a message payload is an encrypted envelope
/// (`e2ee:true`, `v:2`, `v:3`) or bot payload before sending over WebSocket/HTTP.
pub fn is_valid_encrypted_envelope(payload: &str) -> bool {
    let trimmed = payload.trim();
    if !trimmed.starts_with('{') || !trimmed.ends_with('}') {
        return false;
    }
    trimmed.contains("\"e2ee\":true")
        || trimmed.contains("\"e2ee\": true")
        || trimmed.contains("\"v\":2")
        || trimmed.contains("\"v\": 2")
        || trimmed.contains("\"v\":3")
        || trimmed.contains("\"v\": 3")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn dm_room_id_is_symmetric() {
        assert_eq!(
            canonical_dm_room_id("487394563821015040", "475851971417477120"),
            "475851971417477120_487394563821015040"
        );
        assert_eq!(
            canonical_dm_room_id("475851971417477120", "487394563821015040"),
            "475851971417477120_487394563821015040"
        );
    }

    #[test]
    fn parses_space_room_with_underscores_and_threads() {
        let parsed = parse_space_room_id("space:6b090f:ch_general:th_123").unwrap();
        assert_eq!(parsed.space_id, "6b090f");
        assert_eq!(parsed.channel_id, "ch_general");
        assert_eq!(parsed.thread_id.as_deref(), Some("th_123"));
        assert!(parse_space_room_id("invalid:room").is_none());
    }

    #[test]
    fn normalizes_recovery_key() {
        assert_eq!(
            normalize_recovery_key("abcd efgh-2345 6789").as_deref(),
            Some("ABCD-EFGH-2345-6789")
        );
        assert!(normalize_recovery_key("short").is_none());
    }

    #[test]
    fn validates_encrypted_envelopes() {
        assert!(is_valid_encrypted_envelope(r#"{"e2ee":true,"r":"abc","s":"def"}"#));
        assert!(is_valid_encrypted_envelope(r#"{"v":3,"iv":"x","keys":{},"data":"y"}"#));
        assert!(!is_valid_encrypted_envelope(r#"{"text":"plaintext"}"#));
    }

    #[test]
    fn parses_backend_urls_and_probes_local_http() {
        assert_eq!(
            parse_url_host_port("http://192.168.1.8:3000/"),
            Some(("http".to_string(), "192.168.1.8".to_string(), 3000))
        );
        assert_eq!(
            parse_url_host_port("https://space.example.com"),
            Some(("https".to_string(), "space.example.com".to_string(), 443))
        );
        assert!(parse_url_host_port("192.168.1.8:3000").is_none());

        let listener = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        let port = listener.local_addr().unwrap().port();
        let server_thread = std::thread::spawn(move || {
            if let Ok((mut stream, _)) = listener.accept() {
                let mut req_buf = [0u8; 512];
                let _ = stream.read(&mut req_buf);
                let body = r#"{"ok":true,"message":"Space backend is live."}"#;
                let resp = format!(
                    "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\n\r\n{}",
                    body.len(),
                    body
                );
                let _ = stream.write_all(resp.as_bytes());
            }
        });

        let res = probe_backend_health(&format!("http://127.0.0.1:{port}"), 1000);
        let _ = server_thread.join();
        assert!(res.ok);
        assert_eq!(res.status, 200);
        assert_eq!(res.message, "Space backend is live.");
    }
}
