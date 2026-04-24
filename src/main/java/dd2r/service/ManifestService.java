package dd2r.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import jakarta.annotation.PostConstruct;
import java.io.*;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class ManifestService {

    private static final Logger log = LoggerFactory.getLogger(ManifestService.class);
    private static final String BUNGIE_API_BASE = "https://www.bungie.net/Platform";
    private static final String BUNGIE_BASE = "https://www.bungie.net";

    @Value("${bungie.api-key}")
    private String apiKey;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    private String manifestDbPath;
    private String currentManifestVersion;

    public ManifestService() {
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    @PostConstruct
    public void initialize() {
        try {
            log.info("Initializing Manifest Service...");
            downloadAndExtractManifest();
        } catch (Exception e) {
            log.error("Failed to initialize manifest", e);
        }
    }

    /**
     * Downloads and extracts the Destiny 2 manifest SQLite database
     */
    private void downloadAndExtractManifest() throws Exception {
        log.info("Fetching manifest metadata from Bungie API...");

        // Get manifest metadata
        String manifestUrl = BUNGIE_API_BASE + "/Destiny2/Manifest/";
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-API-Key", apiKey);

        HttpEntity<String> entity = new HttpEntity<>(headers);
        ResponseEntity<String> response = restTemplate.exchange(manifestUrl, HttpMethod.GET, entity, String.class);

        JsonNode root = objectMapper.readTree(response.getBody());
        JsonNode responseNode = root.path("Response");

        // Get English manifest path
        String manifestPath = responseNode.path("mobileWorldContentPaths").path("en").asText();
        String version = responseNode.path("version").asText();

        log.info("Current manifest version: {}", version);

        // Check if we already have this version
        Path manifestDir = Paths.get("manifest");
        Files.createDirectories(manifestDir);
        Path versionFile = manifestDir.resolve("version.txt");

        if (Files.exists(versionFile)) {
            String storedVersion = Files.readString(versionFile).trim();
            if (storedVersion.equals(version)) {
                log.info("Manifest is up to date (version: {})", version);
                manifestDbPath = manifestDir.resolve("manifest.db").toString();
                currentManifestVersion = version;
                return;
            }
        }

        log.info("Downloading new manifest from: {}", manifestPath);

        // Download the manifest zip file
        String downloadUrl = BUNGIE_BASE + manifestPath;
        Path zipPath = manifestDir.resolve("manifest.zip");

        try (InputStream in = new URL(downloadUrl).openStream()) {
            Files.copy(in, zipPath, StandardCopyOption.REPLACE_EXISTING);
        }

        log.info("Extracting manifest database...");

        // Extract the SQLite database from the zip
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    Path extractPath = manifestDir.resolve("manifest.db");
                    Files.copy(zis, extractPath, StandardCopyOption.REPLACE_EXISTING);
                    log.info("Extracted database to: {}", extractPath);
                    manifestDbPath = extractPath.toString();
                    break;
                }
            }
        }

        // Save version info
        Files.writeString(versionFile, version);
        currentManifestVersion = version;

        // Clean up zip file
        Files.deleteIfExists(zipPath);

        log.info("Manifest download and extraction complete!");
    }

    /**
     * Query the manifest for an item definition
     * @param itemHash The item hash (unsigned 32-bit integer)
     * @return JSON string of the item definition, or null if not found
     */
    public String getItemDefinition(long itemHash) {
        if (manifestDbPath == null) {
            log.warn("Manifest not initialized");
            return null;
        }

        // Convert unsigned hash to signed integer for SQLite
        int signedHash = (int) itemHash;
        if (itemHash > Integer.MAX_VALUE) {
            signedHash = (int) (itemHash - 4294967296L);
        }

        String sql = "SELECT json FROM DestinyInventoryItemDefinition WHERE id = ?";

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + manifestDbPath);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, signedHash);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                return rs.getString("json");
            }

        } catch (Exception e) {
            log.error("Error querying manifest for hash {}: {}", itemHash, e.getMessage());
        }

        return null;
    }

    /**
     * Check if manifest is ready
     */
    public boolean isReady() {
        return manifestDbPath != null && Files.exists(Paths.get(manifestDbPath));
    }

    /**
     * Get current manifest version
     */
    public String getCurrentVersion() {
        return currentManifestVersion;
    }
}
