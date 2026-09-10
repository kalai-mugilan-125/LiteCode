# LiteCode Build & Packaging Guide

## 1. Local Build & Run
Build the application fat JAR and deploy local runtime:
```powershell
.\build.ps1 -Run
```

## 2. Generate Windows MSI Installer (.msi)
To build a standalone Windows Installer package with PATH registration:
```powershell
.\build.ps1 -Msi
```
Or run the dedicated installer packaging script directly:
```powershell
.\build-msi.ps1
```

### Installer Highlights:
- **Target File**: `dist\LiteCode-1.0.0-x64.msi`
- **Installation Directory**: `C:\Program Files\LiteCode`
- **Environment PATH Registration**: Automatically appends `C:\Program Files\LiteCode` to the Windows System PATH environment variable during installation.
- **Shortcuts**: Automatically creates Desktop and Start Menu shortcuts.
- **Global Terminal Access**: Once installed, open any new CMD or PowerShell terminal and run:
  - `LiteCodeJava` or `litecode`
