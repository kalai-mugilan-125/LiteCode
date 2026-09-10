# =============================================================================
# LiteCode Java - MSI Installer Packaging Script (PowerShell)
# Builds a standalone Windows MSI package (.msi) with PATH registration.
# =============================================================================

param (
    [switch]$SkipMaven,
    [string]$OutFile = "dist\LiteCode-1.0.0-x64.msi"
)

$ErrorActionPreference = "Stop"

Write-Host "=======================================================" -ForegroundColor Cyan
Write-Host "       LiteCode Java - MSI Packaging System           " -ForegroundColor Cyan
Write-Host "=======================================================" -ForegroundColor Cyan
Write-Host ""

$rootDir = $PSScriptRoot
if (-not $rootDir) { $rootDir = Get-Location }

Set-Location $rootDir

# 1. Compile fat JAR if needed
if (-not $SkipMaven) {
    Write-Host "[1/5] Compiling fat JAR with Maven..." -ForegroundColor Yellow
    mvn clean package -DskipTests
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[ERROR] Maven compilation failed!" -ForegroundColor Red
        exit $LASTEXITCODE
    }
}

# 2. Ensure jpackage app image exists in dist\LiteCodeJava
$appDir = Join-Path $rootDir "dist\LiteCodeJava"
$exePath = Join-Path $appDir "LiteCodeJava.exe"

if (-not (Test-Path $exePath)) {
    Write-Host "[2/5] Generating jpackage runtime app image..." -ForegroundColor Yellow
    jpackage --type app-image `
             --name LiteCodeJava `
             --input package-input `
             --main-jar java-code-editor-1.0.0.jar `
             --main-class com.editor.Main `
             --dest dist
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[ERROR] jpackage app-image generation failed!" -ForegroundColor Red
        exit $LASTEXITCODE
    }
} else {
    Write-Host "[2/5] jpackage app image verified at $appDir" -ForegroundColor Green
}

# Add CLI launcher batch file for 'litecode' command alias
$cmdLauncher = Join-Path $appDir "litecode.cmd"
Set-Content -Path $cmdLauncher -Value "@echo off`r`n`"%~dp0LiteCodeJava.exe`" %*" -Encoding ASCII

# Copy languages.json to root of app image if present
if (Test-Path "languages.json") {
    Copy-Item -Force "languages.json" (Join-Path $appDir "languages.json")
}

# 3. Locate or acquire WiX Toolset binaries
Write-Host "[3/5] Checking WiX Toolset binaries..." -ForegroundColor Yellow

$wixDir = Join-Path $rootDir "tools\wix"
$candleExe = Get-Command "candle.exe" -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Path
$lightExe  = Get-Command "light.exe" -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Path

if (-not $candleExe -or -not $lightExe) {
    $localCandle = Join-Path $wixDir "candle.exe"
    $localLight  = Join-Path $wixDir "light.exe"
    
    if (-not (Test-Path $localCandle) -or -not (Test-Path $localLight)) {
        Write-Host "[*] WiX Toolset not found in system PATH. Downloading WiX 3.11 binaries to tools\wix..." -ForegroundColor Cyan
        if (-not (Test-Path $wixDir)) { New-Item -ItemType Directory -Path $wixDir | Out-Null }
        
        $wixZip = Join-Path $wixDir "wix311-binaries.zip"
        $wixUrl = "https://github.com/wixtoolset/wix3/releases/download/wix3112rtm/wix311-binaries.zip"
        
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        Invoke-WebRequest -Uri $wixUrl -OutFile $wixZip -UseBasicParsing
        
        Write-Host "[*] Extracting WiX binaries..." -ForegroundColor Cyan
        Expand-Archive -Path $wixZip -DestinationPath $wixDir -Force
        Remove-Item $wixZip -Force
    }
    
    $candleExe = Join-Path $wixDir "candle.exe"
    $lightExe  = Join-Path $wixDir "light.exe"
}

Write-Host "    Candle: $candleExe" -ForegroundColor Gray
Write-Host "    Light:  $lightExe" -ForegroundColor Gray

# 4. Generate WiX manifest (harvest app directory & generate .wxs script)
Write-Host "[4/5] Building WiX XML Manifest with PATH Environment variable..." -ForegroundColor Yellow

$wxsPath = Join-Path $rootDir "build\LiteCodeInstaller.wxs"
$buildDir = Join-Path $rootDir "build"
if (-not (Test-Path $buildDir)) { New-Item -ItemType Directory -Path $buildDir | Out-Null }

# Harvest files from dist\LiteCodeJava using heat or custom generator
$heatExe = Join-Path (Split-Path $candleExe) "heat.exe"
$filesWxs = Join-Path $buildDir "Files.wxs"

if (Test-Path $heatExe) {
    Write-Host "[*] Harvesting application directory with heat.exe..." -ForegroundColor Cyan
    & $heatExe dir $appDir -cg AppFiles -dr INSTALLFOLDER -scom -sreg -sfrag -srd -gg -out $filesWxs
} else {
    Write-Host "[ERROR] heat.exe not found in WiX installation!" -ForegroundColor Red
    exit 1
}

# Main WiX installer definition
$wxsContent = @"
<?xml version="1.0" encoding="UTF-8"?>
<Wix xmlns="http://schemas.microsoft.com/wix/2006/wi">
    <Product Id="*" 
             Name="LiteCode Code Editor" 
             Language="1033" 
             Version="1.0.0.0" 
             Manufacturer="LiteCode Development" 
             UpgradeCode="8A73F912-3B1A-4C2D-9E5F-1A2B3C4D5E6F">
             
        <Package InstallerVersion="300" 
                 Compressed="yes" 
                 InstallScope="perMachine" 
                 Description="LiteCode Lightweight Code Editor with PATH Environment Variable Registration" />

        <MajorUpgrade DowngradeErrorMessage="A newer version of LiteCode is already installed." />
        <MediaTemplate EmbedCab="yes" />

        <Feature Id="ProductFeature" Title="LiteCode Editor" Level="1">
            <ComponentGroupRef Id="AppFiles" />
            <ComponentRef Id="ApplicationShortcut" />
            <ComponentRef Id="PathEnvironment" />
        </Feature>

        <Directory Id="TARGETDIR" Name="SourceDir">
            <Directory Id="ProgramFiles64Folder">
                <Directory Id="INSTALLFOLDER" Name="LiteCode" />
            </Directory>

            <Directory Id="ProgramMenuFolder">
                <Directory Id="ApplicationProgramsFolder" Name="LiteCode"/>
            </Directory>

            <Directory Id="DesktopFolder" Name="Desktop" />
        </Directory>

        <!-- Shortcuts Component -->
        <DirectoryRef Id="ApplicationProgramsFolder">
            <Component Id="ApplicationShortcut" Guid="C4B3A2D1-5E6F-7A8B-9C0D-1E2F3A4B5C6D">
                <Shortcut Id="ApplicationStartMenuShortcut"
                          Name="LiteCode"
                          Description="Lightweight Multi-Language Code Editor"
                          Target="[INSTALLFOLDER]LiteCodeJava.exe"
                          WorkingDirectory="INSTALLFOLDER" />
                <Shortcut Id="DesktopShortcut"
                          Directory="DesktopFolder"
                          Name="LiteCode"
                          Description="Lightweight Multi-Language Code Editor"
                          Target="[INSTALLFOLDER]LiteCodeJava.exe"
                          WorkingDirectory="INSTALLFOLDER" />
                <RemoveFolder Id="CleanUpShortcuts" Directory="ApplicationProgramsFolder" On="uninstall" />
                <RegistryValue Root="HKCU" Key="Software\LiteCode" Name="installed" Type="integer" Value="1" KeyPath="yes" />
            </Component>
        </DirectoryRef>

        <!-- System PATH Environment Variable Registration -->
        <DirectoryRef Id="INSTALLFOLDER">
            <Component Id="PathEnvironment" Guid="A7D43E19-2B8C-4E0F-9F1A-3D5C7E9B2F4E" KeyPath="yes">
                <Environment Id="PATH" 
                             Name="PATH" 
                             Value="[INSTALLFOLDER]" 
                             Permanent="no" 
                             Part="last" 
                             Action="set" 
                             System="yes"/>
            </Component>
        </DirectoryRef>
    </Product>
</Wix>
"@

Set-Content -Path $wxsPath -Value $wxsContent -Encoding UTF8

# 5. Compile WiX into MSI
Write-Host "[5/5] Compiling MSI installer with candle and light..." -ForegroundColor Yellow

$wixObjDir = Join-Path $buildDir "obj"
if (-not (Test-Path $wixObjDir)) { New-Item -ItemType Directory -Path $wixObjDir | Out-Null }

$mainObj  = Join-Path $wixObjDir "LiteCodeInstaller.wixobj"
$filesObj = Join-Path $wixObjDir "Files.wixobj"

& $candleExe -arch x64 -out $mainObj $wxsPath
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

& $candleExe -arch x64 -out $filesObj $filesWxs
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$finalMsiPath = Join-Path $rootDir $OutFile
$finalMsiDir  = Split-Path $finalMsiPath
if (-not (Test-Path $finalMsiDir)) { New-Item -ItemType Directory -Path $finalMsiDir | Out-Null }

& $lightExe -out $finalMsiPath $mainObj $filesObj -b $appDir -sval
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host ""
Write-Host "=======================================================" -ForegroundColor Green
Write-Host "  MSI Installer Created Successfully!" -ForegroundColor Green
Write-Host "  Installer Path: $finalMsiPath" -ForegroundColor Green
Write-Host "=======================================================" -ForegroundColor Green
Write-Host "Highlights:" -ForegroundColor Cyan
Write-Host "  - Automatically adds C:\Program Files\LiteCode to System PATH" -ForegroundColor Cyan
Write-Host "  - Installs Desktop & Start Menu Shortcuts" -ForegroundColor Cyan
Write-Host "  - Command line access via 'LiteCodeJava' and 'litecode'" -ForegroundColor Cyan
Write-Host ""
