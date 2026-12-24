# Sonil

A local-first Android app: share a link from any app and it appears as a Pinterest-style preview tile. No account, no analytics, no tracking, and no cloud unless you opt into the encrypted Google Drive backup. Liquid-glass UI with a floating pill navigation bar and a full Appearance & Motion settings screen.

The launcher icons and notification glyph were supplied by the project owner; see [NOTICE](NOTICE) for attribution.

## What it does

- **Share to save.** Android's share sheet sends `text/plain` links (plus captions) straight into Sonil. Paste a link with **+** as well. The first URL in shared text is extracted, normalised and de-duplicated.
- **Real previews when possible.** A Shelf-style direct fetch (WhatsApp then desktop User-Agent, 5s timeouts, text/html only) is tried FIRST for metadata and the image. If it cannot supply an image, the current Open Graph / Twitter-card mobile and crawler retries run. Instagram author/caption parsing follows PostVault. YouTube and Reddit have fast paths. See [docs/RECON-SHELF.md](docs/RECON-SHELF.md).
- **Images stay on the device.** The preview image is downloaded, re-encoded as WebP (max 1080 px), stored in app-private storage with a blurhash, and never referenced by its expiring remote URL again.
- **Graceful fallbacks.** If a login wall or empty tags block the preview, Sonil shows a generated tile with **Refetch image** and **Add custom image** actions. An opt-in proxy template is available in Settings for the hard cases.
- **Organise.** Important, archived, tags, collections, notes, search (SQLite FTS), and reminders with notifications.
- **Appearance & Motion.** Five glass presets, five motion styles, transition picker, animation speed, haptics, hold-to-preview delay/effect, reduce-transparency/reduce-motion, low-end device mode and an FPS overlay.
- **Privacy controls.** Full on-device encryption, offline mode, a network-transparency log of every host contacted, biometric lock, and passphrase-encrypted ZIP backup/export/import (plus an optional encrypted Drive backup).
- **Desktop access (off by default).** Start a private HTTPS server on the phone and open the library in a desktop browser over the same Wi-Fi, a phone hotspot, or USB tethering — no internet or account needed. A 6-digit PIN and your approval on the phone are required; the browser warns about the self-signed certificate (compare the fingerprint shown on both). Full details below.

> Honest limit: no account-free method can fetch previews for private accounts, login-walled posts, or content a platform deliberately hides from link-preview requests. Sonil reduces failures with extra fallbacks and manual images, but cannot guarantee a real image for every link.

## Privacy guarantees

1. No account is required. Sign-in is used only if you enable the optional Google Drive backup.
2. No analytics, crash reporters, ads, or third-party SDKs that phone home.
3. All data is stored on-device, encrypted at rest. There is no developer-run server; the only possible cloud copy is the encrypted Drive backup you enable yourself.
4. The only network traffic is fetching pages you save (and optionally an image from that page), plus Drive requests when you enable Drive backup. Every host is logged in **Settings → Network transparency**; **Offline mode** disables fetches entirely.
5. Tracking parameters (`utm_*`, `fbclid`, `igsh`, …) are stripped from saved URLs.
6. Android cloud auto-backup is disabled (`allowBackup=false`), cleartext traffic is denied, no cookies are stored, and redirects are capped.

`INTERNET` is declared because link previews require it. This is compensated for by the transparency log, Offline mode, and the rule that no traffic happens unless a link is being fetched. An optional third-party proxy is off by default with a clear warning.

Local network access is a separate, explicit action (see below); it never contacts the internet and is never enabled automatically.

## Desktop access (local web companion)

**Settings → Laptop access.** Nothing listens until you flip the switch. The phone generates a self-signed certificate (EC P-256, valid one year) and a new 6-digit PIN each time the server starts, then serves an offline web app over HTTPS on port 8443. Open one of the shown `https://…` addresses in a desktop browser on the same Wi-Fi, a phone hotspot, or USB tethering. The browser warns about the unknown certificate on first visit: compare the fingerprint shown in the browser with the one on the phone, then continue. Enter the PIN and approve the browser on the phone; a session cookie and CSRF token protect all further requests.

Security rules: only private IPv4 connections are accepted (Wi-Fi/hotspot/USB), cellular interfaces are never used, the session is `Secure`/`HttpOnly`/`SameSite=Strict`, host and Origin are checked to prevent DNS-rebinding, no CORS headers are sent, the page is served with a strict CSP and no external requests, and there are request-size, concurrency and rate limits. The private vault and sensitive previews are never served unless explicitly unlocked for the session. A foreground notification shows the address and a Stop button; the server also stops after idle time or when the network disappears. All local connections are recorded in the activity list.

Connection modes: same Wi-Fi (recommended), phone hotspot, an app-created local-only Wi-Fi hotspot (where the phone supports it; needs nearby-Wi-Fi/location permission), and USB tethering. Numeric addresses are always shown; `savelin.local` name discovery is best-effort and may not work on every network. For a zero-setup stopgap, `scrcpy` (Apache-2.0) can mirror and control the phone screen over USB or LAN — that is a tool, not a Sonil feature.

The web app is a small Vite + TypeScript + Preact bundle built in CI and shipped inside the APK (`web/`). Dependencies and licences are listed in `web/package.json`; no runtime requests leave the browser tab.

## Architecture

Kotlin, Jetpack Compose, Material 3, MVVM/UDF, single activity. Modules:

| Module | Purpose |
| --- | --- |
| `app` | Screens, share target, WorkManager workers, alarms, backup, DI-free ViewModels |
| `backdrop` | Vendored Kyant0 liquid-glass backdrop library (Apache-2.0) |
| `core-ui-glass` | Glass design system, motion engine, aurora wallpaper, tabs, buttons, overlays |
| `core-data` | Room entities/DAOs/FTS, encrypted DataStore settings, repositories |
| `core-network` | URL normaliser, platform detection, resolvers, image store + blurhash |
| `core-crypto` | Keystore-wrapped master key, HKDF subkeys, AES-GCM file/passphrase envelopes, recovery keys |
| `sync` | Google Drive sign-in and Drive REST client |

Storage is SQLCipher-encrypted Room + FTS4; settings are an encrypted DataStore Preferences file; images are WebP files sealed with AES-GCM in app-private storage. Fetching runs in WorkManager; reminders use AlarmManager + notifications.

## Build (GitHub Actions only)

The developer machine is low-end; **never build locally**. Every lint, test and packaging step runs in [`.github/workflows/android.yml`](.github/workflows/android.yml):

- `check` — `lintDebug testDebugUnitTest`.
- `build` — a single universal release APK (`-Pabi=universal`). The build retries transient Maven 429s.
- `release` — on `v*` tags only, publishes the universal APK with a generated release body containing its size, SHA-256 checksum, and a grouped changelog.

The Gradle wrapper (Gradle 9.8.2) and all dependency versions are pinned in `gradle/libs.versions.toml`. Compile SDK 37, min SDK 29, Java 21 in CI (toolchain 17 bytecode).

### Signing

Release builds are signed in CI with a keystore supplied through repository secrets:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | base64 of the release `.jks` |
| `KEYSTORE_PASSWORD` | store password |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key password |

The keystore itself lives in the untracked `secrets/` directory and is **never committed**. Without these secrets the release build fails, unless an unsigned test build is explicitly requested with `workflow_dispatch` and `allow_unsigned`; such a build is not suitable for distribution.

### Encryption at rest

All persistent app data is encrypted on device with a hardware-backed key:

- The Android Keystore holds a non-exportable AES-256-GCM key (alias `sonil.master.v1`, StrongBox when available). It wraps a random 32-byte master key stored in `filesDir/keys/master.bin`.
- Purpose subkeys are derived with HKDF-SHA256: the Room database (SQLCipher), images/favicons/blur previews/desktop TLS key (AES-GCM per file with a path-bound AAD), settings (encrypted DataStore serializer), and WorkManager link-fetch payloads.
- Existing installs migrate once. The plaintext database is exported into SQLCipher and verified (integrity check + row counts) before the swap; media files are sealed in place; the old plaintext settings file is copied and only then deleted. A crash keeps the originals and retries on the next launch.
- Android cloud auto-backup stays disabled (`allowBackup=false`), and Coil's disk cache is off so decoded previews never persist as plaintext.

### Backup, export and recovery

**Settings → Backup and export** writes a ZIP (bookmarks, settings, library, images) inside a passphrase-protected AES-256-GCM envelope (PBKDF2-HMAC-SHA256, 310k iterations, salt and IV in the header). Encryption is on by default and the recovery key is prefilled when one exists; saving a plaintext ZIP requires an explicit confirmation. Import detects the header: an encrypted file needs the passphrase or recovery key and fails cleanly on a wrong one, while an old plaintext ZIP can still be imported after an explicit warning.

### Google Drive backup (optional)

**Settings → Google Drive backup** can keep a daily encrypted snapshot in Drive's private `appDataFolder`:

1. Tap Google Drive and sign in. The app requests only the `drive.appdata` scope.
2. The first backup generates a 32-byte recovery key, shows it as a grouped Base32 phrase, and stores it wrapped by the Keystore key. Save it: a backup cannot be restored on another device without it.
3. Backups run daily through WorkManager (Wi-Fi only by default) while a valid, short-lived Drive token exists. Authorization is opportunistic: a daily check plus a run when the app opens after a recent sign-in. Android Google sign-in does not give the app refresh tokens, so when the token expires, sign in again from the Drive section to resume backups.
4. The newest 7 snapshots are kept. **Restore latest backup** downloads the newest file and merges it into the library after you enter the recovery key.

#### Drive OAuth setup

Sign-in uses an **Android** OAuth client, so no client id is stored in the app. Google matches the client by package name plus the SHA-1 of the certificate that signed the installed APK, so every signing key you install must be registered:

1. In the Google Cloud console, create or select a project and enable the **Google Drive API** (APIs & Services -> Library).
2. Configure the **OAuth consent screen**: add the scope `https://www.googleapis.com/auth/drive.appdata`. While the app is in *Testing*, add every Google account that will sign in as a **test user**; otherwise sign-in is blocked at the consent step.
3. Create an **Android** OAuth client (Credentials -> Create credentials -> OAuth client ID -> Android) with package name `com.pinfold.app` and the SHA-1 of each signing key:
   - release key: CI prints it in the "Print signing fingerprint" step (`keytool -list -v`);
   - debug key: `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android`;
   - Play-distributed builds: the Play App Signing certificate.
4. In the app, open **Settings -> Google Drive backup**: the Drive card shows the running APK's package name and SHA-1 under **APK identity for OAuth** (tap to copy). Register exactly that pair. A rebuild signed with a different key needs its SHA-1 added to the OAuth client.
5. If an old error persists, remove the app's Google account consent (Google account -> Security -> Third-party access) and sign in again.

The Drive card reports the real status code the device returned:

| Code | Meaning | Fix |
|------|---------|-----|
| `10` | Developer error: this APK's package name / SHA-1 is not a registered Android OAuth client | Add the SHA-1 shown in the app to the OAuth client |
| `7` | No network connection | Reconnect and retry |
| `403` | Drive API or the requested scope is not available to the project/account | Enable the Drive API, add the `drive.appdata` scope, add the account as a test user |
| `12501`, `16` | Sign-in/consent was cancelled or could not start: the user backed out, the consent screen failed, or the SHA-1 / test-user setup is wrong | Confirm this APK's SHA-1 is on the Android OAuth client and the account is a test user while the app is in Testing, then tap Google Drive and approve. File-picker export (below) needs none of this |

Drive backup and restore use only the `drive.appdata` scope: the app can see nothing outside its own hidden app-data folder.

#### Saving a backup to Drive without sign-in

**Settings -> Google Drive backup -> Save backup to Drive (no sign-in)** opens Android's system file picker (Storage Access Framework) with the same encrypted backup ZIP as **Backup and export**; pick the Google Drive provider as the destination. This path needs **no Google Cloud project, OAuth client, consent screen or Google sign-in**, only the Google Drive app installed on the device. The steps and OAuth setup above are required only for automatic Drive backup and in-app restore.

## Install

Download the universal APK from the Releases page; it works on every supported device. Verify with `sha256sum savelin-*.apk` against the checksum in the release notes.

## Licences and references

See [`NOTICE`](NOTICE) and [`third_party/`](third_party/) for Artefact (MIT/Apache-2.0), AndroidLiquidGlass (Apache-2.0), PostVault (MIT), Shelf (GPL-3.0, method study only) and Android-Link-Preview (MIT, attribution only) licences. Design and motion findings are in [`docs/RECON.md`](docs/RECON.md); the PostVault study is in [`docs/POSTVAULT.md`](docs/POSTVAULT.md) and [`docs/POSTVAULT-RECON.md`](docs/POSTVAULT-RECON.md); the Shelf study is in [`docs/RECON-SHELF.md`](docs/RECON-SHELF.md).
