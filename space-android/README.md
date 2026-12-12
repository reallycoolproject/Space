# Space Android client

This is the replacement native Android client. Its APK is built by the
`Build Space Android Client (New)` GitHub Actions workflow; do not build the
APK on a phone or as a local delivery artifact.

The workflow tests `space-core`, builds its ARM64 Android library, generates
UniFFI bindings, packages the app, and uploads a new artifact named
`Space-Mobile-Android-New-Client`. The previously uploaded APK artifact is
historical and is not used by this project.

The mobile crypto bridge must preserve the format already used by Space web:
RSA-OAEP/SHA-256-wrapped AES-256-GCM envelopes (v2 and multi-recipient v3).
The repository does not currently define a distinct interoperable
`AetherCipher-128` wire format. Introducing one without coordinated web
support would break cross-device message decryption, so the client uses the
verified existing format and keeps recovery-vault derivation separate.

Each account has one RSA keypair shared by its authorized clients. Web and
Android can restore that same private key from the account backup: the client
derives an AES-256-GCM backup key from the account password with
PBKDF2-HMAC-SHA-256 (100,000 iterations), and the backend stores the encrypted
private key, salt, and public key. A new client needs the account password and
an available backup; if an existing public key has no usable backup, clients
must ask the user to recover/import the original key rather than silently
generating a replacement. Android/Rust includes a WebCrypto compatibility
vector for this backup format.

Android can generate the website-compatible one-time recovery key and use it
to reset a forgotten password while re-encrypting the same private key for the
new password. Keep the recovery key somewhere safe; it is shown once and is
required to restore encrypted history after a password reset.

The web client keeps its working key in IndexedDB. Legacy plaintext
`localStorage`/`sessionStorage` private-key copies are migrated into IndexedDB
and removed when possible. This local browser copy is not itself password
encrypted; the password-encrypted account backup is what enables recovery on
another device.

Private chat files use a random per-file AES-256-GCM key. The uploaded file is
ciphertext; its key and IV are carried inside the existing encrypted v2/v3
message payload. The web and Android clients decrypt after download. This does
not introduce a new message-envelope version or claim the unspecified
`AetherCipher-128` wire format.

Active voice/call sessions use an Android microphone/camera foreground service
and ongoing notification while connected. Remote incoming-call and message
alerts use FCM when the Firebase Android config and backend service-account
secret below are configured.
Voice and call media uses WebRTC DTLS-SRTP transport encryption, but does not
currently provide independently verified peer identities or app-level
end-to-end encryption for calls.

Optional build and server configuration:

- `api_url` input: backend base URL for a manually dispatched build; if empty,
  the workflow uses the `SPACE_API_URL` repository variable.
- `KLIPY_API_KEY` in the backend deployment environment: authenticated mobile
  GIF searches are proxied by the server, so the provider key is not packaged
  into the APK.
- `FIREBASE_ANDROID_API_KEY`, `FIREBASE_ANDROID_APP_ID`, `FIREBASE_PROJECT_ID`,
  and `FIREBASE_SENDER_ID` repository variables: Firebase Android app config.
  Push also requires `FIREBASE_SERVICE_ACCOUNT_JSON` (or
  `FIREBASE_SERVICE_ACCOUNT_BASE64`) in the backend deployment environment.
- Optional stable signing secrets: `SPACE_ANDROID_KEYSTORE_BASE64`,
  `SPACE_ANDROID_KEYSTORE_PASSWORD`, `SPACE_ANDROID_KEY_ALIAS`, and
  `SPACE_ANDROID_KEY_PASSWORD`. Without them the workflow uses the standard
  debug signing key, suitable for testing but not seamless app updates.
