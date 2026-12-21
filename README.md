<div align="center">

<img src="assets/nexus-chat-logo.png" alt="Nexus Chat logo" width="160" />

# Nexus Chat

**Connect • Chat • Belong**

A modern, real-time Android messaging app built with **Kotlin**, **Jetpack Compose** and **Firebase**.

<br />

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Firebase](https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](https://firebase.google.com)

[![Download APK](https://img.shields.io/badge/Download-APK%20v2.1-16A34A?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Obaidur-Rubayet/NexusChat/releases/latest)
[![App Check](https://img.shields.io/badge/App%20Check-reCAPTCHA%20Enterprise-00C2A8?style=for-the-badge&logo=googlecloud&logoColor=white)](https://firebase.google.com/docs/app-check)
[![Version](https://img.shields.io/badge/Version-2.1-2563EB?style=for-the-badge)](https://github.com/Obaidur-Rubayet/NexusChat/releases/latest)
[![Rules Tests](https://img.shields.io/badge/Rules%20Tests-29%20passing-16A34A?style=for-the-badge&logo=firebase&logoColor=white)](firestore.test.js)
[![Status](https://img.shields.io/badge/Status-Active%20Development-F59E0B?style=for-the-badge)](#-roadmap)

</div>

---

## ✨ Overview

**Nexus Chat** is a fast, privacy-conscious chat app for Android. It pairs a clean Material 3 interface with real-time Firebase Firestore sync, so messages, presence and conversation lists update instantly across devices.

- ⚡ **Real-time** — instant messaging, presence and read state powered by Cloud Firestore.
- 🛡️ **Hardened** — Firebase App Check (reCAPTCHA Enterprise) enforced for Auth & Firestore, with strict membership and blocking rules.
- 🎨 **Polished** — Jetpack Compose UI with light/dark themes, in-app banners and rich message actions.

---

## 📱 Features

| Area | What you get |
|---|---|
| 💬 **Direct chats** | One-to-one conversations with any registered user |
| 👥 **Group chats** | Create groups, add/remove members, group admins, leave or delete |
| ⚡ **Real-time sync** | Live messages and conversation list via Firestore listeners |
| 🧩 **Rich messages** | Reply, react, edit, forward, pin, delete for me / everyone |
| 🖼️ **Media** | Image sharing and voice notes |
| ✅ **Read receipts** | Seen indicators and per-user read timestamps |
| 🚫 **Blocking** | Block/unblock users — the direct chat disappears for the blocked user and is enforced by Security Rules |
| 🟢 **Presence** | Online / offline and last-seen status |
| 🔔 **Notifications** | In-app notification banner + background sync service |
| 🔎 **Search & filters** | Search conversations/messages, filter by All / Direct / Groups |
| 🎨 **Theming** | Light and dark mode, customizable profile with avatars |

> Feature availability depends on the current implementation.

---

## 🧱 Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin, Coroutines & Flow |
| **UI** | Jetpack Compose, Material 3, Navigation-less single-activity architecture |
| **Auth** | Firebase Authentication (Google Sign-In via Android Credential Manager) |
| **Database** | Cloud Firestore (real-time listeners) |
| **App Integrity** | Firebase App Check — Debug provider (debug) / reCAPTCHA Enterprise (release) |
| **Rules & Tests** | Firestore Security Rules + Firebase Emulator test suite |
| **Build** | Gradle (Kotlin DSL), R8 minify & resource shrinking for release |

---

## 🔐 Security & Privacy

Nexus Chat takes the boring security parts seriously:

- **Firebase App Check** is enforced for Authentication and Firestore.
  - Debug builds use the App Check debug provider.
  - Release builds use **reCAPTCHA Enterprise** (no Play Console linking required).
- **Firestore Security Rules** (`firestore.rules`) protect every read and write:
  - Conversations use a `visibleFor` field, so blocked users cannot see or access the direct chat.
  - Only conversation members can read/write messages.
  - Private profile data (`users/{uid}/private/profile`) is readable only by its owner.
- **No secrets in Git** — signing keystores, credentials and `.env` files are ignored.

> [!WARNING]
> **End-to-end encryption (E2EE) is not implemented.** Messages are stored in Firestore and are readable by project administrators / server-side access. Do not use Nexus Chat for highly sensitive communication.

<details>
<summary><b>Known limitations</b></summary>

- E2EE is not implemented (planned in the roadmap).
- Legacy groups without `groupAdminUids` fall back to "any member is admin".
- Message creation timestamps are client-supplied.
- The reCAPTCHA Enterprise Android provider is a Firebase Preview feature and has a free monthly assessment quota.

</details>

---

## 🚀 Getting Started

### Download the app

Grab the latest signed release APK from the [**Releases page →**](https://github.com/Obaidur-Rubayet/NexusChat/releases/latest) (`app-release.apk`, ~4.8 MB, Android 7.0+).

> Installing outside the Play Store may show a Play Protect "unknown developer" prompt — tap **Install anyway**. If you previously installed a debug build, uninstall it first (different signature).

### Prerequisites

- **Android Studio** (latest stable) or JDK 17 + Android SDK Platform 36
- An Android device or emulator running **Android 7.0 (API 24)** or newer

### Build & Run

```bash
# Clone the repository
git clone https://github.com/Obaidur-Rubayet/NexusChat.git
cd NexusChat
```

Open the project in Android Studio and let Gradle sync, **or** build from the terminal:

```bash
# Debug build (Windows)
gradlew.bat :app:assembleDebug

# Debug build (macOS / Linux)
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it with:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> The repository ships with Firebase configuration for package `com.nexuschat`. If you build under a different package/signing certificate, create your own Firebase project and replace `app/google-services.json` with your own.

---

## ⚙️ Configuration

### Debug App Check token (optional)

Debug builds use `DebugAppCheckProviderFactory`. To reuse a fixed debug token, register it in **Firebase Console → App Check → Manage debug tokens**, then pass it at build time:

```powershell
$env:APP_CHECK_DEBUG_TOKEN = "<your-debug-token>"
.\gradlew.bat :app:assembleDebug
```

Without the variable, the SDK generates a new token and prints it to logcat so you can register it.

### Release builds

Release builds enable R8 minification/shrinking. Signing material is **never** committed.

```powershell
$env:KEYSTORE_PATH = "<path to your upload keystore .jks>"   # defaults to ./my-upload-key.jks
$env:STORE_PASSWORD = "<store password>"
$env:KEY_PASSWORD   = "<key password>"
.\gradlew.bat :app:assembleRelease
```

| Variable | Required | Description |
|---|---|---|
| `KEYSTORE_PATH` | No | Path to the upload keystore (alias `upload`) |
| `STORE_PASSWORD` | With keystore | Keystore password |
| `KEY_PASSWORD` | With keystore | Key password |
| `APP_CHECK_DEBUG_TOKEN` | No | Fixed App Check debug token for debug builds |

- Without a keystore, the release build produces an **unsigned** APK.
- Register your release certificate's **SHA-1** in Firebase (Project settings → Your Android app) and in your reCAPTCHA Enterprise Android key, otherwise Auth/Firestore calls fail with permission errors.

---

## 🔥 Firestore Rules & Testing

Security rules live in `firestore.rules` and are deployed with the Firebase CLI:

```bash
firebase deploy --only firestore:rules --project <your-firebase-project-id>
```

Run the emulator test suite (29 tests covering conversation visibility, membership, blocking, admin rules and profile privacy):

```bash
firebase emulators:exec --only firestore "node firestore.test.js"
```

---

## 📂 Project Structure

```text
NexusChat/
├── app/
│   ├── src/main/java/com/example/
│   │   ├── data/          # AuthManager, ChatRepository, FirestoreError
│   │   ├── model/         # Conversation, ChatMessage, UserProfile
│   │   ├── service/       # ChatSyncService, BootReceiver
│   │   ├── ui/            # auth, chat, profile, components, theme
│   │   └── util/          # NotificationHelper
│   ├── src/test/          # Unit tests
│   ├── google-services.json
│   └── build.gradle.kts
├── assets/                # Logo & README assets
├── firestore.rules        # Firestore Security Rules
├── firestore.test.js      # Emulator rules test suite
├── firebase.json          # Firebase CLI config (rules + emulator)
├── gradle/                # Version catalog & wrapper
└── README.md
```

---

## 🗺️ Roadmap

- [ ] End-to-end encryption with proper key management
- [ ] In-chat media compression / Cloud Storage migration
- [ ] Typing indicators
- [ ] Message search across conversations
- [ ] Automated CI (unit + rules tests, release build)

---

## 🤝 Contributing

Contributions, bug reports and suggestions are welcome.

1. Fork the repository and create a feature branch (`git checkout -b feature/amazing-feature`).
2. Keep changes focused and follow the existing Kotlin/Compose style.
3. Never commit keystores, tokens, passwords or personal data.
4. Open a pull request describing what changed and how you tested it.

---

## 📄 License

No license has been specified yet. Until a license is added, all rights remain with the copyright holder.

---

<div align="center">

**Nexus Chat** — *Connect • Chat • Belong*

Made with ❤️ using Kotlin & Firebase

</div>
