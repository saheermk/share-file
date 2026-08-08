# Technical Architecture & Implementation Details

This document outlines the internal architecture, engineering decisions, and technological stack of the Share File ecosystem.

---

## System Architecture

Share File is a full-stack Android application that integrates a native background service layer with an embedded web server and a modern Single Page Application (SPA) frontend.

### 1. Embedded HTTP Engine (Java Sockets)

The core server logic utilizes a raw `java.net.ServerSocket` implementation rather than standard third-party frameworks.

- **Rationale**: To maintain a minimal binary footprint and achieve near-zero latency by removing framework overhead.
- **Concurrency**: Implements a `FixedThreadPool` (8 threads) to manage simultaneous browser connections efficiently.
- **Media Streaming**: Supports `HTTP 206 Partial Content` for native browser seeking and large file byte-range requests.
- **Protocol Compliance**: Handcrafted HTTP/1.1 response headers ensuring compatibility across all modern web browsers.

### 2. File Whitelisting & Sandboxed Sharing ("Selected Files" Mode)

In addition to full storage directory sharing, Share File supports strict file-level access restriction (Xender / Quick Share style):

- **State Management**: Managed via `ServerManager.isFileOnlyShareMode` and `ServerManager.selectedSharedFiles`.
- **Security Resolution**: Implemented in `FileServer.resolveFile(String relPath)` and `FileServer.isAllowedFile(File file)`. In file-only mode, the server rejects directory listing and verifies requested files against the explicitly authorized whitelist.
- **API Guardrails**: All file endpoints (`/api/files`, `/api/gallery`, `/download`, `/thumb`, `/zip`) are routed through `resolveFile` and permission checks, preventing directory traversal and restricting access exclusively to shared items.

### 3. Intent Interception & System Share Sheet Integration

The app intercepts incoming system intents to allow seamless file sharing from external apps:

- **Manifest Registration**: `MainActivity` registers `ACTION_SEND` and `ACTION_SEND_MULTIPLE` with `mimeType="*/*"` and `launchMode="singleTop"`.
- **Content URI Resolution**: Incoming URIs (`content://`) are parsed in `MainActivity.handleIncomingShareIntent` and copied to `cacheDir/shared_files` to ensure persistent file descriptors.
- **Auto-Launch**: Automatically switches the server to **Selected Files Mode** and triggers instant server startup upon intent receipt.

### 4. Native Android Layer & Automation

The Android management console is built using the Jetpack Compose toolkit.

- **Design System**: Custom Neumorphic UI framework built using pure Compose modifiers for shadow calculation, elevation, and floating bottom navigation bar.
- **Screen Keep-On Wake Lock**: Utilizes Compose `DisposableEffect(ServerManager.isRunning)` to apply `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` on `MainActivity` window during active server hosting.
- **Foreground Service & Auto Shutdown**: Implements Android `ForegroundService` (`KeepAliveService`) with `PARTIAL_WAKE_LOCK` and `WIFI_MODE_FULL_HIGH_PERF`. Auto Shutdown is enabled by default to terminate idle server sessions after a configured timeout (60 minutes default).

### 5. High-Performance Media Pipeline & Server-Side Filtering

Gallery operations are optimized through direct integration with the Android MediaStore API and server-side type filtering:

- **Indexing**: Queries system media databases (`Images.Media` / `Video.Media`) for instant collection loading, bypassing slow recursive storage scanning.
- **Server-Side Type Filtering**: `/api/gallery` supports category filtering (`type=all`, `type=image`, `type=video`). Filtering runs prior to pagination (`limit`, `offset`), ensuring full pages of category-specific media items.
- **Caching & Previews**: Uses a custom memory-aware thumbnail generator powered by `ThumbnailUtils` and `BitmapFactory` optimization flags.

### 6. Categorized Package Manager

Installed apps are queried via `PackageManager` with `QUERY_ALL_PACKAGES` permission support on API 30+:

- **Tabs**: Divided into **User Apps** and **System Apps** (`FLAG_SYSTEM`).
- **APK Streaming**: Map package names to readable APK display titles (e.g., `AppName.apk`) for single downloads and ZIP archives.

---

## Security Framework

1. **Canonical Path Validation**: Every input path is resolved and compared against the defined storage root to prevent directory traversal and symlink attacks.
2. **File Whitelist Enforcement**: In file-only mode, requests targeting unauthorized files or directories outside the selection return HTTP 403 Forbidden.
3. **Password Authentication**: Supports HTTP passcode authentication. Unauthenticated requests render a redesigned **Login** page with gradient styling.
4. **Device-to-Device Authentication**: A custom security layer requiring the host to scan a client-specific QR code to authorize IP-based access.
5. **Encrypted Transport (TLS)**: Full support for HTTPS utilizing `SSLServerSocketFactory`. Users can import PKCS12 certificates for end-to-end encryption.

---

## API Documentation (Core)

| Path           | Method | Parameters                                         | Functionality                                                              |
| :------------- | :----- | :------------------------------------------------- | :------------------------------------------------------------------------- |
| `/api/status`  | `GET`  | None                                               | Server heartbeat, permissions status, sharing mode, and auth metadata.     |
| `/api/files`   | `GET`  | `path`, `limit`, `offset`                          | Directory listing or selected files metadata (in file-only mode).          |
| `/api/gallery` | `GET`  | `type` (`all`\|`image`\|`video`), `limit`, `offset`| Server-side category filtered media stream sorted by modification date.    |
| `/api/apps`    | `GET`  | None                                               | User and launchable installed application packages categorized by type.    |
| `/download`    | `GET`  | `file`, `dl` (`1`), `pkg`                          | Buffered binary streaming with support for resume and byte-range headers.  |
| `/upload`      | `POST` | `path`, `conflict` (`override`\|`auto`)            | Multipart ingestion with user-defined conflict resolution strategies.      |
| `/zip`         | `GET`  | `files` (comma-separated), `path`                  | On-the-fly ZIP archive creation and streaming for multi-file downloads.    |
