# Destiny 2 DIM Raw

A Spring Boot application that integrates with the Bungie.net API using OAuth2 authentication to access Destiny 2 player data.

## Prerequisites

- Java 21
- Maven 3.6+
- (Optional) A Bungie.net developer account with an OAuth2 application registered

---

## Quick Start

### Option 1: Test Without OAuth2 (Fastest)

```bash
# Generate SSL certificate (one-time setup)
./generate-ssl-cert.bat  # Windows
./generate-ssl-cert.sh   # Mac/Linux

# Start application
./mvnw spring-boot:run

# Open browser: https://localhost:8443
```

You'll see the login page with OAuth2 disabled — this confirms SSL is working.

### Option 2: Full OAuth2 Setup

1. **Register your application** at [Bungie.net Applications](https://www.bungie.net/en/Application):
   - Set OAuth Client Type to "Confidential"
   - Add redirect URL: `https://localhost:8443/login/oauth2/code/bungie`
   - Note your Client ID, Client Secret, and API Key

2. **Set environment variables** in the terminal where you'll run Maven:

   **Windows (Command Prompt):**
   ```cmd
   set BUNGIE_CLIENT_ID=your_client_id
   set BUNGIE_CLIENT_SECRET=your_client_secret
   set BUNGIE_API_KEY=your_api_key
   ```

   **Windows (PowerShell):**
   ```powershell
   $env:BUNGIE_CLIENT_ID="your_client_id"
   $env:BUNGIE_CLIENT_SECRET="your_client_secret"
   $env:BUNGIE_API_KEY="your_api_key"
   ```

   **Mac/Linux:**
   ```bash
   export BUNGIE_CLIENT_ID=your_client_id
   export BUNGIE_CLIENT_SECRET=your_client_secret
   export BUNGIE_API_KEY=your_api_key
   ```

3. **Run the application:**
   ```bash
   ./mvnw spring-boot:run
   ```

4. Navigate to `https://localhost:8443`, click "Sign in with Bungie.net", and authorize.

---

## Build Commands

```bash
./mvnw clean package                                      # Build
./mvnw spring-boot:run                                    # Run (OAuth2 auto-enabled if env vars set)
./mvnw spring-boot:run -Dspring-boot.run.profiles=prod    # Run for production
./mvnw test                                               # Run all tests
./mvnw test -Dtest=ClassName#methodName                   # Run a single test
./mvnw clean package -DskipTests                          # Build without tests
```

---

## SSL Certificate Setup

The application runs on HTTPS (port 8443). A self-signed certificate is used for local development.

### Generate Certificate

```bash
./generate-ssl-cert.bat   # Windows
./generate-ssl-cert.sh    # Mac/Linux
```

Or manually:
```bash
keytool -genkeypair -alias destiny2dimraw -keyalg RSA -keysize 2048 \
  -storetype PKCS12 -keystore src/main/resources/keystore.p12 \
  -storepass changeit -validity 3650 \
  -dname "CN=localhost, OU=Development, O=Destiny2DimRaw, L=City, ST=State, C=US" \
  -ext "SAN=DNS:localhost,IP:127.0.0.1" -noprompt

keytool -exportcert -alias destiny2dimraw -keystore src/main/resources/keystore.p12 \
  -storepass changeit -file localhost.cer -rfc
```

### Handle "Connection Not Secure" Warning

**Quick way** — accept the browser warning:
- **Chrome/Edge**: "Advanced" → "Proceed to localhost (unsafe)"
- **Firefox**: "Advanced" → "Accept the Risk and Continue"
- **Safari**: "Show Details" → "visit this website" → "Visit Website"

**Better way** — trust the certificate to eliminate warnings permanently:

**Windows:**
```powershell
# PowerShell as Administrator
Import-Certificate -FilePath "localhost.cer" -CertStoreLocation Cert:\LocalMachine\Root
```
Or double-click `localhost.cer` → "Install Certificate" → "Trusted Root Certification Authorities".

**macOS:**
```bash
sudo security add-trusted-cert -d -r trustRoot -k /Library/Keychains/System.keychain localhost.cer
```

**Linux (Ubuntu/Debian):**
```bash
sudo cp localhost.cer /usr/local/share/ca-certificates/localhost.crt
sudo update-ca-certificates
# Chrome/Chromium:
certutil -d sql:$HOME/.pki/nssdb -A -t "P,," -n "localhost" -i localhost.cer
```

### Production SSL Certificate

**Let's Encrypt (free):**
```bash
sudo certbot certonly --standalone -d yourdomain.com

sudo openssl pkcs12 -export \
  -in /etc/letsencrypt/live/yourdomain.com/fullchain.pem \
  -inkey /etc/letsencrypt/live/yourdomain.com/privkey.pem \
  -out /path/to/keystore.p12 \
  -name destiny2dimraw \
  -passout pass:your-secure-password
```

Update `application-prod.yml`:
```yaml
server:
  port: 443
  ssl:
    enabled: true
    key-store: file:/path/to/keystore.p12
    key-store-password: your-secure-password
    key-store-type: PKCS12
```

---

## Configuration

### How OAuth2 Auto-Detection Works

The app automatically enables/disables OAuth2 based on whether credentials are provided — no profile flag needed.

- **With env vars**: OAuth2 enabled, "Sign in with Bungie.net" button active
- **Without env vars**: All endpoints public, login page shows configuration message

`SecurityConfig.java` uses conditional beans:
```java
@Bean
@ConditionalOnBean(ClientRegistrationRepository.class)
public SecurityFilterChain securityFilterChain(HttpSecurity http) { ... }  // OAuth2 enabled

@Bean
@ConditionalOnMissingBean(ClientRegistrationRepository.class)
public SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) { ... }  // Open access
```

### Application Profiles

- **Default** (`application.yml`): Development config with local keystore and empty OAuth2 defaults (`${BUNGIE_CLIENT_ID:}`)
- **Production** (`application-prod.yml`): Overrides port to 443, external SSL cert path, production redirect URI

### Production Deployment

1. Use `application-prod.yml`
2. Get a valid SSL certificate (Let's Encrypt or commercial CA)
3. Store certificate outside the application directory
4. Use environment variables for all secrets — never hardcode them
5. Update Bungie app registration with production redirect URI
6. Run: `./mvnw spring-boot:run -Dspring-boot.run.profiles=prod`

---

## Architecture

### Technology Stack

- Java 21
- Spring Boot 3.5.6
- Spring Security with OAuth2 client
- Maven build system
- HTTPS with PKCS12 keystore

### Project Structure

```
src/main/java/dd2r/
├── Destiny2DimRawApplication.java
├── config/
│   ├── SecurityConfig.java          # Spring Security & OAuth2 (conditional beans)
│   ├── WebController.java           # MVC routes
│   ├── BungieOAuth2Config.java
│   ├── BungieTokenResponseConverter.java
│   └── CacheConfig.java
├── controller/
│   └── LoadoutController.java
├── service/
│   ├── BungieApiService.java        # Bungie API calls, caching
│   ├── ItemDefinitionService.java   # Manifest lookups
│   ├── ExoticArmorService.java
│   ├── LoadoutService.java
│   └── ManifestService.java
└── model/
    ├── ArmorItem.java
    ├── WeaponItem.java
    └── ...

src/main/resources/
├── application.yml
├── templates/
│   ├── auth-login.html              # Landing/login page
│   ├── home-page.html               # Main dashboard
│   ├── inventory-page.html          # Character inventory (weapons + armor)
│   ├── vault-page-virtual.html      # Vault with virtual scrolling (production)
│   └── loadout-page.html            # Loadout management
└── static/
    ├── styles.css
    └── loadout-script.js
```

### Security Flow

**OAuth2 enabled:**
1. Public access to `/`, `/css/**`, `/error`
2. OAuth2 login at `/oauth2/authorization/bungie`
3. All other endpoints require authentication
4. Successful login redirects to `/dashboard` → `/dashboard/home`
5. Logout at `/logout`, redirects to `/?logout`

**OAuth2 disabled:**
1. All endpoints publicly accessible
2. CSRF protection disabled

### OAuth2 Configuration

- Provider: Bungie.net
- Authorization URI: `https://www.bungie.net/en/OAuth/Authorize`
- Token URI: `https://www.bungie.net/Platform/App/OAuth/token/`
- Grant type: authorization_code
- Dev redirect URI: `https://localhost:8443/login/oauth2/code/bungie`

**OAuth2User attributes available after login:**
- `displayName` — Bungie display name
- `membershipId` — Bungie membership ID

---

## Performance

### Single API Call Architecture

The home page uses a single unified Bungie API call (`/api/profile/complete`) with components:
- `102` — ProfileInventories (Vault)
- `200` — Characters
- `201` — CharacterInventories
- `205` — CharacterEquipment
- `300` — ItemInstances
- `304` — ItemStats

This reduced load from 9 separate API calls to 1 (3-5x faster).

### Virtual Scrolling (Vault Page)

`vault-page-virtual.html` only renders visible items + a small buffer instead of all 500+ vault items. This reduces DOM nodes from ~500 to ~50-100 and keeps scroll performance at 60 FPS.

Key constants:
```javascript
const ITEM_HEIGHT = 236;   // card height (220px) + gap (16px)
const BUFFER_ROWS = 2;     // extra rows above/below viewport
```

### Loadout Search — Dominance Pruning

Before searching armor combinations, each slot is pruned using Pareto dominance: if armor A is ≥ B in all target stats and strictly better in at least one, B is discarded. This reduces ~102M combinations to ~7M (~93% reduction), cutting search time from 5-15s to 0.5-2s.

### Loadout Cache

`LoadoutController` caches armor data per user per class (`ConcurrentHashMap`, 60-second TTL). This makes repeated exotic selections and combination searches near-instant after the first fetch.

### Combination Search Correctness

- **Deduplication**: Input armor deduplicated by instance ID; output combinations deduplicated by the 5-piece instance ID key
- **No early limit**: Filtering happens before `.limit()` so low-stat searches don't return 0 results

### Bucket Hash Reference

| Hash | Slot |
|---|---|
| `1498876634` | Kinetic Weapons |
| `2465295065` | Energy Weapons |
| `953998645` | Power Weapons |
| `3448274439` | Helmet |
| `3551918588` | Gauntlets |
| `14239492` | Chest Armor |
| `20886954` | Leg Armor |
| `1585787867` | Class Item |
| `138197802` | General Vault |

---

## Troubleshooting

**Application won't start:**
```bash
./mvnw clean install
./mvnw spring-boot:run
```

**"OAuth2 is not configured" message:** Expected when env vars are not set. Set `BUNGIE_CLIENT_ID`, `BUNGIE_CLIENT_SECRET`, `BUNGIE_API_KEY` in the same terminal session where you run Maven.

**"Client id must not be empty" error:** Shouldn't occur with the `:}` fallback syntax in `application.yml`. Check env vars aren't explicitly set to empty strings.

**Can't access https://localhost:8443:** Check the application started ("Started Destiny2DimRawApplication" in logs), verify port 8443 isn't blocked by firewall.

**"NET::ERR_CERT_AUTHORITY_INVALID" persists after trusting:** Clear browser cache, restart browser, verify certificate is in the correct trust store with correct SAN entries.

**"Connection refused" on production:** Ensure port 443 is open in firewall; on Linux, port 443 may require root to bind.

**OAuth2 redirect fails:** Verify Bungie app registration redirect URL matches exactly: `https://localhost:8443/login/oauth2/code/bungie`.

---

## Code Archive

`code-archive/` preserves historical template variations replaced by optimized versions:

- **vault-page.html** — original server-side Thymeleaf rendering (route removed)
- **vault-page-v2.html** — parallel loading, client-side (route removed)
- **vault-page-enhanced.html** — intermediate attempt (route removed)
- **inventory-vault-combined.html** / **inventory-vault-dim-style.html** — combined vault/inventory experiments (routes removed)
- **armor-page.html** / **weapons-page.html** — split armor/weapons pages, consolidated into `inventory-page.html` (routes removed)

To restore any archived file: copy it back to `src/main/resources/templates/` and add a route handler in `WebController.java`.

---

## Resources

- [Bungie.net API Documentation](https://bungie-net.github.io/multi/index.html)
- [Spring Security OAuth2 Client](https://docs.spring.io/spring-security/reference/servlet/oauth2/client/index.html)
- [Destiny 2 API on GitHub](https://github.com/Bungie-net/api)
