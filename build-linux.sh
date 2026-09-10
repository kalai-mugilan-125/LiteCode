#!/usr/bin/env bash
# =============================================================================
# LiteCode - Linux Packaging & Installer Generation Script
# Produces .deb, .rpm, and standalone .tar.gz packages with PATH registration
# =============================================================================

set -e

echo "======================================================="
echo "       LiteCode - Linux Packaging System               "
echo "======================================================="
echo ""

APP_NAME="litecode"
APP_DISPLAY_NAME="LiteCode"
APP_VERSION="1.0.0"
MAIN_CLASS="com.editor.Main"
MAIN_JAR="java-code-editor-${APP_VERSION}.jar"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

# 1. Build universal Fat JAR
echo "[1/4] Building JAR with Maven..."
mvn clean package -DskipTests

TARGET_JAR="target/${MAIN_JAR}"
if [ ! -f "$TARGET_JAR" ]; then
    echo "[ERROR] Maven output JAR not found at $TARGET_JAR"
    exit 1
fi

mkdir -p package-input dist/linux

cp -f "$TARGET_JAR" package-input/
if [ -f "languages.json" ]; then
    cp -f languages.json package-input/
fi

# 2. Build Linux App Image (Standalone Runtime + Launcher)
echo "[2/4] Generating standalone Linux app image with jpackage..."
rm -rf dist/linux/app-image
jpackage --type app-image \
         --name "$APP_NAME" \
         --input package-input \
         --main-jar "$MAIN_JAR" \
         --main-class "$MAIN_CLASS" \
         --dest dist/linux/app-image

APP_IMAGE_DIR="dist/linux/app-image/$APP_NAME"

# Copy languages.json inside app directory if present
if [ -f "languages.json" ]; then
    cp -f languages.json "$APP_IMAGE_DIR/lib/app/" 2>/dev/null || cp -f languages.json "$APP_IMAGE_DIR/"
fi

# 3. Create standalone Portable Tarball with install.sh
echo "[3/4] Creating universal Linux tarball & installer..."

cat << 'EOF' > "$APP_IMAGE_DIR/install.sh"
#!/usr/bin/env bash
# LiteCode Linux System Installer
set -e

if [ "$EUID" -ne 0 ]; then
  echo "[!] Please run with sudo: sudo ./install.sh"
  exit 1
fi

INSTALL_DIR="/opt/litecode"
echo "[*] Installing LiteCode to $INSTALL_DIR..."
mkdir -p "$INSTALL_DIR"
cp -r ./* "$INSTALL_DIR/"

echo "[*] Creating PATH symlink in /usr/local/bin/litecode..."
ln -sf "$INSTALL_DIR/bin/litecode" /usr/local/bin/litecode
ln -sf "$INSTALL_DIR/bin/litecode" /usr/local/bin/LiteCodeJava 2>/dev/null || true

echo "[*] Registering Desktop Entry..."
mkdir -p /usr/share/applications
cat << 'DESKTOP' > /usr/share/applications/litecode.desktop
[Desktop Entry]
Name=LiteCode
Comment=Lightweight Code Editor
Exec=/usr/local/bin/litecode %F
Terminal=false
Type=Application
Categories=Development;IDE;TextEditor;
StartupNotify=true
DESKTOP

chmod +x /usr/local/bin/litecode
chmod +x /usr/share/applications/litecode.desktop

echo ""
echo "======================================================="
echo "  LiteCode Installed Successfully on Linux!"
echo "  Accessible from anywhere in terminal via: litecode"
echo "======================================================="
EOF

chmod +x "$APP_IMAGE_DIR/install.sh"

TAR_OUT="dist/linux/LiteCode-${APP_VERSION}-Linux-x64.tar.gz"
tar -czf "$TAR_OUT" -C "dist/linux/app-image" "$APP_NAME"
echo "    Created: $TAR_OUT"

# 4. Generate .deb and .rpm packages if supported
echo "[4/4] Building .deb and .rpm native packages..."

# Debian package (.deb)
if command -v dpkg-deb >/dev/null 2>&1 || command -v dpkg >/dev/null 2>&1; then
    echo "[*] Packaging Debian/Ubuntu .deb installer..."
    jpackage --type deb \
             --name "$APP_NAME" \
             --app-version "$APP_VERSION" \
             --input package-input \
             --main-jar "$MAIN_JAR" \
             --main-class "$MAIN_CLASS" \
             --linux-shortcut \
             --linux-menu-group "Development;IDE;" \
             --dest dist/linux || echo "[WARN] .deb packaging skipped or failed."
fi

# RPM package (.rpm)
if command -v rpmbuild >/dev/null 2>&1; then
    echo "[*] Packaging Fedora/RHEL .rpm installer..."
    jpackage --type rpm \
             --name "$APP_NAME" \
             --app-version "$APP_VERSION" \
             --input package-input \
             --main-jar "$MAIN_JAR" \
             --main-class "$MAIN_CLASS" \
             --linux-shortcut \
             --linux-menu-group "Development;IDE;" \
             --dest dist/linux || echo "[WARN] .rpm packaging skipped or failed."
fi

echo ""
echo "======================================================="
echo "  Linux Packages Created in dist/linux/"
echo "======================================================="
ls -lh dist/linux/*.deb dist/linux/*.rpm dist/linux/*.tar.gz 2>/dev/null || true
