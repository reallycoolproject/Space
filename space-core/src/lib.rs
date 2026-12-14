use std::collections::{HashMap, HashSet};
use std::io::{Read, Write};
use std::net::{IpAddr, Ipv4Addr, SocketAddr, TcpStream, ToSocketAddrs, UdpSocket};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};

use aes_gcm::aead::Aead;
use aes_gcm::{Aes256Gcm, KeyInit, Nonce};
use argon2::Argon2;
use base64::engine::general_purpose::STANDARD as BASE64;
use base64::Engine;
use once_cell::sync::Lazy;
use pbkdf2::pbkdf2_hmac;
use pkcs8::{DecodePrivateKey, EncodePrivateKey};
use rand::rngs::OsRng;
use rand::RngCore;
use rsa::{Oaep, RsaPrivateKey, RsaPublicKey};
use rusqlite::{params, Connection};
use serde::{Deserialize, Serialize};
use sha2::Sha256;
use spki::{DecodePublicKey, EncodePublicKey};

uniffi::setup_scaffolding!();

static CACHE_DB: Lazy<Mutex<Option<Connection>>> = Lazy::new(|| Mutex::new(None));

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum SpaceCryptoError {
    #[error("Invalid key material: {msg}")]
    InvalidKey { msg: String },
    #[error("Cryptographic operation failed: {msg}")]
    CryptoFailed { msg: String },
    #[error("Storage error: {msg}")]
    StorageFailed { msg: String },
    #[error("Unsupported or invalid message envelope: {msg}")]
    InvalidEnvelope { msg: String },
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct KeyPairBundle {
    pub public_key_b64: String,
    pub private_key_b64: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct EscrowedKeyBundle {
    pub public_key_b64: String,
    pub encrypted_private_key_b64: String,
    pub key_salt: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CachedMessageRow {
    pub id: String,
    pub room_id: String,
    pub sender_id: String,
    pub sender_name: String,
    pub plaintext: String,
    pub raw_content: String,
    pub timestamp_ms: i64,
    pub edited: bool,
    pub reply_to: Option<String>,
    pub reactions_json: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ParsedRoomId {
    pub space_id: String,
    pub channel_id: String,
    pub thread_id: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ProbeServerResult {
    pub ok: bool,
    pub url: String,
    pub status: u16,
    pub latency_ms: u64,
    pub tls_only: bool,
    pub message: String,
    pub error: Option<String>,
}

#[derive(Serialize, Deserialize)]
struct V2Envelope {
    v: u8,
    e2ee: bool,
    iv: String,
    key: String,
    data: String,
}

#[derive(Serialize, Deserialize)]
struct V3Envelope {
    v: u8,
    e2ee: bool,
    iv: String,
    keys: HashMap<String, String>,
    data: String,
}

#[derive(Serialize, Deserialize)]
struct DualEnvelope {
    e2ee: bool,
    #[serde(default)]
    r: Option<serde_json::Value>,
    #[serde(default)]
    s: Option<serde_json::Value>,
}

#[derive(Serialize, Deserialize)]
struct PinVaultBundle {
    v: u8,
    kdf: String,
    salt: String,
    iv: String,
    data: String,
}

fn decode_b64(input: &str) -> Result<Vec<u8>, SpaceCryptoError> {
    let clean: String = input.chars().filter(|c| !c.is_whitespace()).collect();
    BASE64
        .decode(clean.as_bytes())
        .map_err(|e| SpaceCryptoError::InvalidKey {
            msg: format!("Base64 decode failed: {e}"),
        })
}

fn parse_public_key(pub_b64_or_pem: &str) -> Result<RsaPublicKey, SpaceCryptoError> {
    let trimmed = pub_b64_or_pem.trim();
    if trimmed.contains("BEGIN PUBLIC KEY") {
        RsaPublicKey::from_public_key_pem(trimmed).map_err(|e| SpaceCryptoError::InvalidKey {
            msg: format!("Invalid SPKI PEM: {e}"),
        })
    } else {
        let der = decode_b64(trimmed)?;
        RsaPublicKey::from_public_key_der(&der).map_err(|e| SpaceCryptoError::InvalidKey {
            msg: format!("Invalid SPKI DER: {e}"),
        })
    }
}

fn parse_private_key(priv_b64: &str) -> Result<RsaPrivateKey, SpaceCryptoError> {
    let der = decode_b64(priv_b64.trim().trim_start_matches("SPACE-KEY-V1:"))?;
    RsaPrivateKey::from_pkcs8_der(&der).map_err(|e| SpaceCryptoError::InvalidKey {
        msg: format!("Invalid PKCS#8 private key: {e}"),
    })
}

fn aes_gcm_encrypt(key_bytes: &[u8], iv_bytes: &[u8], plaintext: &[u8]) -> Result<Vec<u8>, SpaceCryptoError> {
    if key_bytes.len() != 32 || iv_bytes.len() != 12 {
        return Err(SpaceCryptoError::CryptoFailed {
            msg: "AES-256-GCM requires 32-byte key and 12-byte IV".to_string(),
        });
    }
    let cipher = Aes256Gcm::new_from_slice(key_bytes).map_err(|e| SpaceCryptoError::CryptoFailed {
        msg: format!("AES key init failed: {e}"),
    })?;
    let nonce = Nonce::from_slice(iv_bytes);
    cipher
        .encrypt(nonce, plaintext)
        .map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: format!("AES-GCM encrypt failed: {e}"),
        })
}

fn aes_gcm_decrypt(key_bytes: &[u8], iv_bytes: &[u8], ciphertext: &[u8]) -> Result<Vec<u8>, SpaceCryptoError> {
    if key_bytes.len() != 32 || iv_bytes.len() != 12 {
        return Err(SpaceCryptoError::CryptoFailed {
            msg: "AES-256-GCM requires 32-byte key and 12-byte IV".to_string(),
        });
    }
    let cipher = Aes256Gcm::new_from_slice(key_bytes).map_err(|e| SpaceCryptoError::CryptoFailed {
        msg: format!("AES key init failed: {e}"),
    })?;
    let nonce = Nonce::from_slice(iv_bytes);
    cipher
        .decrypt(nonce, ciphertext)
        .map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: format!("AES-GCM decrypt failed: {e}"),
        })
}

fn encrypt_v2_envelope(plaintext: &str, pub_b64: &str) -> Result<String, SpaceCryptoError> {
    let public_key = parse_public_key(pub_b64)?;
    let mut rng = OsRng;
    let mut raw_aes_key = [0u8; 32];
    let mut iv = [0u8; 12];
    rng.fill_bytes(&mut raw_aes_key);
    rng.fill_bytes(&mut iv);

    let data = aes_gcm_encrypt(&raw_aes_key, &iv, plaintext.as_bytes())?;
    let wrapped_key = public_key
        .encrypt(&mut rng, Oaep::new::<Sha256>(), &raw_aes_key)
        .map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: format!("RSA-OAEP encrypt failed: {e}"),
        })?;

    let env = V2Envelope {
        v: 2,
        e2ee: true,
        iv: BASE64.encode(iv),
        key: BASE64.encode(wrapped_key),
        data: BASE64.encode(data),
    };
    serde_json::to_string(&env).map_err(|e| SpaceCryptoError::CryptoFailed {
        msg: format!("Envelope serialize failed: {e}"),
    })
}

fn decrypt_v2_fields(iv_b64: &str, wrapped_key_b64: &str, data_b64: &str, priv_key: &RsaPrivateKey) -> Result<String, SpaceCryptoError> {
    let wrapped_key = decode_b64(wrapped_key_b64)?;
    let raw_key = priv_key
        .decrypt(Oaep::new::<Sha256>(), &wrapped_key)
        .map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: format!("RSA-OAEP unwrap failed: {e}"),
        })?;
    let iv = decode_b64(iv_b64)?;
    let data = decode_b64(data_b64)?;
    let plain_bytes = aes_gcm_decrypt(&raw_key, &iv, &data)?;
    String::from_utf8(plain_bytes).map_err(|e| SpaceCryptoError::CryptoFailed {
        msg: format!("Decrypted payload is not valid UTF-8: {e}"),
    })
}

/// Generates an RSA-OAEP 2048-bit SHA-256 identity keypair matching WebCrypto byte-for-byte.
#[uniffi::export]
pub fn generate_identity_keypair() -> Result<KeyPairBundle, SpaceCryptoError> {
    let mut rng = OsRng;
    let priv_key = RsaPrivateKey::new(&mut rng, 2048).map_err(|e| SpaceCryptoError::CryptoFailed {
        msg: format!("RSA key generation failed: {e}"),
    })?;
    let pub_key = RsaPublicKey::from(&priv_key);
    let pub_der = pub_key
        .to_public_key_der()
        .map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: format!("SPKI export failed: {e}"),
        })?;
    let priv_der = priv_key
        .to_pkcs8_der()
        .map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: format!("PKCS#8 export failed: {e}"),
        })?;

    Ok(KeyPairBundle {
        public_key_b64: BASE64.encode(pub_der.as_bytes()),
        private_key_b64: BASE64.encode(priv_der.as_bytes()),
    })
}

/// Verifies mathematically that a PKCS#8 private key corresponds to an SPKI public key.
#[uniffi::export]
pub fn verify_keypair_match(private_key_b64: String, public_key_b64: String) -> bool {
    let Ok(priv_key) = parse_private_key(&private_key_b64) else {
        return false;
    };
    let Ok(pub_key) = parse_public_key(&public_key_b64) else {
        return false;
    };
    let mut rng = OsRng;
    let probe = [7u8, 14, 21, 28, 35, 42, 49, 56];
    let Ok(enc) = pub_key.encrypt(&mut rng, Oaep::new::<Sha256>(), &probe) else {
        return false;
    };
    let Ok(dec) = priv_key.decrypt(Oaep::new::<Sha256>(), &enc) else {
        return false;
    };
    dec == probe
}

/// Derives a 256-bit AES-GCM Key Encryption Key matching WebCrypto `deriveKeyFromPassword`
/// (`PBKDF2-HMAC-SHA256`, 100,000 iterations, UTF-8 password & salt string).
#[uniffi::export]
pub fn derive_keys(password: String, salt: String) -> Result<Vec<u8>, SpaceCryptoError> {
    if password.is_empty() || salt.is_empty() {
        return Err(SpaceCryptoError::InvalidKey {
            msg: "Password and salt must be non-empty".to_string(),
        });
    }
    let mut key = vec![0u8; 32];
    pbkdf2_hmac::<Sha256>(password.as_bytes(), salt.as_bytes(), 100_000, &mut key);
    Ok(key)
}

/// Derives a 256-bit KEK using Argon2id for PIN/Recovery Vault bundles.
#[uniffi::export]
pub fn derive_argon2_kek(passphrase: String, salt_b64: String) -> Result<Vec<u8>, SpaceCryptoError> {
    let salt = decode_b64(&salt_b64)?;
    if passphrase.is_empty() || salt.len() < 8 {
        return Err(SpaceCryptoError::InvalidKey {
            msg: "Passphrase and at least 8 bytes of salt required".to_string(),
        });
    }
    let mut kek = vec![0u8; 32];
    Argon2::default()
        .hash_password_into(passphrase.as_bytes(), &salt, &mut kek)
        .map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: format!("Argon2id derivation failed: {e}"),
        })?;
    Ok(kek)
}

/// Encrypts a PKCS#8 private key under `password` for `/api/auth/keys/backup` & `/api/auth/user/public-key`,
/// matching `homepage/src/utils/crypto.ts` (`Base64(12-byte IV || AES-256-GCM)`).
#[uniffi::export]
pub fn encrypt_private_key_for_backup(
    private_key_b64: String,
    public_key_b64: String,
    password: String,
) -> Result<EscrowedKeyBundle, SpaceCryptoError> {
    let priv_der = decode_b64(&private_key_b64)?;
    let _ = parse_private_key(&private_key_b64)?;
    let mut rng = OsRng;
    let mut salt_raw = [0u8; 16];
    rng.fill_bytes(&mut salt_raw);
    let key_salt: String = salt_raw.iter().map(|b| format!("{b:02x}")).collect();
    let aes_key = derive_keys(password, key_salt.clone())?;

    let mut iv = [0u8; 12];
    rng.fill_bytes(&mut iv);
    let encrypted = aes_gcm_encrypt(&aes_key, &iv, &priv_der)?;
    let mut combined = Vec::with_capacity(12 + encrypted.len());
    combined.extend_from_slice(&iv);
    combined.extend_from_slice(&encrypted);

    Ok(EscrowedKeyBundle {
        public_key_b64,
        encrypted_private_key_b64: BASE64.encode(combined),
        key_salt,
    })
}

/// Decrypts an escrowed `encryptedPrivateKey` using `keySalt` and `password`,
/// returning Base64 PKCS#8 DER ready for secure Keystore persistence.
#[uniffi::export]
pub fn decrypt_escrowed_private_key(
    encrypted_private_key_b64: String,
    key_salt: String,
    password: String,
    expected_public_key_b64: Option<String>,
) -> Result<String, SpaceCryptoError> {
    let combined = decode_b64(&encrypted_private_key_b64)?;
    if combined.len() <= 12 {
        return Err(SpaceCryptoError::InvalidKey {
            msg: "Encrypted private key payload is truncated".to_string(),
        });
    }
    let (iv, data) = combined.split_at(12);
    let aes_key = derive_keys(password, key_salt)?;
    let priv_der = aes_gcm_decrypt(&aes_key, iv, data)?;
    let priv_b64 = BASE64.encode(&priv_der);

    let _ = parse_private_key(&priv_b64)?;
    if let Some(pub_key) = expected_public_key_b64 {
        if !pub_key.trim().is_empty() && !verify_keypair_match(priv_b64.clone(), pub_key) {
            return Err(SpaceCryptoError::InvalidKey {
                msg: "Restored private key does not match account public key".to_string(),
            });
        }
    }
    Ok(priv_b64)
}

/// Encrypts a DM payload as Space's dual-cipher envelope (`{e2ee:true, r:..., s:...}`) when
/// `recipient_public_key_b64` is provided, or single `v:2` envelope otherwise.
#[uniffi::export]
pub fn encrypt_message(
    plaintext_json: String,
    sender_public_key_b64: String,
    recipient_public_key_b64: Option<String>,
) -> Result<String, SpaceCryptoError> {
    match recipient_public_key_b64 {
        Some(recipient_pub) if !recipient_pub.trim().is_empty() => {
            let recipient_cipher = encrypt_v2_envelope(&plaintext_json, &recipient_pub)?;
            let sender_cipher = encrypt_v2_envelope(&plaintext_json, &sender_public_key_b64)?;
            serde_json::to_string(&serde_json::json!({
                "e2ee": true,
                "r": recipient_cipher,
                "s": sender_cipher
            }))
            .map_err(|e| SpaceCryptoError::CryptoFailed {
                msg: format!("Dual envelope serialize failed: {e}"),
            })
        }
        _ => encrypt_v2_envelope(&plaintext_json, &sender_public_key_b64),
    }
}

/// Encrypts a Group Chat or Space Channel message payload as a Space `v:3` multi-recipient envelope.
#[uniffi::export]
pub fn encrypt_group_message(
    plaintext_json: String,
    recipient_keys: HashMap<String, String>,
) -> Result<String, SpaceCryptoError> {
    let mut rng = OsRng;
    let mut raw_aes_key = [0u8; 32];
    let mut iv = [0u8; 12];
    rng.fill_bytes(&mut raw_aes_key);
    rng.fill_bytes(&mut iv);

    let data = aes_gcm_encrypt(&raw_aes_key, &iv, plaintext_json.as_bytes())?;
    let mut wrapped_keys = HashMap::new();
    for (uid, pub_pem) in recipient_keys {
        if pub_pem.trim().is_empty() {
            continue;
        }
        if let Ok(pub_key) = parse_public_key(&pub_pem) {
            if let Ok(wrapped) = pub_key.encrypt(&mut rng, Oaep::new::<Sha256>(), &raw_aes_key) {
                wrapped_keys.insert(uid, BASE64.encode(wrapped));
            }
        }
    }

    let env = V3Envelope {
        v: 3,
        e2ee: true,
        iv: BASE64.encode(iv),
        keys: wrapped_keys,
        data: BASE64.encode(data),
    };
    serde_json::to_string(&env).map_err(|e| SpaceCryptoError::CryptoFailed {
        msg: format!("V3 envelope serialize failed: {e}"),
    })
}

fn decrypt_value(
    val: &serde_json::Value,
    priv_key: &RsaPrivateKey,
    current_user_id: Option<&str>,
) -> Result<String, SpaceCryptoError> {
    if let Some(s) = val.as_str() {
        return decrypt_message_internal(s, priv_key, current_user_id);
    }
    let obj = val.as_object().ok_or_else(|| SpaceCryptoError::InvalidEnvelope {
        msg: "Expected JSON object or string".to_string(),
    })?;

    let is_e2ee = obj.get("e2ee").and_then(|v| v.as_bool()).unwrap_or(false);
    let version = obj.get("v").and_then(|v| v.as_u64());

    if !is_e2ee && version.is_none() && obj.get("text").and_then(|v| v.as_str()).is_some() {
        return serde_json::to_string(val).map_err(|e| SpaceCryptoError::InvalidEnvelope {
            msg: e.to_string(),
        });
    }

    if is_e2ee && (obj.contains_key("r") || obj.contains_key("s")) {
        let dual: DualEnvelope =
            serde_json::from_value(val.clone()).map_err(|e| SpaceCryptoError::InvalidEnvelope {
                msg: e.to_string(),
            })?;
        for candidate in [dual.r, dual.s].into_iter().flatten() {
            if let Ok(plain) = decrypt_value(&candidate, priv_key, current_user_id) {
                return Ok(plain);
            }
        }
        return Err(SpaceCryptoError::CryptoFailed {
            msg: "Could not decrypt dual-cipher envelope with current key".to_string(),
        });
    }

    if version == Some(2) {
        let env: V2Envelope =
            serde_json::from_value(val.clone()).map_err(|e| SpaceCryptoError::InvalidEnvelope {
                msg: e.to_string(),
            })?;
        return decrypt_v2_fields(&env.iv, &env.key, &env.data, priv_key);
    }

    if version == Some(3) || obj.contains_key("keys") {
        let env: V3Envelope =
            serde_json::from_value(val.clone()).map_err(|e| SpaceCryptoError::InvalidEnvelope {
                msg: e.to_string(),
            })?;
        if let Some(uid) = current_user_id {
            let trimmed = uid.trim();
            if let Some(wk) = env
                .keys
                .get(trimmed)
                .or_else(|| env.keys.iter().find(|(k, _)| k.trim() == trimmed).map(|(_, v)| v))
            {
                if let Ok(plain) = decrypt_v2_fields(&env.iv, wk, &env.data, priv_key) {
                    return Ok(plain);
                }
            }
        }
        for wk in env.keys.values() {
            if let Ok(plain) = decrypt_v2_fields(&env.iv, wk, &env.data, priv_key) {
                return Ok(plain);
            }
        }
        return Err(SpaceCryptoError::CryptoFailed {
            msg: "No matching key slot in v3 group envelope".to_string(),
        });
    }

    serde_json::to_string(val).map_err(|e| SpaceCryptoError::InvalidEnvelope {
        msg: e.to_string(),
    })
}

fn decrypt_message_internal(
    cipher_or_json: &str,
    priv_key: &RsaPrivateKey,
    current_user_id: Option<&str>,
) -> Result<String, SpaceCryptoError> {
    let trimmed = cipher_or_json.trim();
    if trimmed.is_empty() {
        return Ok(String::new());
    }
    if trimmed.starts_with('{') {
        if let Ok(val) = serde_json::from_str::<serde_json::Value>(trimmed) {
            return decrypt_value(&val, priv_key, current_user_id);
        }
    }
    if let Ok(raw_bytes) = decode_b64(trimmed) {
        if let Ok(plain_bytes) = priv_key.decrypt(Oaep::new::<Sha256>(), &raw_bytes) {
            if let Ok(s) = String::from_utf8(plain_bytes) {
                return Ok(s);
            }
        }
    }
    Err(SpaceCryptoError::CryptoFailed {
        msg: "Unrecognized or undecryptable message payload".to_string(),
    })
}

/// Decrypts Space E2EE messages (`dual r/s`, `v:2`, `v:3`, direct RSA, or plaintext JSON).
#[uniffi::export]
pub fn decrypt_message(
    cipher_or_json: String,
    private_key_b64: String,
    current_user_id: Option<String>,
) -> Result<String, SpaceCryptoError> {
    let priv_key = parse_private_key(&private_key_b64)?;
    decrypt_message_internal(&cipher_or_json, &priv_key, current_user_id.as_deref())
}

/// Re-wraps the AES key in a v3 group envelope for a newly authorized recipient.
#[uniffi::export]
pub fn rewrap_group_message_key_for_recipient(
    envelope_json: String,
    source_private_key_b64: String,
    source_user_id: String,
    target_public_key_b64: String,
) -> Result<Option<String>, SpaceCryptoError> {
    let value: serde_json::Value =
        serde_json::from_str(&envelope_json).map_err(|error| SpaceCryptoError::InvalidEnvelope {
            msg: format!("Could not parse group envelope: {error}"),
        })?;
    let envelope: V3Envelope =
        serde_json::from_value(value).map_err(|error| SpaceCryptoError::InvalidEnvelope {
            msg: format!("Expected a v3 group envelope: {error}"),
        })?;
    if envelope.v != 3 || !envelope.e2ee {
        return Ok(None);
    }
    let source_id = source_user_id.trim();
    let Some(wrapped_key) = envelope
        .keys
        .get(source_id)
        .or_else(|| envelope.keys.iter().find(|(id, _)| id.trim() == source_id).map(|(_, key)| key))
    else {
        return Ok(None);
    };

    let source_private_key = parse_private_key(&source_private_key_b64)?;
    let encrypted_key = decode_b64(wrapped_key)?;
    let raw_key = source_private_key
        .decrypt(Oaep::new::<Sha256>(), &encrypted_key)
        .map_err(|error| SpaceCryptoError::CryptoFailed {
            msg: format!("Could not unwrap the source message key: {error}"),
        })?;
    if raw_key.len() != 32 {
        return Err(SpaceCryptoError::InvalidEnvelope {
            msg: "The unwrapped group message key has an invalid length.".to_string(),
        });
    }

    let target_public_key = parse_public_key(&target_public_key_b64)?;
    let mut rng = OsRng;
    let wrapped_target_key = target_public_key
        .encrypt(&mut rng, Oaep::new::<Sha256>(), &raw_key)
        .map_err(|error| SpaceCryptoError::CryptoFailed {
            msg: format!("Could not wrap the message key for the target member: {error}"),
        })?;
    Ok(Some(BASE64.encode(wrapped_target_key)))
}

/// Exports either a web-compatible `SPACE-KEY-V1:...` transfer string or an Argon2id PIN-protected vault JSON.
#[uniffi::export]
pub fn export_encrypted_key_bundle(
    private_key_b64: String,
    recovery_pin: Option<String>,
) -> Result<String, SpaceCryptoError> {
    let priv_der = decode_b64(&private_key_b64)?;
    let _ = parse_private_key(&private_key_b64)?;
    if let Some(pin) = recovery_pin.filter(|p| !p.trim().is_empty()) {
        let mut rng = OsRng;
        let mut salt = [0u8; 16];
        let mut iv = [0u8; 12];
        rng.fill_bytes(&mut salt);
        rng.fill_bytes(&mut iv);
        let salt_b64 = BASE64.encode(salt);
        let kek = derive_argon2_kek(pin, salt_b64.clone())?;
        let data = aes_gcm_encrypt(&kek, &iv, &priv_der)?;
        let bundle = PinVaultBundle {
            v: 1,
            kdf: "argon2id".to_string(),
            salt: salt_b64,
            iv: BASE64.encode(iv),
            data: BASE64.encode(data),
        };
        let encoded = serde_json::to_string(&bundle).map_err(|e| SpaceCryptoError::CryptoFailed {
            msg: e.to_string(),
        })?;
        Ok(format!("SPACE-VAULT-V1:{}", BASE64.encode(encoded.as_bytes())))
    } else {
        Ok(format!("SPACE-KEY-V1:{}", BASE64.encode(priv_der)))
    }
}

/// Imports either `SPACE-KEY-V1:...` (browser Settings -> Privacy) or `SPACE-VAULT-V1:...` (Argon2id PIN bundle).
#[uniffi::export]
pub fn import_encrypted_key_bundle(
    bundle: String,
    recovery_pin: Option<String>,
    expected_public_key_b64: Option<String>,
) -> Result<String, SpaceCryptoError> {
    let trimmed = bundle.trim();
    let priv_b64 = if let Some(after_vault) = trimmed.strip_prefix("SPACE-VAULT-V1:") {
        let pin = recovery_pin.ok_or_else(|| SpaceCryptoError::InvalidKey {
            msg: "Recovery PIN is required to unlock SPACE-VAULT-V1 bundle".to_string(),
        })?;
        let json_bytes = decode_b64(after_vault)?;
        let vault: PinVaultBundle =
            serde_json::from_slice(&json_bytes).map_err(|e| SpaceCryptoError::InvalidKey {
                msg: format!("Invalid vault bundle: {e}"),
            })?;
        let kek = derive_argon2_kek(pin, vault.salt)?;
        let iv = decode_b64(&vault.iv)?;
        let data = decode_b64(&vault.data)?;
        let priv_der = aes_gcm_decrypt(&kek, &iv, &data)?;
        BASE64.encode(priv_der)
    } else {
        let raw = trimmed.strip_prefix("SPACE-KEY-V1:").unwrap_or(trimmed);
        let der = decode_b64(raw)?;
        BASE64.encode(der)
    };

    let _ = parse_private_key(&priv_b64)?;
    if let Some(pub_key) = expected_public_key_b64 {
        if !pub_key.trim().is_empty() && !verify_keypair_match(priv_b64.clone(), pub_key) {
            return Err(SpaceCryptoError::InvalidKey {
                msg: "Imported key does not match account public key".to_string(),
            });
        }
    }
    Ok(priv_b64)
}

/// Initializes the local SQLite message cache at `db_path`.
#[uniffi::export]
pub fn init_local_cache(db_path: String) -> Result<(), SpaceCryptoError> {
    let conn = Connection::open(db_path).map_err(|e| SpaceCryptoError::StorageFailed {
        msg: format!("SQLite open failed: {e}"),
    })?;
    conn.execute_batch(
        "CREATE TABLE IF NOT EXISTS cached_messages (
            id TEXT PRIMARY KEY,
            room_id TEXT NOT NULL,
            sender_id TEXT NOT NULL,
            sender_name TEXT NOT NULL,
            plaintext TEXT NOT NULL,
            raw_content TEXT NOT NULL,
            timestamp_ms INTEGER NOT NULL,
            edited INTEGER NOT NULL DEFAULT 0,
            reply_to TEXT,
            reactions_json TEXT
        );
        CREATE INDEX IF NOT EXISTS idx_cached_messages_room_time
            ON cached_messages(room_id, timestamp_ms DESC);",
    )
    .map_err(|e| SpaceCryptoError::StorageFailed {
        msg: format!("SQLite schema init failed: {e}"),
    })?;
    let mut guard = CACHE_DB.lock().unwrap();
    *guard = Some(conn);
    Ok(())
}

/// Upserts decrypted messages into SQLite for instant offline loading.
#[uniffi::export]
pub fn cache_messages(messages: Vec<CachedMessageRow>) -> Result<(), SpaceCryptoError> {
    let mut guard = CACHE_DB.lock().unwrap();
    let conn = guard.as_mut().ok_or_else(|| SpaceCryptoError::StorageFailed {
        msg: "Local cache not initialized".to_string(),
    })?;
    let tx = conn.transaction().map_err(|e| SpaceCryptoError::StorageFailed {
        msg: e.to_string(),
    })?;
    {
        let mut stmt = tx
            .prepare(
                "INSERT OR REPLACE INTO cached_messages
                (id, room_id, sender_id, sender_name, plaintext, raw_content, timestamp_ms, edited, reply_to, reactions_json)
                VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)",
            )
            .map_err(|e| SpaceCryptoError::StorageFailed { msg: e.to_string() })?;
        for m in messages {
            stmt.execute(params![
                m.id,
                m.room_id,
                m.sender_id,
                m.sender_name,
                m.plaintext,
                m.raw_content,
                m.timestamp_ms,
                if m.edited { 1 } else { 0 },
                m.reply_to,
                m.reactions_json
            ])
            .map_err(|e| SpaceCryptoError::StorageFailed { msg: e.to_string() })?;
        }
    }
    tx.commit().map_err(|e| SpaceCryptoError::StorageFailed {
        msg: e.to_string(),
    })?;
    Ok(())
}

/// Loads cached decrypted messages for a room ordered oldest-to-newest (latest `limit`).
#[uniffi::export]
pub fn get_cached_messages(room_id: String, limit: u32) -> Result<Vec<CachedMessageRow>, SpaceCryptoError> {
    let guard = CACHE_DB.lock().unwrap();
    let conn = guard.as_ref().ok_or_else(|| SpaceCryptoError::StorageFailed {
        msg: "Local cache not initialized".to_string(),
    })?;
    let mut stmt = conn
        .prepare(
            "SELECT id, room_id, sender_id, sender_name, plaintext, raw_content, timestamp_ms, edited, reply_to, reactions_json
             FROM cached_messages
             WHERE room_id = ?1
             ORDER BY timestamp_ms DESC
             LIMIT ?2",
        )
        .map_err(|e| SpaceCryptoError::StorageFailed { msg: e.to_string() })?;

    let mut rows: Vec<CachedMessageRow> = stmt
        .query_map(params![room_id, limit as i64], |row| {
            Ok(CachedMessageRow {
                id: row.get(0)?,
                room_id: row.get(1)?,
                sender_id: row.get(2)?,
                sender_name: row.get(3)?,
                plaintext: row.get(4)?,
                raw_content: row.get(5)?,
                timestamp_ms: row.get(6)?,
                edited: row.get::<_, i64>(7)? != 0,
                reply_to: row.get(8)?,
                reactions_json: row.get(9)?,
            })
        })
        .map_err(|e| SpaceCryptoError::StorageFailed { msg: e.to_string() })?
        .filter_map(Result::ok)
        .collect();
    rows.reverse();
    Ok(rows)
}

#[uniffi::export]
pub fn delete_cached_message(message_id: String) -> Result<(), SpaceCryptoError> {
    let guard = CACHE_DB.lock().unwrap();
    if let Some(conn) = guard.as_ref() {
        conn.execute("DELETE FROM cached_messages WHERE id = ?1", params![message_id])
            .map_err(|e| SpaceCryptoError::StorageFailed { msg: e.to_string() })?;
    }
    Ok(())
}

#[uniffi::export]
pub fn clear_local_cache() -> Result<(), SpaceCryptoError> {
    let guard = CACHE_DB.lock().unwrap();
    if let Some(conn) = guard.as_ref() {
        conn.execute("DELETE FROM cached_messages", [])
            .map_err(|e| SpaceCryptoError::StorageFailed { msg: e.to_string() })?;
    }
    Ok(())
}

#[uniffi::export]
pub fn canonical_dm_room_id(user_a: String, user_b: String) -> String {
    let a = user_a.trim();
    let b = user_b.trim();
    if a <= b {
        format!("{a}_{b}")
    } else {
        format!("{b}_{a}")
    }
}

#[uniffi::export]
pub fn parse_space_room_id(room_id: String) -> Option<ParsedRoomId> {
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
        !s.is_empty() && s.len() <= 64 && s.chars().all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_')
    };
    if !valid_seg(space_id) || !valid_seg(channel_id) {
        return None;
    }
    if let Some(tid) = thread_id {
        if !valid_seg(tid) {
            return None;
        }
    }
    Some(ParsedRoomId {
        space_id: space_id.to_string(),
        channel_id: channel_id.to_string(),
        thread_id: thread_id.map(str::to_string),
    })
}

fn parse_url_host_port(base_url: &str) -> Option<(String, String, u16)> {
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
    Some((scheme, authority.trim_start_matches('[').trim_end_matches(']').to_string(), default_port))
}

fn resolve_first_addr(host: &str, port: u16) -> Result<SocketAddr, String> {
    if let Ok(ip) = host.parse::<IpAddr>() {
        return Ok(SocketAddr::new(ip, port));
    }
    (host, port)
        .to_socket_addrs()
        .map_err(|e| format!("DNS resolution failed for {host}: {e}"))?
        .next()
        .ok_or_else(|| format!("No IP resolved for {host}"))
}

fn probe_internal(base_url: &str, timeout_ms: u64) -> ProbeServerResult {
    let clean_url = base_url.trim().trim_end_matches('/').to_string();
    let Some((scheme, host, port)) = parse_url_host_port(&clean_url) else {
        return ProbeServerResult {
            ok: false,
            url: clean_url,
            status: 0,
            latency_ms: 0,
            tls_only: false,
            message: String::new(),
            error: Some("Invalid URL".to_string()),
        };
    };
    let timeout = Duration::from_millis(timeout_ms.max(100));
    let started = Instant::now();
    let addr = match resolve_first_addr(&host, port) {
        Ok(a) => a,
        Err(err) => {
            return ProbeServerResult {
                ok: false,
                url: clean_url,
                status: 0,
                latency_ms: started.elapsed().as_millis() as u64,
                tls_only: scheme == "https",
                message: String::new(),
                error: Some(err),
            }
        }
    };
    let mut stream = match TcpStream::connect_timeout(&addr, timeout) {
        Ok(s) => s,
        Err(err) => {
            return ProbeServerResult {
                ok: false,
                url: clean_url,
                status: 0,
                latency_ms: started.elapsed().as_millis() as u64,
                tls_only: scheme == "https",
                message: String::new(),
                error: Some(format!("Connection failed: {err}")),
            }
        }
    };
    if scheme == "https" {
        return ProbeServerResult {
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
        return ProbeServerResult {
            ok: false,
            url: clean_url,
            status: 0,
            latency_ms: started.elapsed().as_millis() as u64,
            tls_only: false,
            message: String::new(),
            error: Some(err.to_string()),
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
        .and_then(|l| l.split_whitespace().nth(1))
        .and_then(|c| c.parse::<u16>().ok())
        .unwrap_or(0);
    let body = raw
        .split_once("\r\n\r\n")
        .or_else(|| raw.split_once("\n\n"))
        .map(|(_, b)| b.trim())
        .unwrap_or("");
    let is_live = status == 200 && (body.contains("Space backend") || body.contains("\"ok\":true"));
    ProbeServerResult {
        ok: is_live,
        url: clean_url,
        status,
        latency_ms,
        tls_only: false,
        message: if is_live {
            "Space backend is live.".to_string()
        } else {
            body.chars().take(120).collect()
        },
        error: if is_live {
            None
        } else {
            Some(if status == 0 {
                "No HTTP response".to_string()
            } else {
                format!("HTTP {status}")
            })
        },
    }
}

#[uniffi::export]
pub fn probe_backend_health(base_url: String) -> ProbeServerResult {
    probe_internal(&base_url, 2000)
}

fn detect_local_ipv4() -> Option<Ipv4Addr> {
    let sock = UdpSocket::bind("0.0.0.0:0").ok()?;
    sock.connect("1.1.1.1:80").ok()?;
    match sock.local_addr().ok()?.ip() {
        IpAddr::V4(ip) if !ip.is_loopback() => Some(ip),
        _ => None,
    }
}

#[uniffi::export]
pub fn discover_lan_space_servers(candidates: Vec<String>) -> Vec<ProbeServerResult> {
    let mut found = Vec::new();
    let mut seen = HashSet::new();
    for url in candidates {
        let norm = url.trim().trim_end_matches('/').to_string();
        if norm.is_empty() || !seen.insert(norm.clone()) {
            continue;
        }
        let res = probe_internal(&norm, 350);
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
    let targets: Vec<String> = (1u8..=254u8)
        .filter(|last| *last != self_last)
        .map(|last| format!("http://{a}.{b}.{c}.{last}:3000"))
        .collect();
    let queue = Arc::new(Mutex::new(targets));
    let results = Arc::new(Mutex::new(Vec::new()));
    let mut handles = Vec::new();
    for _ in 0..32 {
        let q = Arc::clone(&queue);
        let r = Arc::clone(&results);
        handles.push(thread::spawn(move || loop {
            let next = q.lock().unwrap().pop();
            let Some(url) = next else { break };
            let res = probe_internal(&url, 180);
            if res.ok {
                r.lock().unwrap().push(res);
            }
        }));
    }
    for h in handles {
        let _ = h.join();
    }
    let mut out = results.lock().unwrap().clone();
    out.sort_by_key(|x| x.latency_ms);
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn roundtrip_dm_group_escrow_and_sqlite_cache() {
        let alice = generate_identity_keypair().unwrap();
        let bob = generate_identity_keypair().unwrap();
        assert!(verify_keypair_match(alice.private_key_b64.clone(), alice.public_key_b64.clone()));
        assert!(!verify_keypair_match(alice.private_key_b64.clone(), bob.public_key_b64.clone()));

        // Backup & restore matching WebCrypto PBKDF2-SHA256 + AES-GCM format
        let escrow = encrypt_private_key_for_backup(
            alice.private_key_b64.clone(),
            alice.public_key_b64.clone(),
            "correct-horse-battery".to_string(),
        )
        .unwrap();
        let restored = decrypt_escrowed_private_key(
            escrow.encrypted_private_key_b64.clone(),
            escrow.key_salt.clone(),
            "correct-horse-battery".to_string(),
            Some(alice.public_key_b64.clone()),
        )
        .unwrap();
        assert_eq!(restored, alice.private_key_b64);
        assert!(decrypt_escrowed_private_key(
            escrow.encrypted_private_key_b64,
            escrow.key_salt,
            "wrong-password".to_string(),
            None
        )
        .is_err());

        // DM dual-cipher encrypt/decrypt
        let msg_json = r#"{"text":"Hello from Rust UniFFI!"}"#;
        let dm_env = encrypt_message(
            msg_json.to_string(),
            alice.public_key_b64.clone(),
            Some(bob.public_key_b64.clone()),
        )
        .unwrap();
        assert_eq!(
            decrypt_message(dm_env.clone(), bob.private_key_b64.clone(), None).unwrap(),
            msg_json
        );
        assert_eq!(
            decrypt_message(dm_env, alice.private_key_b64.clone(), None).unwrap(),
            msg_json
        );

        // V3 multi-recipient group encrypt/decrypt
        let mut keys = HashMap::new();
        keys.insert("u1".to_string(), alice.public_key_b64.clone());
        keys.insert("u2".to_string(), bob.public_key_b64.clone());
        let grp_env = encrypt_group_message(msg_json.to_string(), keys).unwrap();
        assert_eq!(
            decrypt_message(grp_env.clone(), alice.private_key_b64.clone(), Some("u1".to_string())).unwrap(),
            msg_json
        );
        assert_eq!(
            decrypt_message(grp_env.clone(), bob.private_key_b64.clone(), Some("u2".to_string())).unwrap(),
            msg_json
        );
        let carol = generate_identity_keypair().unwrap();
        let wrapped_for_carol = rewrap_group_message_key_for_recipient(
            grp_env.clone(),
            alice.private_key_b64.clone(),
            "u1".to_string(),
            carol.public_key_b64.clone(),
        )
        .unwrap()
        .unwrap();
        let mut expanded: V3Envelope = serde_json::from_str(&grp_env).unwrap();
        expanded.keys.insert("u3".to_string(), wrapped_for_carol);
        let expanded_envelope = serde_json::to_string(&expanded).unwrap();
        assert_eq!(
            decrypt_message(
                expanded_envelope.clone(),
                carol.private_key_b64.clone(),
                Some("u3".to_string()),
            )
            .unwrap(),
            msg_json
        );
        assert!(rewrap_group_message_key_for_recipient(
            grp_env,
            carol.private_key_b64,
            "u3".to_string(),
            carol.public_key_b64,
        )
        .unwrap()
        .is_none());

        // Portable Argon2id vault & SPACE-KEY-V1 export/import
        let pin_vault = export_encrypted_key_bundle(alice.private_key_b64.clone(), Some("123456".to_string())).unwrap();
        assert!(pin_vault.starts_with("SPACE-VAULT-V1:"));
        assert_eq!(
            import_encrypted_key_bundle(
                pin_vault,
                Some("123456".to_string()),
                Some(alice.public_key_b64.clone())
            )
            .unwrap(),
            alice.private_key_b64
        );

        let web_transfer = export_encrypted_key_bundle(alice.private_key_b64.clone(), None).unwrap();
        assert!(web_transfer.starts_with("SPACE-KEY-V1:"));
        assert_eq!(
            import_encrypted_key_bundle(web_transfer, None, Some(alice.public_key_b64)).unwrap(),
            alice.private_key_b64
        );

        // SQLite offline cache
        init_local_cache(":memory:".to_string()).unwrap();
        cache_messages(vec![CachedMessageRow {
            id: "m1".to_string(),
            room_id: "u1_u2".to_string(),
            sender_id: "u1".to_string(),
            sender_name: "alice".to_string(),
            plaintext: msg_json.to_string(),
            raw_content: "{}".to_string(),
            timestamp_ms: 1700000000000,
            edited: false,
            reply_to: None,
            reactions_json: None,
        }])
        .unwrap();
        let cached = get_cached_messages("u1_u2".to_string(), 50).unwrap();
        assert_eq!(cached.len(), 1);
        assert_eq!(cached[0].plaintext, msg_json);
    }

    #[test]
    fn webcrypto_vector_parity_test() {
        let pub1 = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA1746i+7GSJ9DMBENDp4qMRrqq9pjHMugpxcgi2jMCrVzffXPFLIryU/VOBcl5FCEk8YpHyjZXP9bp05mkTgU0ZMOUk68IqI3YRHXJlllGc0Hp8cdO5anzqQ8Rb9RNZASwxdgSLbMZpFJ5fOtjobDhRWxfWce8VBCQl8j6JWu1fhq4ox396+Hv6BTWzKEM2NkM3/gZvn/VXWacSxB4shv792Rl4quoLWpoko0Iz7XJDw/HpmOQyuF/gMScMyDQGJ+Iz30jzuKsk67RyIsdwb4Z5fMu5swvB1xLuaRnBXdGQXl10n0Je0ggeo+DpsPOS4/PWpevELmYMlFFwQ5a7zTxQIDAQAB".to_string();
        let priv1 = "MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQDXvjqL7sZIn0MwEQ0OnioxGuqr2mMcy6CnFyCLaMwKtXN99c8UsivJT9U4FyXkUISTxikfKNlc/1unTmaROBTRkw5STrwiojdhEdcmWWUZzQenxx07lqfOpDxFv1E1kBLDF2BItsxmkUnl862OhsOFFbF9Zx7xUEJCXyPola7V+GrijHf3r4e/oFNbMoQzY2Qzf+Bm+f9VdZpxLEHiyG/v3ZGXiq6gtamiSjQjPtckPD8emY5DK4X+AxJwzINAYn4jPfSPO4qyTrtHIix3Bvhnl8y7mzC8HXEu5pGcFd0ZBeXXSfQl7SCB6j4Omw85Lj89al68QuZgyUUXBDlrvNPFAgMBAAECggEAMYFy0NJpSJfXJIv9GYoct2jsSaQS0zQ8uKrbanIRRDHP/yrtKlwaJRc/H6BcLxB04634mLBYdHkaUIFykscyK8cZZbSwgigEGi+sVZ30z59XLt5HbHmNJyNTu1OD8I0PaRoPm4/qxmx3bx9kB40QB5VrRZHorUoT8kP/qurSFEIBZINjT1lHkukaPBS5K8en9fev3UgXolvgwOppRvd5GOY+XBzc5ZJeya8Av6TyFSY69k//fhF4oFiSIXkFkQTrYYufqkSeWfhxjRwn0l2ukVNCunvDhjhYP4IWLx0hmG9oSQWm/bOPaQ+Zfxmkbo68GDq8sjjjJk4kMC5VGOo6LwKBgQDzeitD8JlljqYdRLcZXVBEdLMRwZLc0QQDIdEN1jKgP7RGYb8g6xjqtKCFp18TqOPSV+e8coF7cYwdFQ8fZ1z5pssDAWuG1yRVB0cEZJvkOFHhKnpi7xJQNxn4K2TWFjKKYp94SNQURtpDGzNrzFFJf4KZn07XS9ScA8cQ9YpnPwKBgQDi1uNYzUIFJZpgwuQ5NtYTVV2f4EKy1sZugDwkQQDRDVkHwlDk9Aocv+RAEgNubvSz0iBPfp02CXgzlckZ5jTCCrOPJ4z8LV+AkOhO1Th6q94ApUztZVd8YkOClVy1gy3FYeQDRFMEgjw9MTrb4OfpYA+Au4VcVlyNQQ5OW/En+wKBgQDP4QgdqsgdyKyVory+AEjvGcBmMaMFu8O0NOQ77x0saxetW/mGzpNomS3Qz3VC4NkbF4i5Af8BeZIKppdR1buxP7Jnb4fyCbBwlJUS8B+VvGxUViNGYx58tH8Mv2gJzcv7EXdciLniUhg6YXgG2tywZxkHttfmxEzTo/oLxckUmwKBgQCxHmD+Iab/JdFY5FQXaH3XMryb7RunUJQ4C+Dp3eepU+bEbDGF1BdhQ2QRsv8C55giIFwiNhbC7rnwbXBMzLc9G+YATT2EWllLpdn+U/Z5smDx2CAs7QhWktNrzvxIrli62iiTdHHt/1LR5PK0ZPQwAVWZitIiuzwg/z8QaDHwqQKBgG5hH+fww/MlhMm/CZSPPspPZ2kihPh6kPgjYAnOoRDk317ZPcNFBy5IsHho6k6B5IDf+AE3dCf7ifvpmy8K7WUfRVV/EwQIlXiWdYI77qmnbkPoaEAFTvzPrX2fearYqq9bQbsYnPRfm7ucl6Uuf4Hq0+vUfAALg2Bxk7rnhESr".to_string();
        let priv2 = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQDKUDtHGCM/ej4uPn+xBfnV9yoo0WGo2AWvQeOwOKD6tc/ioXP0pzygXa4J90L9FZDuwsZxL7Rjoeo+DYmT/s61enA+a8pNI9zNqbYrni5SeVDyosAxAB/njE2iy/VcjzmJp7imYuBs/GlXkOs2Tqz2oFEJeVI9BuewoKwX/5lgYN3H5+swNLSYmEwzZkje8JP4fs28WAhzMXbQjxGu+5ZHSDpOQFzev4SMb+BqUwHZ5LjAnZyJtClCbs0vLFHxWhEGHqaNtBXVHKeAbU6bBthTrIvBdRZFgKBkQq1UYgIyQeHAzpyLPZqYt8YmhtE6ZufF9etfWNWdNl1l4sXBrs+RAgMBAAECggEAGtGC4hw9g+sg9gFb7Ov1X9spUArdbsPgEQjjdVc0Y7eZLJopZFuM6lcwvGp2C1WCBlx0cMmZmIF8qyghPiiPXzgxS9z/DrW7zdl66BJKYq1pQRi48GXrVMbg/b0as9/aiThd/lRqGphlIHH59BN+0xySUXavI57YNK4/0diUjNVeCege+VtlsB+ubvzu5ORsvHvm4EbC2dgKmsabBpe7Vy0Ef8Y1PJusyBuyV8Q68dy1IAhGxJPTT9YOfa0gOKxZGGwWG4GBejzftvnpstvFlclnyJXZ2UxwLLWD03d6U+0jHEnRJzJpYZEIdSOH2inlJxHCcCWPvNv21ZaWCCkhTwKBgQDmGv/xuUOqPx2HtbFTR8ZxaSz3j1oWAIrlHUX/tz5Kp4IaH/BuoZay41q6T4cYKGXFaRLRoxJhCqj+xxBOtaql4yKjr8QzTbnjBAKgC1nvM7bGwOgSc0ZgchDKFtbIHts0yhAG6zc4V3U0gZk0b4nWHqRRQAgWf2NbvYg+Gmm3VwKBgQDhFJVSQE/4FDhB5nfcl6QzawLw8RwWtGVnK1DL6tb6eRZNTU5akTuyPVmAHVfkgRsGtbk9TGzVAIZWjhM0b22nUPpf95maqjTI4Y+C4djGXbWwq3WH+qYO0bdJXGq+rtQ/+uMF3et2fC7efaIpL2ofBKj5LEQ2I3ngPWN0ff7nVwKBgQCQd38dik1bQ8kMfRxZxwRmC7x5qPzMN4b8lcZu5+MqB8T9FfRj4Pu2UFuUAX41wpcyu+deyt0tI/46B0zLve7nu5Tx49Zwx2nfh5MGXFoYfgVQ/6g0fT9AKh00Y+ZxOj4yBHLPhTnkG7SwRHWloCmPzyknAeaSCWSeIn65Tuf0fQKBgERw1dbk52wv+ctQITJaift4lrRdHIVq5UqxySe4iRYwq69lymWPs+9G6GgkhA1flLA9oc4Z5x39wtue6AgRue4emYOE7pgxGUvcCp9pvVjUNeM6v8pRVR08d9c+2taQosmxqEaobGji6f2NhjmvyT0VVawu4a70qqKdCBjsFw6RAoGABlq6uverlqzDvOU1WHdIJvgjFEWeh9a9NAwG5r3fuamQfVsreWmJ3TcHGvbPr6WL1vNyxfAIfkvRvj+sbd7VYeI+3cLiBbedAM4Lbf0hC1cRDkHX9+zJBK2Mn3YZ8ILuqQLUUGNBpcrTFCbAUDu+gmA6SryAH/efH6VhmDcHYNQ=".to_string();
        let salt = "5c211445bc8e7c99d726d8745112d67f".to_string();
        let escrow = "q6RhbXsRwNd6DXUhGO4qK3Ksj2MqXqD5/Ow55AtaYevMEP0UBlzsI5vQek6WYQnOS5/7mz3394rF7XDo5389HabvKmBr+GOEIw68NlLssZA9QhQhZYkYPVuPvX/YeWrwGTA5FiS1bmVSAgks3DO1D+s2KQH6tA012/dWOGcZw9RrfuP0/aHDI2a+3+1WR4DdnMdiFuADNEPCx6s4QHf+phxCcxdYGDqNh1KK5gGyuU9zinO7yx1bdES4riTfq2kov0QKFmbNcUi/zozANoRtSmHcADAFdZIpharBdwI9I5LGar7zY9eY/pksEjAucdZdqlNhgBbTG6hm8vcjrcnQSnNp4934FhFVJL/DrAk4otnEeVV/FOVmrztoxyqecX5rlUycDMm+oNb4qLKWXFdSfxT+rJy1xR2pgEjh+b7CLz5GFZG3tKjwbiRQUP193s00yy2fIdNFQ6ObR+zIqfI5ujZb9XVEjKKJlSAy05gUOKiJmFA1eHFHeo7SF/FuqpQYyjRk1Rq66gXRW/EosZJCpNsquss4ZoNo8hPtngj829dz3G5t6np9jiTLQY9P2R5HFL7RQwvq1BoPQ5hS1sG/ScsosSFe5DkzY4xwCLXbkRx/yeSeM9ncsNfe8NBbFSu+oG16GX6LpbkHbESXBbYrl3bVci/6FACwLe/wOW+iIoGR3uGHDHtjpKxn/AuJXI5FPE1dm+yeI55jiSe9u+qwior+QMYcCx0Auu7/58Zv/IxD4ClUXwJjZW+PVuy8zNCqn9LeP+5Kw1Y9cBgpap8FwhRypIhjBIbkpG7qrnbRjGNg4VChi7eeEf+ZI5b+v3La9ZxtY7aouUDpX+M78jc3/+66zpKoEJ6RFobi68yl36sUoooo7q4L/q4vn6Mi6ATLYQ543nwjql1q2q41CA6NlQ0sg4xnB+DUXwEc6lRU3GT3/Il2VqIRt/jR2EUhc0++H0WOfEHr7o64REFoS9gxZdxqGy95TQLjBN2YvI4Gethqycl+jxu0vTInvpnxKVTTL6h9SqsBlAMrswU50HYMDDW6w7AhCU9xBWN01VUQhjnyV6db/0MfA+hiqux9k031o788o8DxIoOe83FDSdHajbOikV06mh+n0Yhlb7F5Grwh45tPPRqscSwWiFs8ufqhPN0/reb8AXPxUOgWNEmzxhbr0aAUqynwVM2IlovPC0d1hQu0p1YJetAmJYcA8PO/nyPsa1glbX/RvEMprOftSbnGI1YHLAqNsiufGlLtFm2f1r1LIlfOmObLBaA9lNBHIcX0ec9t8oMCOUUMLpH7klKaXrI5NbnmVRQk6xwDKp83enUa9/3ozan/YomO/iEDJkahqh602fYqKsAbmsG9wqBVmCcmCx84s9hkQrqfurjzmTyrVNyIiWKlL0IiWmSQZktrtjpmUmjpqE7zlRsG9nApCngecUwca5oUzo9OZ0JGJSada9cemrO9uyGmLZ1MMVVzXsHLE7qjfgiXXiMbF/CtH2uw7da8Er+lWhVQx9rM1Cq+99behC0fojOhMEpp38DjEcEb61RZwPpqAtEFezDc1Zu982YDH4udws2GJbLg/eC9673hln0qlSlvuOM0vqZjHk9PEEZBD3983J1dxdb8sixbfLGDJ2a3LGCMfHipZhX60t8LqNETozFWiw==".to_string();
        let dm = r#"{"e2ee":true,"r":"R0EIugEz2GESkg0pFVpldy+X5ho5gURuTil7exXGT0Yo6OBbe0rLPS7JxegPjbxZyI51n88NusSVQSFkQhFox2phkZBo5cIFwW7D9f/FiW8duC/ue2E9kDg3PU1eU0pES4B5hf7/Qi09KNcN34cUDNl71aGFHxf8IAmej+0n8Chfwf7rA3imHCwgJ/GpWgmx75Rh5CYTS+c6T0D4oNcZp8QdbM6o+CyFuePdzc/xiskxh+26xUbea1AQd+fMaNTJrYffGhjZaXjEYgGaIVctIUyUiytdrCNl5H8TskHiq6GyUPmT0Zq6ds5XuccBFztSjfbMdwkImcpRelYopb5EHQ==","s":"bVvK1JDVRD0OSl8UrmoHuTWLEVyHWO8W/6XS+vggTUDH07feYjbujdlagyhIP4daJdDJG+jzEr+UyuZVUC/yYGmh0yBgPLRfTDOg2EzGQgtdTThlHlReYZHkOwMwqO9Azf0oPg1z5EEeQ4NYRMprHtVPMl9iRlrDzsyu35iND1LeCMMhPwCLg/4U0vSMVUw0jFfdQ57JUROl6JDblgT+XtdbJTdP92u4saIlGSLzRITO42tvRX+ucTI9JODa+FcjUEpLu3XsGs0mCOQ28JXol6u0ls4OIJhI0b/EWCt1EqdhfG4JA4R44fw8a4rW3HZsuQKTeNuUq7mqWHLTdFFjeg=="}"#.to_string();
        let v3 = r#"{"e2ee":true,"v":3,"iv":"AfrwyGO4+CA5I+H1","data":"sFBLmCjO/0UBwL/DWZstNMAvPKRsxKa3/m3DX1Xa/D83JO5udQa2kVvaZNHsEmbqYoDtOESht8Uw","keys":{"u1":"e6K0Vvb4pjp7sKdv4Gb4Og+dgcs0pi2nNv1+iWvX9ZWy0H4p1VirVP553SCuTL2fB3pqpwEmliDCB5PIzv6MAkeiBhwqVnYX65et7fzmj15sbOUJmbDpuXxqAvlH/FUZ2fMrZGXFnopMmE2MLZfqxnIaMG82zFNwd3It2UPhO7KpzyzfiGo2qjOqYAeLayE9tkO+2irrwotTlZwRy2i78bSvfreaUAQ4919SPC0YzAlzM1jWB+LxstIrLONAyEoolABMT7Xn6+lCBzfiZtMsplWeETTgV/L8pnAk098Nv0G7LaSIs9F4LQtfLT0pdatbez35wALZE/ssLexc8RFrJQ==","u2":"Tg3Qo6+7YJDhs66WhhpoOgy9Hol9H0RyYk5yYtDweyPEm7FO6ecJmiCJFb27+k+C8Ut7mSCrXHB0T3KpDONdNKq+3YabC7/kBbScip6GGgbcZ1+sfJnb0uK+4gb4uYbe4xj2QSjDBEMQRDr2UCYqu+hORqSwawQpzK31j7GCsNX8ugiy00kQGrIqxXuJjP4D8GjIcE+At53f/t91QONWcBaTU9dldG6au46C/T+knN6Wp4U/nZHaB9LOlPIRr0SYZoPtlplY6fg3AyhBC6+Ba4pcaCRRRz68gH6WYyP920lWP75qpeGu3dT0QYgEHrlBUp+vpQJck42H1TC3vMHKYg=="}}"#.to_string();

        let restored = decrypt_escrowed_private_key(escrow, salt, "web-pass".to_string(), Some(pub1)).unwrap();
        assert_eq!(restored, priv1);
        assert_eq!(decrypt_message(dm.clone(), priv2.clone(), None).unwrap(), r#"{"text":"WebCrypto -> Rust parity test!"}"#);
        assert_eq!(decrypt_message(dm, priv1.clone(), None).unwrap(), r#"{"text":"WebCrypto -> Rust parity test!"}"#);
        assert_eq!(decrypt_message(v3.clone(), priv1, Some("u1".to_string())).unwrap(), r#"{"text":"WebCrypto -> Rust parity test!"}"#);
        assert_eq!(decrypt_message(v3, priv2, Some("u2".to_string())).unwrap(), r#"{"text":"WebCrypto -> Rust parity test!"}"#);
    }
}
