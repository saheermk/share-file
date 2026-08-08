# Share File - Developer & Architectural Documentation

Production-ready developer reference and architectural specification for the **Share File** Android application and embedded web engine.

---

## 1. Project Overview

**Share File** is a high-performance Android file server application that enables instant, zero-configuration local network file sharing between Android devices and any web browser. Built natively with Jetpack Compose (Kotlin 1.9.22 / AGP 8.2.2), a multithreaded raw Java Socket HTTP server (`java.net.ServerSocket`), and a stateless Vanilla ES6+ Single Page Application (SPA), the app operates entirely offline without external cloud dependencies or third-party web frameworks. It targets Android users and developers who require high-speed cross-platform file transfers, system share menu integration (`ACTION_SEND`), sandboxed file whitelisting, range selection SPA actions, and low-latency media streaming over local Wi-Fi or Hotspots.

---

## 2. Architecture Breakdown

The project follows a decoupled **Service-Manager-UI Architecture** designed to isolate low-level network I/O from Android lifecycle events and UI state.

```
       ┌─────────────────────────────────────────────────────────┐
       │             Android UI Layer (Jetpack Compose)          │
       │   - MainActivity.kt        - FolderPicker.kt            │
       │   - CustomCaptureActivity  - Neumorphic UI & Bottom Bar │
       └────────────────────────────┬────────────────────────────┘
                                    │ State Observers & Actions
                                    ▼
       ┌─────────────────────────────────────────────────────────┐
       │          State & Lifecycle Manager (Singleton)           │
       │   - ServerManager.kt       - KeepAliveService.kt        │
       │   - BootReceiver.kt        - Auto Shutdown & WakeLock   │
       └────────────────────────────┬────────────────────────────┘
                                    │ Control & Configuration
                                    ▼
       ┌─────────────────────────────────────────────────────────┐
       │          Embedded Network Engine (Java Sockets)         │
       │   - FileServer.java (Multithreaded Raw Socket Server)    │
       │   - HTTP/1.1 Parser       - Whitelist Path Sandbox      │
       │   - MediaStore Pipeline   - Range Header Resumes (206)  │
       └────────────────────────────┬────────────────────────────┘
                                    │ Dynamic Injection
                                    ▼
       ┌─────────────────────────────────────────────────────────┐
       │             Web SPA Layer (Served to Browser)           │
       │   - WebInterface.java      - Vanilla ES6+ Reactive SPA   │
       │   - Offline Assets (/web)  - SweetAlert2 & FontAwesome   │
       └────────────────────────────┴────────────────────────────┘
```

### Architectural Layers

#### 1. Android UI Layer (`MainActivity.kt`, `FolderPicker.kt`, `CustomCaptureActivity.kt`)
- **Technology**: Jetpack Compose using custom Neumorphic styling modifiers and floating bottom navigation bar.
- **Responsibilities**: Displays real-time server metrics (IP address, port, connected client count, active share mode), presents QR codes for client onboarding, handles system file picking, provides scrollable in-app Help Guide (`USER_GUIDE.md`), and binds `FLAG_KEEP_SCREEN_ON` to the activity window lifecycle while hosting.

#### 2. State & Lifecycle Manager (`ServerManager.kt`, `KeepAliveService.kt`, `BootReceiver.kt`)
- **Pattern**: Centralized Thread-Safe Singleton State Manager.
- **Responsibilities**: Maintains ground truth for server state (`isRunning`), listening port, active root directory, security password, client whitelist, transfer history, and **Selected Files Mode** state (`isFileOnlyShareMode`, `selectedSharedFiles`). Starts `KeepAliveService` as an Android `ForegroundService` with `PARTIAL_WAKE_LOCK` and `WIFI_MODE_FULL_HIGH_PERF`. Operates **Auto Shutdown** by default to turn off idle server sessions after inactivity timeouts.

#### 3. Embedded HTTP Engine (`FileServer.java`)
- **Technology**: Raw Java `ServerSocket` backed by a `FixedThreadPool` (8 worker threads).
- **Responsibilities**: Accepts HTTP/1.1 connections, parses headers and query parameters, executes security path resolution (`resolveFile` / `isAllowedFile`), processes multipart file uploads, constructs on-the-fly ZIP archives with readable filenames, handles `HTTP 206 Partial Content` byte-range media streaming, and queries Android `MediaStore` for gallery thumbnails.

#### 4. Frontend Web SPA (`WebInterface.java`, `/assets/web/`)
- **Technology**: Single Page Application written in Vanilla ES6+ JavaScript.
- **Responsibilities**: Dynamically generated and served by `WebInterface.java`. Operates a reactive state framework (`setState`, `render`) with range selection (`Shift + Click`), top bar **Select All** and **Download ZIP** controls, categorized app tabs (User/System Apps), and redesigned passcode **Login** screen. Loads all icons (FontAwesome), typography (Inter), and modal dialogs (SweetAlert2) from local device assets.

---

## 3. Module & Directory Structure

```
share-file/
├── README.md                           # Public project overview & quickstart
├── DOCS.md                             # Technical architecture & API reference
├── USER_GUIDE.md                       # User help guide & manual
├── PROJECT_DOCS.md                     # Comprehensive developer onboarding documentation
├── .gitignore                          # Git exclusions (Android, Gradle, IDE, .agent)
└── android/                            # Android Gradle Project Root
    ├── build.gradle                    # Top-level build configuration (AGP 8.2.2, Kotlin 1.9.22)
    ├── settings.gradle                 # Module inclusion (:app)
    ├── gradle.properties               # JVM memory & AndroidX configuration
    └── app/                            # Main Application Module
        ├── build.gradle                # App dependencies, SDK versions (Compile 34, Min 26)
        └── src/
            └── main/
                ├── AndroidManifest.xml # App components, permissions, intent-filters
                ├── assets/
                │   ├── USER_GUIDE.md   # In-app Help Guide source
                │   └── web/            # Embedded offline web assets
                │       ├── inter-font.ttf
                │       ├── inter.css
                │       ├── sweetalert2.min.js
                │       ├── lib/        # FontAwesome core scripts
                │       └── webfonts/   # FontAwesome web font files
                └── java/com/saheermk/sharefile/
                    ├── BootReceiver.kt           # Handles BOOT_COMPLETED auto-start
                    ├── CustomCaptureActivity.kt  # Custom ZXing QR code scanner UI
                    ├── FileServer.java           # Core HTTP socket web server
                    ├── FolderPicker.kt           # Custom Compose tree folder picker
                    ├── KeepAliveService.kt       # Background foreground service & WakeLock
                    ├── MainActivity.kt           # Main Compose UI & Intent Receiver
                    ├── ServerManager.kt          # Server state & configuration manager
                    ├── UpdateManager.kt          # GitHub release update checker
                    └── WebInterface.java         # Injected Web SPA shell & JS application
```

---

## 4. Key Dependencies

Below is the exhaustive list of foundational dependencies configured in `android/app/build.gradle`:

| Library / Module | Version | Purpose in Share File |
| :--- | :--- | :--- |
| `org.jetbrains.kotlin.android` | `1.9.22` | Primary language compiler plugin for Kotlin Android development. |
| `com.android.tools.build:gradle` | `8.2.2` | Android Gradle Plugin (AGP) build system engine. |
| `androidx.core:core-ktx` | `1.12.0` | Idiomatic Kotlin extensions for core Android APIs. |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `2.7.0` | Lifecycle scopes and state awareness for background services. |
| `androidx.activity:activity-compose` | `1.8.2` | Integration bridge between Android Activity lifecycle and Compose UI. |
| `androidx.compose.bom` | `2023.08.00` | Compose Bill of Materials ensuring version compatibility across UI modules. |
| `androidx.compose.material3` | BOM | Material Design 3 UI component system. |
| `androidx.compose.material:material-icons-extended` | BOM | Extended vector icon library for Compose dashboard buttons. |
| `com.google.android.material:material` | `1.11.0` | Fundamental Android Material components and themes. |
| `androidx.documentfile:documentfile` | `1.0.1` | Abstraction for Android Scoped Storage and tree URIs. |
| `com.google.zxing:core` | `3.5.2` | Barcode parsing and QR code bitmap generation for server URLs. |
| `com.journeyapps:zxing-android-embedded` | `4.3.0` | Embedded camera activity for host-client QR authorization scanning. |

---

## 5. Core Feature Map

### 1. Tactile Neumorphic Dashboard & Navigation
- **Entry Point**: `MainActivity.kt` (`MainScreen()`)
- **Details**: Displays real-time network status, local IP address, active port, connected client count, and server action controls. Features a floating bottom navigation bar and scrollable content list with integrated footer links.

### 2. System Share Sheet Receiver (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
- **Entry Points**: `AndroidManifest.xml`, `MainActivity.kt` (`handleIncomingShareIntent()`)
- **Details**: Intercepts shared files from other Android applications (Gallery, Google Photos, Files, WhatsApp). Resolves content URIs to cached files (`cacheDir/shared_files`), activates **Selected Files Mode**, and automatically launches the server.

### 3. Dual Storage Sharing Modes
- **Entry Points**: `ServerManager.kt`, `MainActivity.kt`, `FileServer.java` (`resolveFile()`, `isAllowedFile()`)
- **Modes**:
  - **Full Storage / Folder Mode**: Exposes full storage root or chosen directory tree.
  - **Selected Files Mode**: Restricts access strictly to explicitly selected files (Xender / Quick Share style). Displays visual SPA badge and rejects non-whitelisted paths with HTTP 403.

### 4. Auto Shutdown & Screen Wake Lock
- **Entry Points**: `KeepAliveService.kt`, `MainActivity.kt`
- **Details**: Auto Shutdown is activated by default to shut down the server after inactivity. Screen wake-lock (`FLAG_KEEP_SCREEN_ON`) prevents Wi-Fi sleep or screen lock interruptions during active transfers.

### 5. Web File Explorer & Multi-Selection SPA
- **Entry Points**: `WebInterface.java`, `FileServer.java` (`/api/files`, `/upload`, `/delete`, `/mkdir`, `/rename`)
- **Details**: Responsive Single Page Application providing grid/list/table layouts, keyboard `Shift + Click` range selection, top bar selection toggles (**Select All**, **Clear Selection**, **Download ZIP**), drag-and-drop file upload, file renaming, deletion, cutting, copying, pasting, and on-the-fly multi-file ZIP archive download (`/zip`).

### 6. Server-Side Filtered Media Gallery
- **Entry Points**: `FileServer.java` (`/api/gallery`), `WebInterface.java` (`renderGallery()`)
- **Details**: Interfaces directly with Android `MediaStore` (`Images.Media`, `Video.Media`). Supports category filtering (`type=all`, `type=image`, `type=video`) with server-side pagination (`limit`, `offset`), ensuring full 40-item pages per query while respecting selective share limits.

### 7. Categorized App Manager
- **Entry Points**: `FileServer.java` (`/api/apps`, `/download_app`), `WebInterface.java` (`renderApps()`)
- **Details**: Queries `PackageManager` with `QUERY_ALL_PACKAGES` permission, presenting separate **User Apps** and **System Apps** tabs with direct APK download support using human-readable app titles (`AppName.apk`).

### 8. Security, Login UI & QR Authentication
- **Entry Points**: `FileServer.java`, `WebInterface.java` (`buildLoginPage()`), `CustomCaptureActivity.kt`
- **Details**: Provides optional HTTP password protection with redesigned passcode **Login** screen, client device approval via host QR code scanning, and HTTPS TLS encryption (`SSLServerSocketFactory`).

---

## 6. Local Setup & Environment

### System Prerequisites
- **Java Development Kit (JDK)**: Version 17 or higher (`openjdk-17-jdk`)
- **Android SDK**: API Level 34 (`platforms;android-34`, `build-tools;34.0.0`)
- **Gradle**: 8.2+ (Gradle Wrapper `./gradlew` provided)
- **Target Device**: Android 8.0 (API Level 26) or higher

### Environment Verification & Sync

Run the following commands in the workspace terminal:

```bash
# Navigate to the Android project root
cd android/

# Verify Gradle configuration and project tasks
./gradlew tasks
```

### Build Instructions

```bash
# Compile and build the debug APK
./gradlew assembleDebug

# Compile production release APK (unsigned)
./gradlew assembleRelease
```

The output APK binary is generated at:  
`android/app/build/outputs/apk/debug/app-debug.apk`

---

## 7. Versioning & Release Automation

The project uses GitHub Actions (`.github/workflows/release.yml`) to automatically build and publish APK releases whenever a version tag (`v*`) is pushed to the repository.

### Release & Git Tagging Steps

```bash
# 1. Update versionName in android/app/build.gradle and version strings in FileServer.java / WebInterface.java

# 2. Verify local release build
cd android/
./gradlew assembleRelease -x lint

# 3. Commit changes and create an annotated Git tag (e.g. v3.0.7)
git add -A
git commit -m "v3.0.7 patch update"
git tag -a v3.0.7 -m "Release v3.0.7"

# 4. Push commit and tag to GitHub to trigger CI/CD release build
git push origin main --tags
```

---

## License & Credits

Developed by [saheermk](https://saheermk.pages.dev).

