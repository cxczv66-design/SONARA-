# SONARA Automated Release & In-App Update Setup Guide

SONARA ships with a permanent release keystore signing configuration, an automated GitHub Actions release pipeline (`.github/workflows/build-release.yml`), and a built-in frosted-glass self-updater (`AppUpdateManager`).

Because every GitHub release is signed by the **exact same keystore certificate**, Android verifies upgrades seamlessly and preserves all user data—including offline downloads, Room playlists, liked tracks, and Equalizer/Language settings.

---

## 1. Generate Your Permanent Release Keystore

Run this command **once** on your machine and store the generated `.keystore` file safely (never commit it to Git — `*.keystore` and `*.jks` are already in `.gitignore`):

```bash
keytool -genkey -v \
  -keystore release.keystore \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

> **Important:** Keep `-alias upload` because `app/build.gradle.kts` (`signingConfigs.release`) uses `keyAlias = "upload"`.

Verify the certificate fingerprints (SHA-1 and SHA-256) at any time with:

```bash
keytool -list -v -keystore release.keystore -alias upload
```

---

## 2. Convert Keystore to Base64

Encode `release.keystore` into a single-line Base64 string so it can be stored as a GitHub Actions secret:

- **Linux:**
  ```bash
  base64 -w 0 release.keystore > release.keystore.b64
  ```
- **macOS:**
  ```bash
  base64 -i release.keystore | tr -d '\n' > release.keystore.b64
  ```
- **Windows (PowerShell):**
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("release.keystore")) | Set-Content release.keystore.b64
  ```

Delete `release.keystore.b64` after copying its contents into GitHub Secrets.

---

## 3. Add GitHub Repository Secrets

In your GitHub repository, go to **Settings -> Secrets and variables -> Actions -> New repository secret** and add:

| Secret Name | Value |
| :--- | :--- |
| `KEYSTORE_BASE64` | Single-line Base64 contents of `release.keystore` |
| `KEYSTORE_PASSWORD` | Store password chosen when generating `release.keystore` |
| `KEY_ALIAS` | `upload` |
| `KEY_PASSWORD` | Key password chosen when generating `release.keystore` |

---

## 4. Point SONARA to Your Repository (`UPDATE_CHECK_URL`)

Open `gradle.properties` and replace `YOUR_GITHUB_USERNAME` with your GitHub username or organization name:

```properties
SONARA_UPDATE_CHECK_URL=https://raw.githubusercontent.com/YOUR_GITHUB_USERNAME/SONARA/main/version.json
```

> **Security Note:** Do **not** add `UPDATE_CHECK_URL` to `.env` or `.env.example` — `.env` is reserved for private API secrets, whereas `version.json` is a public read-only endpoint.
>
> GitHub Actions also automatically injects `https://raw.githubusercontent.com/<owner>/<repo>/main/version.json` at release build time if `gradle.properties` still contains the `YOUR_GITHUB_USERNAME` placeholder.

---

## 5. Triggering Automated Releases

The workflow (`.github/workflows/build-release.yml`) runs automatically on:
1. **Push to `main`** (ignores edits to `version.json` and `*.md` to prevent loops).
2. **Git tag push matching `v*`** (e.g., `git tag v1.0.2 && git push origin v1.0.2`).
3. **Manual `workflow_dispatch`** in the GitHub Actions tab, with optional `version_name` and `release_notes` inputs.

Each release build automatically:
- Increments `versionCode` strictly above `version.json` and passes `-PversionCode=... -PversionName=...` to Gradle.
- Decodes `KEYSTORE_BASE64`, signs `app-release.apk` with R8 minification enabled, and verifies the certificate with `apksigner`.
- Publishes `SONARA-v<version>.apk` to GitHub Releases.
- Updates and commits `version.json` back to `main` (`[skip ci]`) after `git pull --rebase`.

---

## 6. How In-App Updates Work

- **Silent Startup Check:** Once on app launch (only when internet connectivity is available and `UPDATE_CHECK_URL` is configured without placeholders), SONARA fetches `version.json`.
- **Update Notification:** When a newer release is detected, SONARA posts a notification on the dedicated `sonara_updates` channel that opens the in-app update dialog directly when tapped.
- **Manual Check:** Tapping **About SONARA** in Settings checks for updates immediately and displays the current installed version (`versionName` & `versionCode`).
- **Seamless Frosted-Glass Installer:** When `remote.versionCode > BuildConfig.VERSION_CODE`, SONARA displays a frosted-glass update prompt with the changelog, downloads the signed APK with live `0%–100%` progress, guides Android's "Allow App Installs" permission if needed, and installs directly over the existing app via `FileProvider`.

---

## 7. Enabling "Continue with Google" (Google Sign-In Setup)

SONARA supports both instant **Guest Mode** (`Get Started`) and native **Google Sign-In** via Jetpack `CredentialManager`. To enable Google Sign-In on your signed release APKs:

1. **Get Your Release Keystore SHA-1 Fingerprint:**
   ```bash
   keytool -list -v -keystore release.keystore -alias upload
   ```
   Copy the **SHA-1** fingerprint from the output.

2. **Create OAuth Credentials in Google Cloud Console:**
   - Open **Google Cloud Console -> APIs & Services -> Credentials** (and configure the **OAuth consent screen** if not already done).
   - Create an **Android** OAuth 2.0 Client ID:
     - **Package name:** `com.aistudio.sonara.v7k2mp`
     - **SHA-1 certificate fingerprint:** paste your `release.keystore` SHA-1 (and optionally a second Android OAuth client for your debug keystore SHA-1).
   - Create a **Web application** OAuth 2.0 Client ID and copy its **Client ID** (ending in `.apps.googleusercontent.com`).

3. **Configure `google_web_client_id`:**
   Paste the Web application Client ID into `app/src/main/res/values/strings.xml`:
   ```xml
   <string name="google_web_client_id" translatable="false">YOUR_WEB_CLIENT_ID.apps.googleusercontent.com</string>
   ```

> **Note:** Until `google_web_client_id` is configured, SONARA gracefully informs the user and keeps **Get Started (Guest Mode)** working seamlessly offline and online.

