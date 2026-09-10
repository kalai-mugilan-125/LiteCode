@echo off
setlocal enabledelayedexpansion

echo =======================================================
echo          LiteCode Java - Build and Package Script
echo =======================================================
echo.

:: 1. Compile and package the fat JAR using Maven
echo [*] Step 1/3: Compiling and packaging fat JAR with Maven...
call mvn clean package -DskipTests
if %ERRORLEVEL% neq 0 (
    echo [!] Build failed! Please check Maven output above.
    pause
    exit /b %ERRORLEVEL%
)

:: 2. Ensure directories exist
echo [*] Step 2/3: Deploying updated JAR to dist and package-input...
if not exist "dist\LiteCodeJava\app" mkdir "dist\LiteCodeJava\app"
if not exist "package-input" mkdir "package-input"

copy /Y "target\java-code-editor-1.0.0.jar" "dist\LiteCodeJava\app\java-code-editor-1.0.0.jar" >nul
copy /Y "target\java-code-editor-1.0.0.jar" "package-input\java-code-editor-1.0.0.jar" >nul
if exist "languages.json" (
    copy /Y "languages.json" "dist\LiteCodeJava\app\languages.json" >nul
    copy /Y "languages.json" "package-input\languages.json" >nul
)

:: 3. Done
echo [*] Step 3/3: Build complete!
echo.
echo =======================================================
echo  SUCCESS: Updated JAR deployed to dist\LiteCodeJava\app\
echo  You can now run: dist\LiteCodeJava\LiteCodeJava.exe
echo =======================================================
echo.
pause
