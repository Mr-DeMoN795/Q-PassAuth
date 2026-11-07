# Q-PassAuth Cyber-Security UI/UX Redesign

A comprehensive transformation of **Q-PassAuth** into a state-of-the-art Android security suite featuring an obsidian cyber aesthetic with ruby red glowing accents, modern Android Material 3 mobile design guidelines, and the exact screen layout and features shown in the reference designs.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> The following design decisions were aligned during Phase 1 clarification:

*   **Aesthetic & Color Palette**: Deep cyber obsidian (`#0D0D12` / `#121218`) with crimson and ruby red glowing accents (`#E50914`, `#FF2A4D`, `#FF4D6D`) inspired by the cyber-security UI reference mockups.
*   **Primary Navigation**: Top segmented tabs with icons (Shield for `TOTP` and Lock for `Pass`) positioned beneath the top bar, with an animated crimson/ruby glow indicator matching the screenshots.
*   **Integrated Security Suite**:
    *   **App Lock Screen**: PIN code entry + Android BiometricPrompt (fingerprint unlock), with auto-lock timers (Immediate, 10s, 30s) and a dedicated red "Reset Lock PIN" action.
    *   **Extended Password Generator**: Multi-mode generator supporting **Password**, **Passphrase** (word-based), and **PIN** modes with character set toggles and slider controls.
    *   **Edit & Badge Support**: Edit dialogs for both TOTP accounts and stored credentials, with "Imported" badges and categorized metadata tags.

---

## 1. Overview & Core Concept

*   **What It Does**: Provides an all-in-one local 2FA authenticator (TOTP) and password vault. Generates live time-synced verification codes, secures passwords with masking and quick-copy utilities, and locks down app access behind biometric/PIN authentication.
*   **Target Audience / Persona**: Users who demand high privacy, zero-cloud data leakage, and a sleek, cutting-edge cyber-security aesthetic on Android.
*   **Key Value**: Combines offline 2FA and credential storage with high-end Android visual craft—fluid micro-interactions, responsive countdown timers, and effortless one-tap copy/search workflows.

---

## 2. User Experience & Visual Design

### 2.1 Screen Layout Breakdown (Matching Reference Screenshots)

```
┌─────────────────────────────────────────────────────────────┐
│ 7:43 🗲                           Q-PassAuth   ＋   🔑   ⚙️   │ Top App Bar (Title + Actions)
├──────────────────────────────┬──────────────────────────────┤
│          🛡️ TOTP             │           🔒 Pass            │ Top Segmented Tabs
│     ════════════════         │                              │ (Active Ruby Indicator Line)
├──────────────────────────────┴──────────────────────────────┤
│ 🔍 [ Search passwords / accounts...                      ]  │ Search Bar (Outlined Pill)
├─────────────────────────────────────────────────────────────┤
│ ┌─────────────────────────────────────────────────────────┐ │
│ │ Instagram                                     ✏️    🗑️   │ │ TOTP Account Card:
│ │                                                         │ │ - Account title & issuer
│ │  ┌──────────────┐                                       │ │ - Pill code container
│ │  │ 194157  📋   │                                 8s    │ │ - Tap to copy
│ │  └──────────────┘                           ━━━━━       │ │ - Countdown & dynamic bar
│ └─────────────────────────────────────────────────────────┘ │
│ ┌─────────────────────────────────────────────────────────┐ │
│ │ account.riotgames.com                         ✏️    🗑️   │ │ Password Card:
│ │ valorant                                                │ │ - Domain, user, badges
│ │ [ Imported ]                                            │ │ - Masked password
│ │                                                         │ │ - Show/hide eye toggle
│ │ ••••••••••••••••                           👁️   📋      │ │ - Copy button
│ │ https://account.riotgames.com/                          │ │ - URL link in accent red
│ └─────────────────────────────────────────────────────────┘ │
└─────────────────────────────────────────────────────────────┘
```

### 2.2 Visual Identity & Color System

*   **Background Surfaces**:
    *   Root Background: Obsidian Black (`#0B0C10` to `#101116`) with subtle ambient gradient glow at the top edge.
    *   Card Container: Elevated Dark Charcoal (`#16171E` / `#1C1D26`) with a 1dp subtle border (`#2A2B38`).
    *   Pill Containers & Input Fields: `#1E202B` with active ruby borders.
*   **Primary & Accent Tokens**:
    *   Primary Crimson: `#E50914` (Deep bold red)
    *   Active Ruby Accent: `#FF2A4D` (High-contrast glowing red)
    *   Secondary Neon Accent: `#FF5978` (For active tabs, progress bars, and glowing borders)
    *   Warning / Expiring Timer: `#FFAA00` to `#FF2A4D` as the 30-second TOTP window winds down.
*   **Typography & Hierarchy**:
    *   Font: Clean modern geometric typography with bold numerical monospacing for TOTP digits (`32sp`, bold, high readability).
    *   Labels & Badges: Small uppercase tracking (`11sp`, medium) inside rounded capsule chips.

### 2.3 Interactive Modals & Dialogs (from Screenshots)

1.  **Settings Dialog**:
    *   **Lock Screen Toggle**: M3 switch enabling PIN lock.
    *   **Fingerprint Unlock Toggle**: BiometricPrompt authentication.
    *   **Lock Timer Selector**: Segmented choice pill: `Immediate` | `10s` | `30s`.
    *   **Reset Lock PIN Button**: Full-width high-emphasis Crimson Red button (`#D32F2F` / `#E50914`).
    *   **Backup & Restore Button**: Subtle tinted pill button leading to the import/export sub-dialog.
2.  **Password Generator Dialog**:
    *   **Mode Segmented Control**: `Password` | `Passphrase` | `PIN`.
    *   **Length Slider**: Custom styled track with discrete step dots and live length counter (e.g. `Length: 16`).
    *   **Character Filters**: Checkbox chips for `Uppercase`, `Lowercase`, `Numbers`, and `Symbols`.
    *   **Actions**: "Close" text button and high-contrast "Generate" filled ruby button.
3.  **Add / Edit Account & Password Modals**:
    *   Dark floating bottom sheets/dialogs with rounded corners (`28dp`), clear outlined fields with active ruby focus indicators.
    *   Support editing existing items via the pencil icon on each card.
4.  **Backup and Restore Dialog**:
    *   Separated into **Export Data** (Backup file) and **Restore Data** (file picker from browser/JSON/CSV), with clean M3 buttons.

---

## 3. Key Product Decisions & Trade-Offs

*   **Top Segmented Tabs over Bottom Navigation**:
    *   *Decision*: Position the `TOTP` and `Pass` tabs directly under the top app bar with an active glow indicator.
    *   *Why*: Directly reflects the reference screenshots and allows faster one-hand switching between 2FA generation and vault lookups while keeping the full screen height available for scrolling cards.
*   **Security Architecture (Biometrics + PIN)**:
    *   *Decision*: Use Android Jetpack `BiometricManager` and `BiometricPrompt` with encrypted SharedPreferences/DataStore for PIN storage.
    *   *Why*: Protects against unauthorized physical access while maintaining an auto-lock background timer (Immediate, 10s, 30s) per user settings.
*   **Data Preservation & Backward Compatibility**:
    *   *Decision*: Retain the existing `TotpAccount`, `PasswordEntry`, `CsvStorage`, and `BackupManager` models and JSON/CSV serialization.
    *   *Why*: Ensures zero data loss, preserves export/import interoperability, and avoids breaking existing backups.

---

## 4. Technical Architecture & Component Structure

```
┌─────────────────────────────────────────────────────────────┐
│                       MainActivity                          │
│        (Window Insets, Edge-to-Edge, Lock Screen Guard)      │
└──────────────────────────────┬──────────────────────────────┘
                               │
                ┌──────────────┴──────────────┐
                ▼                             ▼
       ┌─────────────────┐           ┌──────────────────┐
       │ LockScreenView  │           │ AuthenticatorApp │
       │ (PIN/Biometric) │           │ (Main Dashboard) │
       └─────────────────┘           └────────┬─────────┘
                                              │
        ┌─────────────────────────────────────┼──────────────────────────────────┐
        ▼                                     ▼                                  ▼
┌──────────────────┐               ┌──────────────────┐              ┌────────────────────────┐
│   TopBar & Tabs  │               │   Tab Content    │              │   Security Dialogs     │
│ - Q-PassAuth     │               ├──────────────────┤              │ - SettingsDialog       │
│ - [TOTP | Pass]  │               │ 1. TotpTab       │              │ - PasswordGenDialog    │
│ - [+ , 🔑 , ⚙️]   │               │    AccountCard   │              │ - BackupRestoreDialog  │
│ - Search Field   │               │ 2. PasswordsTab  │              │ - AddEditEntryDialog   │
└──────────────────┘               │    PasswordCard  │              └────────────────────────┘
                                   └──────────────────┘
```

### 4.1 State & Flow Pipeline

1.  **Auth State**:
    *   `isLocked: StateFlow<Boolean>`: Shows PIN / Biometrics overlay if enabled and timer elapsed.
    *   `lockTimeout: StateFlow<Long>`: Background timestamp tracker triggering lock after 0s, 10s, or 30s.
2.  **TOTP Engine**:
    *   Maintains a 1-second ticker calculating `timeRemaining = 30 - ((now / 1000) % 30)`.
    *   Dynamically updates the code and the countdown bar with smooth animated progress.
3.  **Search & Filter**:
    *   Real-time keyword filtering across title, username, category, and notes in `PasswordsTab`, with clear button.

---

## 5. Implementation Phases (Upon User Approval)

1.  **Theme & Styling Overhaul**:
    *   Define Cyber Obsidian color tokens in `Color.kt` and `Theme.kt` with crimson ruby accents.
    *   Configure Edge-to-Edge (`enableEdgeToEdge()`) and safe window inset padding.
2.  **Component Upgrades**:
    *   Rebuild `AccountCard` to match screenshot with code pill, copy icon, and time progress indicator.
    *   Rebuild `PasswordCard` with masked text, show/hide eye toggle, copy icon, edit pencil, and "Imported" badge.
3.  **Dialogs & Tools**:
    *   Implement `SettingsDialog` with PIN/Biometrics toggles, timer selector, and red "Reset Lock PIN" button.
    *   Upgrade `PasswordGeneratorDialog` to support Password / Passphrase / PIN tabs and slider.
    *   Add edit support in `AddAccountDialog` and `AddPasswordDialog`.
4.  **Lock Screen & Biometric Integration**:
    *   Implement full-screen PIN entry with numeric keypad and fingerprint launcher.
5.  **Build & Compilation Verification**:
    *   Verify compilation via `compile_applet` and ensure all unit tests pass without regressions.
