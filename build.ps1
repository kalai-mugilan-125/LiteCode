# =============================================================================
# LiteCode Java - Complete Build & Packaging Script (PowerShell)
# Usage:
#   .\build.ps1             -> Builds JAR and updates dist\LiteCodeJava\app\
#   .\build.ps1 -Run        -> Builds, deploys, and launches LiteCodeJava.exe
#   .\build.ps1 -Full       -> Full rebuild including jpackage app-image generation
# =============================================================================

param (
    [switch]$Run,
    [switch]$Full,
    [switch]$Msi,
    [Parameter(Position=0)]
    [string]$Action = ""
)

if ($Action -match "^-?run$") { $Run = [switch]::Present }
if ($Action -match "^-?full$") { $Full = [switch]::Present }
if ($Action -match "^-?msi$") { $Msi = [switch]::Present }

$ErrorActionPreference = "Stop"

Write-Host "=======================================================" -ForegroundColor Cyan
Write-Host "       LiteCode Java - Local Build & Package           " -ForegroundColor Cyan
Write-Host "=======================================================" -ForegroundColor Cyan
Write-Host ""

# 1. Compile and build fat JAR using Maven
Write-Host "[1/3] Compiling and packaging fat JAR with Maven..." -ForegroundColor Yellow
mvn clean package -DskipTests

if ($LASTEXITCODE -ne 0) {
    Write-Host "[ERROR] Maven build failed!" -ForegroundColor Red
    exit $LASTEXITCODE
}

$targetJar = "target\java-code-editor-1.0.0.jar"
if (-not (Test-Path $targetJar)) {
    Write-Host "[ERROR] Target JAR not found at $targetJar" -ForegroundColor Red
    exit 1
}

# 2. Deploy to package-input and dist/LiteCodeJava/app/
Write-Host "[2/3] Updating distribution files..." -ForegroundColor Yellow

# Close any running instances so the JAR file isn't locked by Windows
Get-Process -Name "*LiteCode*" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
Start-Sleep -Milliseconds 400

if (-not (Test-Path "package-input")) { New-Item -ItemType Directory -Path "package-input" | Out-Null }
if (-not (Test-Path "dist\LiteCodeJava\app")) { New-Item -ItemType Directory -Path "dist\LiteCodeJava\app" | Out-Null }

Copy-Item -Force $targetJar "dist\LiteCodeJava\app\java-code-editor-1.0.0.jar"
Copy-Item -Force $targetJar "package-input\java-code-editor-1.0.0.jar"

if (Test-Path "languages.json") {
    Copy-Item -Force "languages.json" "dist\LiteCodeJava\app\languages.json"
    Copy-Item -Force "languages.json" "package-input\languages.json"
}

# 3. Optional: Full jpackage rebuild
if ($Full) {
    Write-Host "[*] Regenerating standalone jpackage runtime & launcher..." -ForegroundColor Yellow
    jpackage --type app-image `
             --name LiteCodeJava `
             --input package-input `
             --main-jar java-code-editor-1.0.0.jar `
             --main-class com.editor.Main `
             --dest dist
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[ERROR] jpackage failed!" -ForegroundColor Red
        exit $LASTEXITCODE
    }
}

# 4. Optional: MSI packaging
if ($Msi) {
    Write-Host "[*] Building Windows MSI Installer..." -ForegroundColor Yellow
    & "$PSScriptRoot\build-msi.ps1" -SkipMaven
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[ERROR] MSI creation failed!" -ForegroundColor Red
        exit $LASTEXITCODE
    }
}

Write-Host "[3/3] Build completed successfully!" -ForegroundColor Green
Write-Host ""
Write-Host "Executable location: dist\LiteCodeJava\LiteCodeJava.exe" -ForegroundColor Green
if ($Msi) {
    Write-Host "MSI Installer location: dist\LiteCode-1.0.0-x64.msi" -ForegroundColor Green
}
Write-Host ""

if ($Run) {
    Write-Host "[*] Launching LiteCodeJava..." -ForegroundColor Cyan
    Start-Process "dist\LiteCodeJava\LiteCodeJava.exe"
}
