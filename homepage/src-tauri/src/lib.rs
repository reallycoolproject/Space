use serde::Serialize;

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SpaceRoomDto {
    pub space_id: String,
    pub channel_id: String,
    pub thread_id: Option<String>,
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

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            canonical_dm_room_id,
            parse_space_room_id,
            normalize_recovery_key,
            is_valid_encrypted_envelope,
        ])
        .run(tauri::generate_context!())
        .expect("error while running Space Tauri application");
}
