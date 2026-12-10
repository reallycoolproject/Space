use serde::Serialize;

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SpaceRoomDto {
    pub space_id: String,
    pub channel_id: String,
    pub thread_id: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct BackendProbeDto {
    pub ok: bool,
    pub url: String,
    pub status: u16,
    pub latency_ms: u64,
    pub tls_only: bool,
    pub message: String,
    pub error: Option<String>,
}

impl From<space_mobile_core::BackendProbeResult> for BackendProbeDto {
    fn from(value: space_mobile_core::BackendProbeResult) -> Self {
        Self {
            ok: value.ok,
            url: value.url,
            status: value.status,
            latency_ms: value.latency_ms,
            tls_only: value.tls_only,
            message: value.message,
            error: value.error,
        }
    }
}

/// Computes a canonical DM room identifier from two user IDs.
#[tauri::command]
fn canonical_dm_room_id(user_a: String, user_b: String) -> String {
    space_mobile_core::canonical_dm_room_id(&user_a, &user_b)
}

/// Parses a Space channel or thread room identifier into structured parts.
#[tauri::command]
fn parse_space_room_id(room_id: String) -> Option<SpaceRoomDto> {
    space_mobile_core::parse_space_room_id(&room_id).map(|parsed| SpaceRoomDto {
        space_id: parsed.space_id,
        channel_id: parsed.channel_id,
        thread_id: parsed.thread_id,
    })
}

/// Normalizes an E2EE recovery key, returning None when invalid.
#[tauri::command]
fn normalize_recovery_key(input: String) -> Option<String> {
    space_mobile_core::normalize_recovery_key(&input)
}

/// Validates whether a payload matches the expected E2EE message envelope.
#[tauri::command]
fn is_valid_encrypted_envelope(payload: String) -> bool {
    space_mobile_core::is_valid_encrypted_envelope(&payload)
}

/// Probes a Space backend server over native TCP/HTTP from Rust.
#[tauri::command]
async fn probe_backend_health(base_url: String) -> Result<BackendProbeDto, String> {
    tauri::async_runtime::spawn_blocking(move || {
        BackendProbeDto::from(space_mobile_core::probe_backend_health(&base_url, 2200))
    })
    .await
    .map_err(|e| e.to_string())
}

/// Scans candidate URLs and the phone's Wi-Fi `/24` subnet for a live Space backend.
#[tauri::command]
async fn discover_lan_space_servers(candidates: Option<Vec<String>>) -> Result<Vec<BackendProbeDto>, String> {
    tauri::async_runtime::spawn_blocking(move || {
        let defaults = candidates.unwrap_or_else(|| {
            vec![
                "http://192.168.1.8:3000".to_string(),
                "http://192.168.1.7:3000".to_string(),
                "http://127.0.0.1:3000".to_string(),
                "http://10.0.2.2:3000".to_string(),
            ]
        });
        space_mobile_core::discover_lan_space_servers(&defaults, 3000)
            .into_iter()
            .map(BackendProbeDto::from)
            .collect()
    })
    .await
    .map_err(|e| e.to_string())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            canonical_dm_room_id,
            parse_space_room_id,
            normalize_recovery_key,
            is_valid_encrypted_envelope,
            probe_backend_health,
            discover_lan_space_servers,
        ])
        .run(tauri::generate_context!())
        .expect("error while running Space Mobile application");
}
