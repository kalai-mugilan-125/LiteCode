#!/usr/bin/env bash
# =============================================================================
# LiteCode - macOS Packaging & Installer Generation Script
# Produces .dmg, .pkg, and standalone LiteCode.app with PATH CLI support
# =============================================================================

set -e

echo "======================================================="
echo "       LiteCode - macOS Packaging System               "
echo "======================================================="
echo ""

APP_NAME="LiteCode"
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

mkdir -p package-input dist/mac

cp -f "$TARGET_JAR" package-input/
if [ -f "languages.json" ]; then
    cp -f languages.json package-input/
fi

# 2. Build macOS App Bundle (.app)
echo "[2/4] Generating standalone macOS Application Bundle (LiteCode.app)..."
rm -rf dist/mac/app-image
jpackage --type app-image \
         --name "$APP_NAME" \
         --input package-input \
         --main-jar "$MAIN_JAR" \
         --main-class "$MAIN_CLASS" \
         --mac-package-name "$APP_NAME" \
         --dest dist/mac/app-image

APP_DIR="dist/mac/app-image/${APP_NAME}.app"

# Copy languages.json inside Resources or app folder if needed
if [ -f "languages.json" ]; then
    cp -f languages.json "$APP_DIR/Contents/app/" 2>/dev/null || cp -f languages.json "$APP_DIR/Contents/Resources/" 2>/dev/null || true
fi

# 3. Create CLI Launcher Helper for terminal PATH access
echo "[3/4] Adding CLI launcher script for macOS..."
cat << 'EOF' > dist/mac/install-cli.sh
#!/usr/bin/env bash
# Adds 'litecode' CLI command to macOS PATH
set -e

echo "[*] Linking LiteCode to /usr/local/bin/litecode..."
sudo mkdir -p /usr/local/bin
sudo ln -sf "/Applications/LiteCode.app/Contents/MacOS/LiteCode" /usr/local/bin/litecode
sudo ln -sf "/Applications/LiteCode.app/Contents/MacOS/LiteCode" /usr/local/bin/LiteCodeJava

echo ""
echo "======================================================="
echo "  LiteCode CLI installed!"
echo "  You can now launch the editor by typing: litecode"
echo "======================================================="
EOF
chmod +x dist/mac/install-cli.sh

# 4. Generate .dmg and .pkg Disk Image Installers
echo "[4/4] Building .dmg and .pkg macOS installers..."

echo "[*] Building .dmg Drag-and-Drop installer..."
jpackage --type dmg \
         --name "$APP_NAME" \
         --app-version "$APP_VERSION" \
         --input package-input \
         --main-jar "$MAIN_JAR" \
         --main-class "$MAIN_CLASS" \
         --mac-package-name "$APP_NAME" \
         --dest dist/mac || echo "[WARN] .dmg packaging skipped or failed."

echo "[*] Building .pkg installer package..."
jpackage --type pkg \
         --name "$APP_NAME" \
         --app-version "$APP_VERSION" \
         --input package-input \
         --main-jar "$MAIN_JAR" \
         --main-class "$MAIN_CLASS" \
         --mac-package-name "$APP_NAME" \
         --dest dist/mac || echo "[WARN] .pkg packaging skipped or failed."

echo ""
echo "======================================================="
echo "  macOS Packages Created in dist/mac/"
echo "======================================================="
ls -lh dist/mac/*.dmg dist/mac/*.pkg 2>/dev/null || true
