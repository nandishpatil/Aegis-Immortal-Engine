# Aegis Immortal Engine — Android Studio Meerkat (2024.3.1) Ready Project

Engineered specifically for **Android Studio Meerkat (2024.3.1) / Java 21 / Windows 10 & macOS**.

---

## 🛠️ Step-by-Step: How to Open & Run in Android Studio Meerkat

1. **Extract the ZIP file** to a local folder (e.g. `C:\Projects\AegisImmortalEngine`).
2. Open **Android Studio Meerkat (2024.3.1)**.
3. Click **File** → **Open...** (or **Open** from welcome screen) and select the extracted folder.
4. Android Studio will automatically run **Gradle Sync** using Gradle 8.10.2 and AGP 8.7.3.
5. **Verify Gradle JDK in Android Studio**:
   - Go to: `File` → `Settings` (Ctrl+Alt+S) → `Build, Execution, Deployment` → `Build Tools` → `Gradle`.
   - Set **Gradle JDK** to: **Embedded JDK 21 (version 21.0.5)**.
6. Connect your Android phone via USB (with USB Debugging ON) or start an Android Emulator.
7. Click the green **▶ Run 'app'** button in the top toolbar.

---

## 📦 How to Build the APK File Directly

### Option A: From Android Studio Menu
1. Go to menu: **Build** → **Build Bundle(s) / APK(s)** → **Build APK(s)**.
2. When the build finishes, click **"locate"** in the popup to open the folder with `app-debug.apk`.

### Option B: From Windows Terminal (PowerShell / CMD)
```bat
cd path\to\AegisImmortalEngine
gradlew.bat assembleDebug
```
The APK will be generated at:
`app\build\outputs\apk\debug\app-debug.apk`

---

## 🚨 Troubleshooting: "Not in GZIP format" / Corrupt Build-Tools 34
If you see:
`Downloading http://dl.google.com/android/repository/build-tools_r34-windows.zip`
`An error occurred while preparing SDK package Android SDK Build-Tools 34: Not in GZIP format.`

### Quick Fix 1: Delete Corrupt Temp Cache (PowerShell on Windows)
Run in Windows PowerShell:
```powershell
Remove-Item -Recurse -Force "$env:LOCALAPPDATA\Android\Sdk\.temp"
```

### Quick Fix 2: Install Build-Tools 34 via SDK Manager (HTTPS)
1. In Android Studio, go to **Tools** → **SDK Manager** (or Settings `Ctrl+Alt+S` → **Android SDK**).
2. Click the **SDK Tools** tab.
3. Check the box **"Show Package Details"** at the bottom right.
4. Expand **Android SDK Build-Tools 34**, check **34.0.0** (or 35.0.0), and click **Apply** → **OK**.
5. Once downloaded, re-run **▶ Run 'app'** or **File** → **Sync Project with Gradle Files**.

---

## 🛡️ Built-in Zero-Kill & Immortal Capabilities
- **Boot Auto-Start**: `RECEIVE_BOOT_COMPLETED` and `QUICKBOOT_POWERON`.
- **Sticky Foreground Service**: Constant memory priority.
- **AlarmManager Revive**: Restarts service if removed from task manager.
- **Battery Optimization Exemption**: Auto-requests battery bypass prompt.
