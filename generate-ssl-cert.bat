@echo off
REM SSL Certificate Generation Script for Destiny2DimRaw
REM This script generates a self-signed certificate for local development

echo ===============================================
echo Destiny2DimRaw SSL Certificate Generator
echo ===============================================
echo.

REM Check if keytool is available
where keytool >nul 2>&1
if %errorlevel% neq 0 (
    echo ERROR: keytool not found in PATH
    echo Please ensure Java JDK is installed and JAVA_HOME is set
    exit /b 1
)

echo Generating new keystore with proper SAN for localhost...
keytool -genkeypair -alias destiny2dimraw -keyalg RSA -keysize 2048 ^
  -storetype PKCS12 -keystore src\main\resources\keystore.p12 ^
  -storepass changeit -validity 3650 ^
  -dname "CN=localhost, OU=Development, O=Destiny2DimRaw, L=City, ST=State, C=US" ^
  -ext "SAN=DNS:localhost,IP:127.0.0.1" -noprompt

if %errorlevel% neq 0 (
    echo ERROR: Failed to generate keystore
    exit /b 1
)

echo.
echo Exporting certificate for browser/OS trust installation...
keytool -exportcert -alias destiny2dimraw -keystore src\main\resources\keystore.p12 ^
  -storepass changeit -file localhost.cer -rfc

if %errorlevel% neq 0 (
    echo ERROR: Failed to export certificate
    exit /b 1
)

echo.
echo ===============================================
echo SUCCESS! SSL certificate generated
echo ===============================================
echo.
echo Certificate files created:
echo   - src\main\resources\keystore.p12 (keystore for application)
echo   - localhost.cer (certificate for trusting in browser/OS)
echo.
echo Next steps:
echo   1. Run the application: mvnw spring-boot:run
echo   2. Trust the certificate (see SSL_SETUP.md for instructions)
echo   3. Access https://localhost:8443
echo.
echo Certificate valid for 10 years
echo ===============================================

pause
