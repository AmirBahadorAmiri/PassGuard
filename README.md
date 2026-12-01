<p align="center">
  📄 Read in Persian: <a href="README.fa.md"><b>فارسی</b></a>
</p>

<p align="center">
  <img src="app/src/main/res/drawable/ic_launcher.png" width="120" title="PassKey Logo">
</p>

# PassKey (پس‌کی) 🔐
### Generate strong passwords and keep them encrypted.

**PassKey** is an offline Android password generator and vault. It creates strong random passwords, encrypts them with AES-256-GCM and the Android Keystore, and keeps them behind your fingerprint or device PIN.

---

## 📥 Download the App

Get the latest APK from the GitHub Releases page.

<p align="center">
  <a href="https://github.com/AmirBahadorAmiri/PassKey/releases/latest"><b>⬇️ Download PassKey from GitHub Releases</b></a>
</p>

---

## 🆕 What's New in v1.0.0 — First Release

The first public version focuses on a small, offline, security-first vault:

*   **Strong password generator:** choose the length and which character classes to include.
*   **Encrypted vault:** every password is encrypted at rest with a key that never leaves the Android Keystore.
*   **Encrypted backups:** export and import a passphrase-protected backup file.
*   **App lock:** fingerprint or device PIN is required to open the app.

---

## 🌟 Key Features

### 🔐 Password Generation
*   Length from 8 to 64 characters.
*   Toggle uppercase letters, lowercase letters, digits and symbols; at least one class always stays on.
*   Passwords are revealed with a typewriter animation and can be copied with one tap.

### 🛡️ Encrypted Vault
*   AES-256-GCM encryption with an Android Keystore key.
*   Room database stores only ciphertext for the password field.
*   Show, hide, copy and delete saved passwords from a separate list screen.
*   Screenshot and screen-recording protection (`FLAG_SECURE`).
*   Fingerprint or device credential lock, re-locked when the app leaves the foreground.

### 💾 Backup & Restore
*   Export a JSON backup encrypted with your own passphrase (PBKDF2-HMAC-SHA256, 600,000 iterations).
*   Import is duplicate-safe and runs in a single transaction.
*   Broken records are skipped during export instead of blocking the whole backup.

---

## 🛠 Technologies Used

PassKey is developed with current Android tools and libraries:

*   **Language:** Kotlin and Java
*   **Architecture:** Activities, RecyclerView and Room DAO
*   **Database:** Room (only the password column is encrypted)
*   **Networking:** None — the app is fully offline
*   **UI:** Material 3, RecyclerView, TelegramDialog, Logger
*   **Design:** Chakra UI inspired, Persian RTL, light and dark themes

---

## 🚀 Installation & Run Guide

1. First, clone the project from GitHub:
```bash
git clone https://github.com/AmirBahadorAmiri/PassKey.git
```
2. Open the project in Android Studio.
3. Wait for the Gradle sync to finish.
4. Run the app on a device or emulator with Android 8.0 (API 26) or newer.

---

## 📸 Screenshots

Screenshots are in Persian because the app ships with a right-to-left Persian interface.

| 🔐 Generator | 💾 Save Dialog | 📋 Saved Passwords |
|:---:|:---:|:---:|
| <img width="220" height="491" alt="Password generator screen" src="screenshots/main.png" /> | <img width="220" height="491" alt="Save password dialog" src="screenshots/save-dialog.png" /> | <img width="220" height="491" alt="Saved passwords list" src="screenshots/saved-passwords.png" /> |

---

## 👨‍💻 Developer
Developed by **Amir Bahador Amiri**
