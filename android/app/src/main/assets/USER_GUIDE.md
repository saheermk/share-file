# Share File - Help & User Guide

Welcome to **Share File**, a high-performance Android file server application designed for zero-configuration, lightning-fast local network file transfers.

---

## 1. Quick Start Guide

### Step 1: Initial Setup & Permissions
- Launch **Share File** on your Android device.
- Grant **"All Files Access"** when prompted. This permission is required so the local HTTP server can read and stream files from your storage.

### Step 2: Choose Your Share Mode
- **Full Directory / Storage Mode**: Tap **Browse** to select a specific folder, or **Internal** to share your entire storage root.
- **Selected Files Mode (Xender / Quick Share Style)**: Tap **Files Only** to select specific files via the system picker, or share files directly from another app using Android's system share menu.

### Step 3: Start the Server
- Set your desired listening **Port** (default: `8080`).
- Ensure your device is connected to a local **Wi-Fi network** or an active **Mobile Hotspot**.
- Tap **Start Server**. The screen will display the active local URL and a QR code, while keeping the screen illuminated.

### Step 4: Connect from Any Browser
- **QR Code Scan**: Scan the on-screen QR code with another mobile device or tablet to open the server URL immediately.
- **Browser URL**: Open any modern web browser (Chrome, Safari, Firefox, Edge) on a PC, Mac, Linux, or another phone connected to the same network and type the displayed address (e.g. `http://192.168.1.14:8080`).

---

## 2. Key Features

### Selected Files Mode (Enhanced Privacy)
If you only want to share specific photos, videos, or documents without exposing your entire storage or folder structure:
- Select **Files Only** on the dashboard.
- Only the whitelisted files will be visible to connected browsers.
- Connected browsers will see a clear banner: `Selective Share Active: X items selected from device`.
- Directory browsing, folder navigation, and unauthorized path access are strictly blocked on all API endpoints (`/api/files`, `/api/gallery`, `/download`, `/thumb`, `/zip`).

### System Share Menu Integration
You can share files to the app from anywhere on your device:
- Open your Gallery, Google Photos, Files app, or WhatsApp.
- Select one or more files and tap **Share**.
- Choose **Share File** from the app list.
- The app will automatically open in **Selected Files Mode** and start hosting the shared files instantly.

### Web File Explorer & Multi-Selection SPA
- **Browse & View**: Switch between Grid, List, and Detailed Table views on the web interface.
- **Keyboard Range Selection**: Select multiple contiguous items effortlessly using `Shift + Click` or multi-touch range selection.
- **Top Bar Selection Actions**: Quick access to **Select All**, **Clear Selection**, and **Download Selected (ZIP)** buttons in the top navigation bar.
- **Bulk Operations**: Select multiple items to download as a single `.zip` archive, copy, cut, rename, or delete.
- **Drag-and-Drop Uploads**: Drag files from your computer directly into the browser to upload them to your phone with conflict resolution choices (`override` or `auto-rename`).

### Paginated Media Gallery
- Tap **Gallery** on the web SPA to view high-resolution photo and video streams.
- Filter media by **Photos** or **Videos** tabs. Fast server-side queries load media instantaneously in batches of 40 items as you scroll.
- Honors Selective Sharing restrictions when active.

### Categorized App Package Manager
- Tap **Installed Apps** on the web SPA to download `.apk` packages of applications on your device.
- Divided into separate **User Apps** and **System Apps** tabs.
- Downloads stream with user-friendly application names (e.g., `WhatsApp.apk` instead of `base.apk`).

### Transfer History Log
- View detailed real-time transfer records on both the mobile app (`/history` page) and web interface (`/history`).
- Logs all sent files and received uploads with timestamps and client IP addresses.

---

## 3. Security & Automation Settings

- **Password Protection (Login Page)**: Enable HTTP authentication password in settings. Connected clients see a redesigned login page with passcode entry and a **Login** button.
- **Auto Shutdown (Enabled by Default)**: Server automatically powers off after inactivity timeout to preserve device battery and network resources.
- **Strict Mode & Device Approval (QR Auth)**: Require guest devices to be authorized before accessing your files or restrict client IP addresses.
- **Screen Keep-On**: Automatically prevents device screen sleep while hosting to guarantee uninterrupted transfers.

---

## 4. Troubleshooting & FAQ

#### Q: The web browser says "Connection Refused" or page won't load.
- Ensure both devices are connected to the exact same Wi-Fi network or Hotspot.
- Verify the IP address and port match what is shown on the Share File dashboard.
- If using a Wi-Fi router, check if "AP Isolation" or "Client Isolation" is enabled in router settings.

#### Q: How does Auto Shutdown work?
- Auto Shutdown is enabled by default with a 60-minute inactivity timer. If no clients connect or transfer files within the timeout window, the server safely stops itself to save battery. You can toggle this setting or adjust the timer in the app dashboard.

#### Q: How do I stop sharing?
- Tap **Stop Server** on the Android app dashboard at any time to immediately close the connection.
