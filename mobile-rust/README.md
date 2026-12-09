# Space Android App (Rust + Tauri v2 Mobile)

This workspace provides the **Rust mobile core (`space_mobile_core`)** and **Tauri v2 Android configuration** targeting **Android 8.0 (`minSdk 26`) through Android 16/17 (`targetSdk 36`, predictive back + edge-to-edge safe areas)**.

It connects to the **exact same Node.js + MongoDB backend** as the web app, with full mobile touch UX (bottom navigation dock: **Chats, Friends, Active, Alerts, You**, edge-to-edge insets, and an in-app **Server URL** switcher on the sign-in screen).

---

## Current Machine Tooling Check

* **Installed:** `rustc 1.98.1`, `cargo 1.98.1` (`x86_64-pc-windows-gnu`)
* **Needed to compile `.apk` on Windows:**
  1. **JDK 17 or 21** (current Java on this PC is Java 8 `1.8.0_491`)
  2. **Android Studio (SDK Platform 35/36, Build-Tools, NDK r26+)** with `ANDROID_HOME` & `NDK_HOME` env vars
  3. **Rust Android targets:**
     ```powershell
     rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
     ```

---

## Option A: Run & Test Android `.apk` WITHOUT Hosting or a Domain

1. **Install Tauri CLI & initialize Android:**
   ```powershell
   cargo install tauri-cli --version "^2"
   # Copy tauri-android/tauri.conf.json into homepage/src-tauri/ after running:
   cd homepage
   cargo tauri init
   cargo tauri android init
   ```
2. **Copy `mobile-rust/tauri-android/AndroidManifest.xml` permissions** (`RECORD_AUDIO`, `CAMERA`, `POST_NOTIFICATIONS`, `usesCleartextTraffic="true"`, `enableOnBackInvokedCallback="true"`) into `homepage/src-tauri/gen/android/app/src/main/AndroidManifest.xml` and set `targetSdk = 36` in `build.gradle.kts`.
3. **Build debug `.apk`:**
   ```powershell
   cargo tauri android build --apk
   ```
4. **Connect your phone with USB Debugging (`adb reverse`):**
   ```powershell
   adb reverse tcp:3000 tcp:3000
   adb install -r src-tauri/gen/android/app/build/outputs/apk/universal/release/app-universal-release.apk
   ```
   Inside the Space app on your phone, it defaults to `http://127.0.0.1:3000` (which tunnels straight over USB to your PC!). Or tap **Server URL** on the Sign In screen to enter your PC's Wi-Fi IP (`http://192.168.x.x:3000`) or a free **Cloudflare Quick Tunnel** (`cloudflared tunnel --url http://localhost:3000`).

---

## Option B: Public Release (Hosting + Domain)

1. Build the frontend pointing to your production domain:
   ```powershell
   $env:VITE_API_URL="https://api.yourdomain.com"
   npm --prefix homepage run build
   ```
2. Set `android:usesCleartextTraffic="false"` in `AndroidManifest.xml`.
3. Build signed `.aab` / `.apk`:
   ```powershell
   cargo tauri android build
   ```
