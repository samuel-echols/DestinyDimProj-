package dd2r.controller;

import dd2r.model.ArmorCombination;
import dd2r.model.ArmorItem;
import dd2r.model.Loadout;
import dd2r.service.BungieApiService;
import dd2r.service.ExoticArmorService;
import dd2r.service.LoadoutService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/loadouts")
public class LoadoutController {

    private static final Logger log = LoggerFactory.getLogger(LoadoutController.class);

    @Autowired
    private LoadoutService loadoutService;

    @Autowired
    private BungieApiService bungieApiService;

    @Autowired
    private ExoticArmorService exoticArmorService;

    // Simple cache for armor data to avoid repeated API calls
    // Cache key: userId + "_" + characterClass
    private final Map<String, CachedArmorData> armorCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long CACHE_TTL_MS = 60_000; // 1 minute cache

    private static class CachedArmorData {
        final List<ArmorItem> armor;
        final long timestamp;

        CachedArmorData(List<ArmorItem> armor) {
            this.armor = armor;
            this.timestamp = System.currentTimeMillis();
        }

        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CACHE_TTL_MS;
        }
    }

    /**
     * Get all loadouts for the authenticated user
     */
    @GetMapping
    public ResponseEntity<List<Loadout>> getLoadouts(@AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        String userId = principal.getAttribute("membershipId");
        List<Loadout> loadouts = loadoutService.getLoadoutsForUser(userId);

        return ResponseEntity.ok(loadouts);
    }

    /**
     * Get a specific loadout by ID
     */
    @GetMapping("/{loadoutId}")
    public ResponseEntity<Loadout> getLoadout(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable String loadoutId) {

        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        String userId = principal.getAttribute("membershipId");
        Loadout loadout = loadoutService.getLoadout(userId, loadoutId);

        if (loadout == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(loadout);
    }

    /**
     * Create a new loadout
     */
    @PostMapping
    public ResponseEntity<Loadout> createLoadout(
            @AuthenticationPrincipal OAuth2User principal,
            @RequestBody Loadout loadout) {

        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        try {
            String userId = principal.getAttribute("membershipId");
            Loadout created = loadoutService.createLoadout(userId, loadout);
            return ResponseEntity.ok(created);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(400).body(null);
        }
    }

    /**
     * Update an existing loadout
     */
    @PutMapping("/{loadoutId}")
    public ResponseEntity<Loadout> updateLoadout(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable String loadoutId,
            @RequestBody Loadout loadout) {

        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        String userId = principal.getAttribute("membershipId");
        Loadout updated = loadoutService.updateLoadout(userId, loadoutId, loadout);

        if (updated == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(updated);
    }

    /**
     * Delete a loadout
     */
    @DeleteMapping("/{loadoutId}")
    public ResponseEntity<Void> deleteLoadout(
            @AuthenticationPrincipal OAuth2User principal,
            @PathVariable String loadoutId) {

        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        String userId = principal.getAttribute("membershipId");
        boolean deleted = loadoutService.deleteLoadout(userId, loadoutId);

        if (!deleted) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }

    /**
     * Find armor combinations that meet stat requirements
     */
    @PostMapping("/find-combinations")
    public ResponseEntity<Map<String, Object>> findCombinations(
            @AuthenticationPrincipal OAuth2User principal,
            @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient,
            @RequestBody Map<String, Object> request) {

        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        try {
            // Extract parameters from request
            String characterClass = (String) request.get("characterClass");
            String exoticName = (String) request.get("exoticName");
            Map<String, Integer> targetStats = (Map<String, Integer>) request.get("targetStats");

            // Handle page and pageSize - they may come as Integer or Double from JSON
            int page = 1;
            int pageSize = 50;
            if (request.containsKey("page")) {
                Object pageObj = request.get("page");
                page = (pageObj instanceof Number) ? ((Number) pageObj).intValue() : 1;
            }
            if (request.containsKey("pageSize")) {
                Object pageSizeObj = request.get("pageSize");
                pageSize = (pageSizeObj instanceof Number) ? ((Number) pageSizeObj).intValue() : 50;
            }

            log.info("Finding combinations for class: {}, exotic: {}, targetStats: {}",
                    characterClass, exoticName, targetStats);

            // Get armor using cache for performance
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            List<ArmorItem> armor = getCachedArmor(principal, accessToken, characterClass);

            log.info("Total armor pieces available for {}: {}", characterClass, armor.size());

            // Find combinations with pagination
            Map<String, Object> result = loadoutService.findArmorCombinationsWithPagination(
                    armor, targetStats, exoticName, page, pageSize);

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Error finding combinations", e);
            return ResponseEntity.status(500).build();
        }
    }

    /**
     * Get available exotic armor for a character class
     * Uses static exotic list for instant loading (no API calls needed)
     */
    @GetMapping("/exotics/{characterClass}")
    public ResponseEntity<List<Map<String, Object>>> getExotics(
            @PathVariable String characterClass) {

        try {
            // Use static exotic service - instant response, no authentication needed
            List<Map<String, Object>> exotics = exoticArmorService.getAllExotics(characterClass);

            log.debug("Returning {} exotics for {}", exotics.size(), characterClass);
            return ResponseEntity.ok(exotics);
        } catch (Exception e) {
            log.error("Error getting exotics", e);
            return ResponseEntity.status(500).build();
        }
    }

    /**
     * Get cached armor data or fetch fresh if not cached/expired
     */
    private List<ArmorItem> getCachedArmor(OAuth2User principal, String accessToken, String characterClass) {
        String userId = principal.getAttribute("membershipId");
        String cacheKey = userId + "_" + characterClass.toLowerCase();

        // Check cache
        CachedArmorData cached = armorCache.get(cacheKey);
        if (cached != null && !cached.isExpired()) {
            log.debug("Using cached armor data for {} (age: {}ms)", characterClass,
                     System.currentTimeMillis() - cached.timestamp);
            return cached.armor;
        }

        // Fetch fresh data
        log.info("Fetching fresh armor data for {}", characterClass);
        List<ArmorItem> armor = bungieApiService.getCharacterArmorItems(principal, accessToken, characterClass.toLowerCase());

        // Get target class type (0=Titan, 1=Hunter, 2=Warlock)
        int targetClassType = getClassType(characterClass);

        // Also get vault armor filtered by class
        List<ArmorItem> vaultArmor = bungieApiService.getVaultArmor(principal, accessToken);
        vaultArmor.stream()
                .filter(item -> item.getClassType() != null &&
                        (item.getClassType() == targetClassType || item.getClassType() == 3))
                .forEach(armor::add);

        log.info("Fetched {} armor pieces for {}", armor.size(), characterClass);

        // Cache the result
        armorCache.put(cacheKey, new CachedArmorData(armor));

        // Clean up expired entries (simple cleanup)
        armorCache.entrySet().removeIf(entry -> entry.getValue().isExpired());

        return armor;
    }

    /**
     * Convert character class name to Bungie class type integer
     */
    private int getClassType(String characterClass) {
        return switch (characterClass.toLowerCase()) {
            case "titan" -> 0;
            case "hunter" -> 1;
            case "warlock" -> 2;
            default -> 3; // Any
        };
    }
}
