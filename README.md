# Offline Password Manager

An Android password manager and 2FA (TOTP) authenticator built with Kotlin and Jetpack Compose (Material Design 3). Store passwords and 2FA codes locally on-device, autofill logins across Android apps and browsers, export/import across major password managers, and optionally sync backups to your private Google Drive `appDataFolder`.

---

## Features

### Password Vault & 2FA Authenticator
- **Passwords & 2FA in One Place:** Swipe between **Passwords** and **2FA Codes** via a horizontal pager and floating glassmorphic bottom dock.
- **RFC 6238 TOTP Generator:** Generates 6-digit HMAC-SHA1 codes with a 30-second countdown timer and Base32 secret decoding (`otpauth://` URI support included).
- **Instant Search & Multi-Select Actions:** Search passwords across titles, usernames, URLs, notes, and categories; search 2FA accounts by name or issuer. Long-press to bulk-share formatted credentials or bulk-delete with **Undo** support.
- **Built-in Password Generator:** Generate customizable random passwords (length, uppercase, lowercase, numbers, symbols), multi-word passphrases, or numeric PINs directly from the creation sheet.

### Android System AutoFill
- **System-Wide AutoFill Service (`QPassAuthAutofillService`):** Automatically matches saved logins by web domain (for browsers/WebViews) and package name (for native Android apps).
- **Auto-Capture New Logins:** Prompts to save newly entered usernames and passwords (`SaveInfo`).
- **Lock-Protected Autofill (`AutofillAuthActivity`):** Requires PIN or biometric verification before filling credentials when App Lock is enabled.

### Security & Personalization
- **App Lock & Biometrics:** Optional Master PIN lock screen with fingerprint/biometric unlock (`androidx.biometric`) and configurable Auto-Lock Timeout (`Immediate`, `30 seconds`, `1 minute`, `5 minutes`), plus an instant **Lock Vault Immediately** action.
- **Dynamic Theme Color Picker:** Full-spectrum hue slider in Settings to customize the app's accent color and ambient gradient (with one-tap reset to the default Cherry Red).

### Universal Backup, Import & Cloud Sync
- **Local Exports:**
  - **JSON** (native vault + Bitwarden/KeePassXC-compatible `items` array)
  - **Universal CSV** (`title,url,username,password,notes,totp,category`)
  - **Bitwarden CSV** (including `otpauth://` TOTP URIs)
- **Universal Imports:** Automatically detects and imports backups from:
  - Offline Password Manager (JSON / CSV)
  - Bitwarden (JSON / CSV)
  - Aegis Authenticator, 2FAS Authenticator, andOTP, Proton Pass (JSON / CSV)
  - Google Chrome, 1Password, KeePass / KeePassXC, LastPass, Dashlane, Firefox, and Apple Safari (CSV)
- **Google Drive Cloud Backup (Optional):**
  - Connects via Google Identity (`AuthorizationClient` / `GoogleSignIn`) using the private `https://www.googleapis.com/auth/drive.appdata` scope.
  - Stores `vault_backup.json` in your hidden, app-private Google Drive `appDataFolder` (with fallback decryption support for legacy `vault_backup.enc` backups).
  - Supports manual **Backup Now**, **Restore** (merges without overwriting existing records), empty-vault overwrite protection, and scheduled background backups (**Off**, **Daily**, **Weekly**, **Monthly**) via AndroidX `WorkManager`.

---

## Tech Stack

| Component | Details |
| :--- | :--- |
| **Language** | Kotlin `2.0.21` |
| **UI Framework** | Jetpack Compose + Material Design 3 (Compose BOM `2024.09.00`) |
| **Architecture** | MVVM (`AuthViewModel` + `StateFlow`) |
| **SDK Targets** | `minSdk 33` · `targetSdk 36` · `compileSdk 36` · Java 11 |
| **Local Storage** | On-device CSV files (`passwords.csv`, `totp_accounts.csv`) + `SharedPreferences` |
| **Background Sync** | AndroidX `WorkManager` (`DriveBackupWorker`) |
| **Authentication & Drive** | `play-services-auth` (`AuthorizationClient`, `GoogleSignIn`, `GoogleAuthUtil`) + Drive REST API v3 |
| **Image Loading & JSON** | `Coil` (`2.6.0`), `Gson` (`2.10.1`) |

---

## Permissions

Declared in `app/src/main/AndroidManifest.xml`:
- `android.permission.USE_BIOMETRIC` — Fingerprint / biometric vault unlock and autofill verification.
- `android.permission.INTERNET` — Google Sign-In profile lookup and Google Drive `appDataFolder` backup/restore.
- `android.permission.ACCESS_NETWORK_STATE` — Network availability constraints for scheduled `WorkManager` backups.
- `android.permission.BIND_AUTOFILL_SERVICE` — System service binding for `QPassAuthAutofillService`.

---

## Project Structure

```text
app/src/main/java/com/example/athu/
├── MainActivity.kt                  # Main UI shell, Pager, Floating Dock, Sign-In & File launchers
├── data/
│   └── TotpAccount.kt               # Data models: TotpAccount, PasswordEntry, BackupData
├── service/
│   ├── QPassAuthAutofillService.kt  # Android AutofillService & credential capture
│   └── AutofillAuthActivity.kt      # PIN/Biometric prompt for locked autofill requests
├── ui/
│   ├── AuthViewModel.kt             # Vault state, PIN lock, theme color, local & Drive sync logic
│   ├── components/                  # Compose screens, cards, PIN lock, password sheet, settings
│   └── theme/                       # Color, Theme, Typography, and custom AppIcons
└── util/
    ├── BackupManager.kt             # Local export/import coordinator
    ├── UniversalBackupHandler.kt    # Multi-format JSON & CSV parsers/exporters
    ├── CsvStorage.kt / CsvUtils.kt  # Local CSV persistence & RFC-4180 CSV handling
    ├── GoogleDriveClient.kt         # OAuth token retrieval & Drive v3 AppData REST client
    ├── DriveBackupWorker.kt         # Periodic WorkManager cloud backup worker
    ├── DriveBackupPreferences.kt    # Cloud sync settings & account metadata storage
    ├── DriveCryptoManager.kt        # Legacy .enc backup decryption support
    ├── PasswordGenerator.kt         # Random password, passphrase, and PIN generator
    └── TotpGenerator.kt             # RFC 6238 HMAC-SHA1 TOTP generator & Base32 decoder
