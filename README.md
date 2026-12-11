# Space

Space is a private social platform with a web client, backend, and native
Android client.

## Development

- `homepage/` — website client
- `backend/` — Express, TypeScript, MongoDB, and Socket.IO API
- `space-android/` — replacement native Android client
- `space-core/` — shared Rust cryptography and local cache

Start the backend from `backend/` with `npm install` and `npm run dev`. The web
client is built from `homepage/` with `npm install` and `npm run build`.

## Android builds

The Android APK is built in GitHub Actions by
[Build Space Android Client (New)](.github/workflows/build-space-android.yml).
Set the `SPACE_API_URL` repository variable or provide the `api_url` input when
manually running the workflow. The new artifact is named
`Space-Mobile-Android-New-Client`; previous Actions artifacts remain historical
and are not used by this client. Do not build or distribute a local APK.

The mobile app reuses `space-core`'s existing web-compatible RSA-OAEP/SHA-256
and AES-256-GCM message envelopes. The repository does not define a separate
interoperable AetherCipher-128 wire format, so the client does not invent one.
