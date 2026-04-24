# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Destiny2DimRaw is a Spring Boot 3.5.6 application that integrates with the Bungie.net API for Destiny 2. It uses OAuth2 authentication with Bungie and runs on HTTPS (port 8443) with form-based login.

## Build and Run Commands

**Build the project:**
```bash
./mvnw clean package
```

**Run the application:**
```bash
./mvnw spring-boot:run
```
OAuth2 will be automatically enabled if environment variables are set, disabled otherwise.

**Run for production:**
```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=prod
```

**Run tests:**
```bash
./mvnw test
```

**Run a single test:**
```bash
./mvnw test -Dtest=ClassName#methodName
```

## Architecture

### Technology Stack
- Java 21
- Spring Boot 3.5.6
- Spring Security with OAuth2 client
- Maven build system
- HTTPS with PKCS12 keystore

### Configuration Architecture

**Application Profiles:**
- **Default profile** (`application.yml`): Contains all base configuration including OAuth2 settings
- **Production profile** (`application-prod.yml`): Overrides port, SSL certificate path, and redirect URI for production

The application uses environment variables for Bungie.net OAuth2 integration:
- `BUNGIE_CLIENT_ID` - OAuth2 client identifier
- `BUNGIE_CLIENT_SECRET` - OAuth2 client secret
- `BUNGIE_API_KEY` - Bungie API key for API requests

**SSL Configuration:**
- Application runs on port 8443 with SSL enabled
- Keystore file: `src/main/resources/keystore.p12` (committed to repo for dev convenience)
- Keystore password: "changeit" (configured in application.yml)
- For production, use external keystore with `application-prod.yml`

### Security Flow

The security configuration (src/main/java/dd2r/config/SecurityConfig.java) has two modes:

**With OAuth2 Profile (when `ClientRegistrationRepository` bean exists):**
1. Public access to `/`, `/css/**`, and `/error` endpoints
2. OAuth2 login initiated at `/oauth2/authorization/bungie`
3. Authenticated access required for all other endpoints (e.g., `/dashboard`)
4. Successful OAuth2 login redirects to `/dashboard`
5. Logout available at `/logout`, redirects to `/?logout`

**Without OAuth2 Profile (default):**
1. All endpoints are publicly accessible
2. CSRF protection disabled
3. Login button disabled with helpful error message
4. Useful for testing SSL setup before configuring OAuth2 credentials

**OAuth2 Configuration:**
- Provider: Bungie.net
- Authorization URI: https://www.bungie.net/en/OAuth/Authorize
- Token URI: https://www.bungie.net/Platform/App/OAuth/token/
- Grant type: authorization_code
- Redirect URI pattern: `{baseUrl}/login/oauth2/code/{registrationId}` (automatically handled by Spring Security)
- Actual redirect URL for Bungie app registration: `https://localhost:8443/login/oauth2/code/bungie`

**OAuth2 User Attributes:**
The `WebController.dashboard()` method extracts user information from the OAuth2User principal:
- `displayName` - Bungie display name
- `membershipId` - Bungie membership ID
- `authorities` - Spring Security granted authorities

### Application Structure

**Package: dd2r**
- Main application class: `Destiny2DimRawApplication.java`

**Package: dd2r.config**
- `SecurityConfig.java` - Spring Security configuration with OAuth2 login
- `WebController.java` - MVC controller handling `/` (home/login page) and `/dashboard` routes

**Templates (Active):**
- `auth-login.html` - Landing page with "Sign in with Bungie.net" button
- `dashboard.html` - Post-authentication dashboard showing Bungie user info and authorities
- `home-page.html` - Main dashboard home page
- `inventory-page.html` - Character inventory (weapons and armor combined with filters)
- `vault-page-virtual.html` - **Production vault page with virtual scrolling** (optimized for 500+ items)
- `loadout-page.html` - Loadout management

**Archived Templates:**
See `code-archive/README.md` for historical template variations that were replaced by optimized versions.

### Notes on Dependencies

**Active dependencies:**
- `spring-boot-starter-oauth2-client` - OAuth2 client support (transitively includes spring-security-oauth2-client)
- `spring-boot-starter-thymeleaf` - Template engine for HTML views
- `thymeleaf-extras-springsecurity6` - Thymeleaf integration with Spring Security
- `spring-boot-starter-cache` - Spring caching support
- `spring-boot-devtools` - Live reload during development
- `sqlite-jdbc` - Local Bungie manifest database
