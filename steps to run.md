# LiteCode Multi-Platform Build & Packaging Guide

LiteCode supports native packages and installers across **Windows**, **Linux**, and **macOS (Mac)**, with automatic PATH environment variable registration and desktop shortcuts.

---

## 1. Windows Installer (`.msi`)
To package the Windows MSI installer:
```powershell
.\build.ps1 -Msi
# or
.\build-msi.ps1
```
- **Output**: `dist\LiteCode-1.0.0-x64.msi`
- **Features**: Automatically adds `C:\Program Files\LiteCode` to Windows System `PATH`, creates Desktop & Start Menu shortcuts, and enables terminal execution via `litecode` or `LiteCodeJava`.

---

## 2. Linux Installers (`.deb`, `.rpm`, `.tar.gz`)
To package for Linux (Ubuntu/Debian, Fedora/RHEL, Arch, openSUSE):
```bash
chmod +x ./build-linux.sh
./build-linux.sh
```
- **Outputs**:
  - `dist/linux/litecode_1.0.0_amd64.deb` (Debian, Ubuntu, Linux Mint)
  - `dist/linux/litecode-1.0.0.x86_64.rpm` (Fedora, RHEL, openSUSE)
  - `dist/linux/LiteCode-1.0.0-Linux-x64.tar.gz` (Portable with `install.sh`)
- **Features**: Installs to `/opt/litecode`, links `/usr/local/bin/litecode` to system PATH, and creates `/usr/share/applications/litecode.desktop` application menu entry.

---

## 3. macOS Installer (`.dmg`, `.pkg`, `.app`)
To package for Mac (Intel & Apple Silicon M-series):
```bash
chmod +x ./build-mac.sh
./build-mac.sh
```
- **Outputs**:
  - `dist/mac/LiteCode-1.0.0.dmg` (Drag-and-Drop Disk Image)
  - `dist/mac/LiteCode-1.0.0.pkg` (Standard macOS Installer Package)
  - `dist/mac/app-image/LiteCode.app` (Standalone Application Bundle)
- **Features**: Double-click `.dmg` to install to `/Applications/`, run `dist/mac/install-cli.sh` to link `/usr/local/bin/litecode` for terminal access.

---

## 4. Automated Cross-Platform CI/CD
A GitHub Actions workflow is included at `.github/workflows/build-installers.yml` which automatically compiles and outputs native installers for **Windows, Linux, and macOS** simultaneously on push or release.
