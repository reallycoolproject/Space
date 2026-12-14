# Space Android client

This is the replacement native Android client. Its APK is built by the
`Build Space Android Client (New)` GitHub Actions workflow; do not build the
APK on a phone or as a local delivery artifact.

The workflow tests `space-core`, builds its ARM64 Android library, generates
UniFFI bindings, packages the app, and uploads a new artifact named
`Space-Mobile-Android-New-Client`. The previously uploaded APK artifact is
historical and is not used by this project.

For LAN testing, run the backend on the development PC and enter its reachable
Wi-Fi address and port in the app's Server URL field (for example,
`http://192.168.1.8:3000`). Do not use `127.0.0.1` on a physical phone: it points
back to the phone. The Actions workflow can build with a blank `api_url`; the
backend URL can then be entered at login. Keep the phone and PC on the same
trusted Wi-Fi network and allow the backend port through the PC firewall.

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

Account settings include server-backed presence and custom activity, privacy
controls, friend nicknames/removal, account-data export, and account deletion.
Favorite GIFs are synchronized through the existing account API and are
available from the chat GIF picker. Account export contains the profile fields
and local app preferences currently exposed by the website export; it is not
a full archive of messages or server data.

Android users can create support tickets, view their ticket history, reply
with attachments, and reopen resolved tickets. Staff ticket administration
remains website-only. Ticket content and uploads are stored for support staff
and are not end-to-end encrypted.

The profile screen supports the website's expiring status notes, including
text, emoji, GIF URLs, custom durations, and deletion. Existing custom emoji
and legacy song attachments are retained when editing a note.

The profile editor also syncs pronouns and the website-compatible two-color
identity-card gradient. Space administration includes category permission
overwrites and syncing them to channels, channel/category ordering, ownership
transfer, and revoking Space-wide or channel invites where the account has the
required permissions. Managers can also change the Space icon/banner, manage
custom emoji and stickers, and edit member nicknames when their roles permit
it. The app does not offer a server-side content filter for E2EE messages,
because the server cannot inspect their contents. Appearance settings include
the 16 built-in palettes and a locally saved custom background, panel, and
accent palette; the web Theme Studio's wallpapers, font selection, and
per-chat styling are not yet available on Android.

When the Space owner enables sharing encrypted history with new members, the
Android client re-wraps eligible v3 message keys for the joining member and
sends the wrapped keys to the existing Space history-sharing API. Messages
that are legacy/plaintext, inaccessible to the target, or lack a usable source
key are not made readable by this process; members without a public
encryption key are reported to the owner.

The web client keeps its working key in IndexedDB. Legacy plaintext
`localStorage`/`sessionStorage` private-key copies are migrated into IndexedDB
and removed when possible. This local browser copy is not itself password
encrypted; the password-encrypted account backup is what enables recovery on
another device.

Private chat files use a random per-file AES-256-GCM key. Android supports up
to five files on one message. The uploaded files are ciphertext; their keys
and IVs are carried inside the existing encrypted v2/v3 message payload. The
web and Android clients decrypt after download. This does not introduce a new
message-envelope version or claim the unspecified `AetherCipher-128` wire
format.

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
