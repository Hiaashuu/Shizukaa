<div align="center">

# Shizukaa

**Next-Generation System API Bridge, Debloater & Device Control Suite for Android**

[![Version](https://img.shields.io/badge/version-1.0.0%20(100)-6750A4?style=for-the-badge)](https://github.com/Hiaashuu/Shizukaa/releases)
[![Package](https://img.shields.io/badge/package-com.hiaashuu.shizukaa-0061A4?style=for-the-badge)](https://github.com/Hiaashuu/Shizukaa)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3E-386A20?style=for-the-badge)](https://developer.android.com/jetpack/compose)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-Apache%202.0-D97706?style=for-the-badge)](LICENSE)

*Inspired by **ShizukuPlus** & **Shizuku** · Redesigned & Maintained by **HIAASHUU***

</div>

---

## Table of Contents

- [Overview](#overview)
- [How Shizukaa Works](#how-shizukaa-works)
- [Detailed Feature Breakdown](#detailed-feature-breakdown)
  - [1. Service Activation & Pairing](#1-service-activation--pairing)
  - [2. App Debloater & Bloatware Control](#2-app-debloater--bloatware-control)
  - [3. Application & Permission Management](#3-application--permission-management)
  - [4. Diagnostics, System Hub & Automation](#4-diagnostics-system-hub--automation)
  - [5. Material 3 Expressive Design System](#5-material-3-expressive-design-system)
- [Architecture & Module Map](#architecture--module-map)
- [API Compatibility & Bridges](#api-compatibility--bridges)
- [Privacy & Security Model](#privacy--security-model)
- [Building from Source](#building-from-source)
- [Credits & Inspiration](#credits--inspiration)
- [License](#license)
- [Links & Support](#links--support)

---

## Overview

**Shizukaa** (`com.hiaashuu.shizukaa`) is a full-featured Android system API bridge and device management suite inspired by **ShizukuPlus** and the original **Shizuku** architecture. It enables authorized third-party apps and built-in power tools to invoke privileged Android APIs directly through an elevated Binder server—running either under **ADB (`uid=2000`)** or **Root (`uid=0`)**—without requiring a rooted device for everyday workflows.

Every screen in Shizukaa is built around a cohesive **Jetpack Compose + Material 3 Expressive** interface featuring static status-bar-safe toolbars, circular tonal action wells, marquee titles, `24.dp` rounded cards, and dynamic system theming.

---

## How Shizukaa Works

```text
+-------------------------------------------------------------------+
|                        Activation Layer                           |
|   Wireless Debugging (mDNS)  |  USB ADB (starter)  |  Root (su)   |
+-------------------------------------------------------------------+
                                  |
                                  v
+-------------------------------------------------------------------+
|                   Privileged Server (:server)                     |
|     Runs via app_process with uid=2000 (shell) or uid=0 (root)    |
|     Exposes Binder IPC, Shell Runner, & Plus API Bridges          |
+-------------------------------------------------------------------+
                                  |
          +-----------------------+-----------------------+
          v                       v                       v
+-------------------+   +-------------------+   +-------------------+
|  Built-in Tools   |   |  Authorized Apps  |   |   rish Terminal   |
| Debloater, Perms, |   | SD Maid SE, Swift |   | Interactive shell |
| Doctor, Backups   |   | Backup, Plus APIs |   | via ADB / Root    |
+-------------------+   +-------------------+   +-------------------+
```

1. **Bootstrap**: Shizukaa launches a lightweight native/Java starter (`:starter` / `:app-process`) via Wireless Debugging, USB ADB, or `su`.
2. **Binder Bridge**: The background server (`:server`) registers a privileged Binder service that brokers system API calls and shell processes.
3. **Access Control**: No third-party app can use the bridge until you explicitly grant it permission in **Authorized Apps / Application Management**.

---

## Detailed Feature Breakdown

### 1. Service Activation & Pairing

| Component | Details |
| :--- | :--- |
| **Wireless Debugging (Android 11+)** | Auto-discovers pairing and ADB ports over mDNS (`AdbMdns`). Displays a live `PairingHeroCard` with real-time state (`NEEDS YOU`, `WORKING`, `PROBLEM`, `DONE`) and one-tap recovery actions. |
| **Notification & Legacy Pairing** | Supports Android notification inline reply (`RemoteInput`) as well as a **Legacy Pairing** dialog toggle for OEMs (such as MIUI / HyperOS) whose notification shades strip inline reply fields. |
| **Accessibility Code Auto-Fill** | Optional opt-in accessibility helper that reads the 6-digit pairing code directly from Android's Wireless Debugging dialog (can auto-enable silently when `WRITE_SECURE_SETTINGS` or root is available). |
| **USB ADB & Root / SU Bridge** | Start via `adb shell` command on a PC or directly via Root. Includes a dedicated **SU Bridge** (`RootCompatibilityActivity`) screen for managing root escalation and compatibility checks. |
| **Companion & Compat Hub** | Includes `:compat` and `:dhizuku-compat` modules to coexist with or replace stock Shizuku and bridge Dhizuku Device Owner APIs. |

### 2. App Debloater & Bloatware Control

Accessible both from the **Home Screen** (directly below the Wireless Debugging card) and from the **Authorized Apps** tray (`Debloater`), the built-in Debloater (`AppDebloaterEngine`) provides safe, reversible package management:

- **Three Categorized Tabs**:
  - **System**: Preinstalled OEM, carrier, and Google/system apps.
  - **User**: User-installed applications.
  - **Removed**: Apps that have been disabled or uninstalled via Shizukaa, ready for one-tap restoration.
- **Automatic Risk Classification**:
  - `SAFE`: Common OEM, carrier, promotional bloatware, and user apps.
  - `CAUTION`: System services, providers, and account components (`com.android.providers.*`, etc.) with guidance to disable first.
  - `CRITICAL`: Protected core Android packages (`android`, `com.android.systemui`, `com.android.settings`, `com.android.phone`, etc.) and your active **Home Launcher**, which are locked against accidental disabling or removal.
- **Smart Android 15+/16+ Shell Fallback**:
  - Attempts `pm uninstall --user 0 <pkg>` (and `pm uninstall <pkg>` for user apps, or `-k --user 0` for system apps).
  - On newer Android versions where `PackageManager` blocks ADB shell (`uid=2000`) from uninstalling protected system packages (`Failure [only root can delete system app for a particular user]`), Shizukaa automatically falls back to `pm disable-user --user 0 <pkg>` and records the state so the app is still safely deactivated.
- **Persistent History & Restore**: Tracks all disabled and uninstalled packages locally, allowing individual **Enable** / **Reinstall** (`cmd package install-existing` / `pm install-existing --user 0`) or bulk restoration.

### 3. Application & Permission Management

| Module | Capabilities |
| :--- | :--- |
| **Application Management** | Full searchable list of client apps with pill-shaped filter chips, quick authorization switches, and per-app status indicators. |
| **Permission Manager** | Dedicated Compose screen (`PermissionManagerScreen`) for inspecting and toggling runtime and special permissions across installed apps. |
| **App Backup & Restore** | Back up and restore app data and encrypted Shizukaa settings backups (`AppBackupScreen`, `BackupRestoreManager`) with optional biometric lock protection (`BiometricLock`). |
| **App Profiles** | Configure per-app overrides and behavior profiles (`AppProfilesScreen`). |

### 4. Diagnostics, System Hub & Automation

| Module | Capabilities |
| :--- | :--- |
| **Service Doctor** | Diagnoses common startup, key-store, ADB port, battery optimization, and binder socket issues with guided auto-heal steps (`ServiceDoctorScreen`). |
| **System Hub & Activity Log** | Unified hub with animated shifting pill-tab navigation (`SystemHubScreen`) for inspecting live service metrics, bridge status, and detailed audit/activity logs. |
| **Automation & Scripting** | Create network/device automation rules and execute privileged shell scripts directly inside the app with live output capture (`ScriptingScreen`). |
| **Shizukaa in Terminal (`rish`)** | Export and run `rish` scripts in any Android terminal emulator with full ADB (`uid=2000`) or Root (`uid=0`) privileges (`ShellTutorialScreen`). |

### 5. Material 3 Expressive Design System

- **Dynamic Theming**: Follows Android Wallpaper Dynamic Color (`Material You`) alongside custom accent palettes.
- **Display Modes**: Supports **AMOLED Plus**, **Black Night**, **One UI** layout mode, **High Contrast**, and **Bold Typography**.
- **Adaptive Geometry**: Configurable card corner styles (`Rounded`, `Large`, `Squircle`, `XLarge`, `Sharp`), circular `40.dp` tonal toolbar buttons, and `FloatingNavBar` support.
- **Expressive Motion**: Smooth spring animations, crossfading state cards, and marquee scrolling on long titles and action pills.

---

## Architecture & Module Map

The repository is organized as a multi-module Gradle workspace:

```text
Shizukaa/
├── manager/                     # Main Android application (com.hiaashuu.shizukaa)
│   └── src/main/java/af/shizuku/manager/
│       ├── adb/                 # Wireless ADB pairing, mDNS discovery & AdbPairingScreen
│       ├── activitylog/         # Activity & audit log viewer
│       ├── automation/          # AutomationService, AppProfilesScreen, NetworkTrust
│       ├── backup/              # AppBackupScreen, CryptoUtils & BackupRestoreManager
│       ├── debloat/             # AppDebloaterEngine, AppDebloaterScreen & Activity
│       ├── doctor/              # ServiceDoctor diagnostics engine
│       ├── home/                # HomeActivity, HomeAdapter & Compose HomeScreen
│       ├── management/          # ApplicationManagementActivity & AppViewHolder
│       ├── permissionmanager/   # PermissionManagerScreen & Activity
│       ├── scripting/           # ScriptingScreen & Activity
│       ├── settings/            # Settings fragments, SU Bridge, ServiceDoctorScreen
│       └── shell/               # ShellTutorialScreen (rish in Terminal)
├── core/
│   ├── ui/                      # Shared AppActivity, AppTheme & Compose primitives (:core:ui)
│   ├── common/                  # Shared utilities & constants (:common)
│   └── database/                # Room database, DAOs & KSP entities (:database)
├── runtime/
│   ├── server/                  # Privileged Shizukaa binder server (:server)
│   ├── starter/                 # Server bootstrapper (:starter)
│   ├── shell/                   # Shell execution bridge (:shell)
│   └── app-process/             # app_process wrapper (:app-process)
├── compat/
│   ├── shizuku/                 # Stock Shizuku compatibility stub (:compat)
│   └── dhizuku/                 # Dhizuku Device Owner compatibility (:dhizuku-compat)
└── api/                         # Git submodule (:api, :aidl, :rish, :shared, :provider, :server-shared)
```

---

## API Compatibility & Bridges

- **Standard Shizuku API**: 100% backwards compatible with existing Shizuku client apps (e.g., SD Maid SE, SwiftBackup, Hail, Ice Box). Existing apps automatically discover and bind to Shizukaa without code changes.
- **Plus API Bridges (`af.shizuku.plus.api`)**: Exposes extended **Storage Bridge**, **AI Bridge**, and **Theming Bridge** interfaces for apps targeting Shizukaa's extended APIs.

---

## Privacy & Security Model

- **Zero Telemetry & No Remote Uploads**: Crash/diagnostic data stays strictly on-device. Sentry CLI uploads and remote mapping uploads are disabled in [manager/build.gradle](manager/build.gradle).
- **Least-Privilege Authorization**: Client apps only gain access after explicit user approval, revocable at any time from the Home card or Application Management.
- **Encrypted Local Backups**: Settings and app backups use local Android Keystore-backed AES-GCM encryption with optional biometric authentication.

---

## Building from Source

### Prerequisites
- **Android Gradle Plugin**: `9.5.3`
- **Kotlin**: `2.4.21` (with Compose, KSP `2.3.14`, and Serialization plugins)
- **Android NDK / CMake**: Required for native JNI targets (`:manager`, `:rish`)
- **Git Submodules**: Required for the `api/` directory

### 1. Clone Repository & Submodules
```bash
git clone --recurse-submodules https://github.com/Hiaashuu/Shizukaa.git
cd Shizukaa
```
If cloned without submodules:
```bash
git submodule update --init --recursive
```

### 2. Configure Signing (Release Builds)
Create a `local.properties` file in the root directory (already git-ignored in `.gitignore`):
```properties
KEY_ALIAS=YOUR_KEY_ALIAS
KEY_PASSWORD=YOUR_KEY_PASSWORD
STORE_PASSWORD=YOUR_STORE_PASSWORD
STORE_FILE=/path/to/your/keystore.jks
```

### 3. Build Commands
```bash
# Build Debug APK
./gradlew :manager:assembleDebug

# Build Minified & Signed Release APK (R8 + Resource Shrinking, v1–v4 Signing)
./gradlew :manager:assembleRelease
```

### Output Locations
- **Debug APK**: `manager/build/outputs/apk/shizukaa/debug/`
- **Release APK**: `manager/build/outputs/apk/shizukaa/release/`

---

## Credits & Inspiration

- **ShizukuPlus**: Inspired by the extended APIs, diagnostics, and power-user ecosystem of ShizukuPlus.
- **RikkaApps / Shizuku**: Built upon the foundational Shizuku Binder architecture and `rish` shell design.
- **Hiaashuu**: Redesign, Jetpack Compose Material 3 Expressive overhaul, App Debloater, package rebranding, and ongoing maintenance.

---

## License

This project is licensed under the **Apache License 2.0**. See the [LICENSE](LICENSE) file for the full license text.

---

## Links & Support

- **Source Repository**: [github.com/Hiaashuu/Shizukaa](https://github.com/Hiaashuu/Shizukaa)
- **Issue Tracker**: [github.com/Hiaashuu/Shizukaa/issues](https://github.com/Hiaashuu/Shizukaa/issues)
- **Releases**: [github.com/Hiaashuu/Shizukaa/releases](https://github.com/Hiaashuu/Shizukaa/releases)

---

<div align="center">

**Shizukaa** · `com.hiaashuu.shizukaa` · Inspired by **ShizukuPlus** · Maintained by **Hiaashuu**

</div>
