# Q-PassAuth

A secure, offline TOTP (Time-based One-Time Password) authenticator app for Android, built with Kotlin and Jetpack Compose.

![TOTP](https://ik.imagekit.io/clvzfqdyy/TOTP.png?updatedAt=1754099646756)
![](https://ik.imagekit.io/clvzfqdyy/Pass.png?updatedAt=1754099646750)
![](https://ik.imagekit.io/clvzfqdyy/Pass2.png?updatedAt=1754099646688)
![](https://ik.imagekit.io/clvzfqdyy/Pass3.png?updatedAt=1754099646843)

## Features

- **Offline Operation**: No internet connection required - works completely offline
- **TOTP Generation**: Generates 6-digit codes using RFC 6238 standard
- **30-Second Refresh**: Codes update every 30 seconds with countdown timer
- **Local Storage**: All accounts stored securely in local CSV file
- **Manual Entry**: Add accounts by entering account name, secret key, and optional issuer
- **Modern UI**: Clean, Material Design 3 interface built with Jetpack Compose
- **Password Manager**: Store and manage passwords with categories and notes
- **Password Generator**: Generate secure passwords, passphrases, and PINs
- **Backup & Restore**: Export/import data in JSON and CSV formats

## Technical Details

### Architecture
- **Language**: Kotlin
- **UI Framework**: Jetpack Compose
- **Architecture Pattern**: MVVM with ViewModel
- **Storage**: Local CSV file in app's internal storage
- **TOTP Implementation**: Custom implementation following RFC 6238

### Security Features
- No network permissions required
- All data stored locally on device
- Base32 secret key validation
- HMAC-SHA1 algorithm for TOTP generation

### File Structure
```
Q-PassAuth/
├── .gitignore
├── README.md
├── LICENSE
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml
│   │   │   ├── java/com/qpassauth/
│   │   │   │   ├── MainActivity.kt
│   │   │   │   ├── ui/
│   │   │   │   ├── data/
│   │   │   │   ├── utils/
│   │   │   │   └── viewmodel/
│   │   │   └── res/
│   │   │       ├── layout/
│   │   │       ├── values/
│   │   │       └── drawable/
├── build.gradle (project level)
├── app/build.gradle (module level)
└── docs/
    ├── ARCHITECTURE.md
    ├── FEATURES.md
    └── UI_DESIGN.md

```

## Usage

### TOTP Authentication
1. Add TOTP accounts manually by entering account name, secret key, and optional issuer
2. View generated 6-digit codes that update every 30 seconds
3. Monitor countdown timer for code refresh

### Password Management
1. Store passwords with titles, usernames, URLs, notes, and categories
2. Show/hide passwords with toggle button
3. Copy passwords to clipboard
4. Generate secure passwords using the built-in generator

### Password Generator
1. Choose between Password, Passphrase, or PIN generation
2. Configure length and character types for passwords
3. Set word count for passphrases
4. Set length for PIN codes
5. Copy generated passwords to clipboard
6. Use generated passwords directly in password entries

### Backup & Restore
1. Export data in JSON or CSV format
2. Import data from JSON format
3. Create encrypted backups with password protection
4. Restore from encrypted backups

## Building the App

### Prerequisites
- Android Studio Hedgehog or later
- Android SDK 33 or higher
- Kotlin 2.0.21

### Build Steps
1. Clone the repository
2. Open in Android Studio
3. Sync Gradle files
4. Build and run on device or emulator

```bash
./gradlew build
./gradlew installDebug
```

## Security Notes

- This app is designed for offline use only
- No data is transmitted over the network
- Secret keys are stored in plain text in local CSV file
- Consider device security (screen lock, encryption) for additional protection

## Testing

The app includes unit tests for core functionality:
- TOTP code generation
- CSV storage operations
- Data validation

Run tests with:
```bash
./gradlew test
```

## License

This project is open source and available under the MIT License.

## Contributing

Contributions are welcome! Please feel free to submit pull requests or open issues for bugs and feature requests. 
