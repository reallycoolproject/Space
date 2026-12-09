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
}
