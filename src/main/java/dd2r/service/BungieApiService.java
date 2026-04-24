package dd2r.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dd2r.model.ArmorItem;
import dd2r.model.WeaponItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
public class BungieApiService {

    private static final Logger log = LoggerFactory.getLogger(BungieApiService.class);

    private static final String BUNGIE_API_BASE = "https://www.bungie.net/Platform";
    private static final String BUNGIE_ICON_BASE = "https://www.bungie.net";

    @Value("${bungie.api-key}")
    private String apiKey;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final ItemDefinitionService itemDefinitionService;

    @Autowired
    private CacheManager cacheManager;

    // Self-injection to allow @Cacheable to work on fetchRawProfile calls within this class
    @Lazy
    @Autowired
    private BungieApiService self;

    public BungieApiService(ItemDefinitionService itemDefinitionService) {
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
        this.itemDefinitionService = itemDefinitionService;
    }

    /**
     * Fetches the raw Bungie profile JSON with all needed components in a single API call.
     * Cached per user so all downstream methods share one HTTP request.
     * Components: 102 (vault), 200 (characters), 201 (charInventories), 205 (charEquipment),
     *             300 (itemInstances), 304 (itemStats)
     */
    @Cacheable(value = "rawProfile", key = "#principal.getAttribute('membershipId')")
    public String fetchRawProfile(OAuth2User principal, String accessToken) {
        String membershipId = principal.getAttribute("destinyMembershipId");
        if (membershipId == null) membershipId = principal.getAttribute("membershipId");

        Object membershipTypeObj = principal.getAttribute("membershipType");
        if (membershipTypeObj == null) {
            log.error("No membershipType found in principal attributes");
            return null;
        }
        int membershipType = Integer.parseInt(membershipTypeObj.toString());

        String profileUrl = String.format("%s/Destiny2/%d/Profile/%s/?components=102,200,201,205,300,304",
                BUNGIE_API_BASE, membershipType, membershipId);
        log.info("Fetching raw profile (single API call) from: {}", profileUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.set("X-API-Key", apiKey);
        headers.set("Authorization", "Bearer " + accessToken);

        ResponseEntity<String> response = restTemplate.exchange(
                profileUrl, HttpMethod.GET, new HttpEntity<>(headers), String.class);
        log.info("Raw profile API call successful");
        return response.getBody();
    }

    /**
     * Fetches all armor items (equipped + inventory) for a specific character
     * @param principal OAuth2User principal
     * @param accessToken OAuth2 access token
     * @param characterClass Character class to filter by (e.g., "warlock", "titan", "hunter")
     */
    @Cacheable(value = "characterArmor", key = "#principal.getAttribute('membershipId') + '_' + #characterClass")
    public List<ArmorItem> getCharacterArmorItems(OAuth2User principal, String accessToken, String characterClass) {
        List<ArmorItem> armorItems = new ArrayList<>();

        try {
            log.info("Fetching all armor items for {} character", characterClass);

            String rawJson = self.fetchRawProfile(principal, accessToken);
            if (rawJson == null) return armorItems;

            // Parse response
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode responseNode = root.path("Response");

            // Get item stats data (component 304)
            JsonNode itemStatsNode = responseNode.path("itemComponents").path("stats").path("data");
            log.info("Item stats component available: {}", !itemStatsNode.isMissingNode());

            // Find the character ID for the specified class
            JsonNode charactersNode = responseNode.path("characters").path("data");
            if (charactersNode.isMissingNode() || !charactersNode.isObject()) {
                log.warn("No characters found in response");
                return armorItems;
            }

            String targetCharacterId = null;
            // Character class types: 0 = Titan, 1 = Hunter, 2 = Warlock
            int targetClassType = getClassType(characterClass);

            // Find the character with the matching class
            var fields = charactersNode.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                String characterId = entry.getKey();
                JsonNode character = entry.getValue();
                int classType = character.path("classType").asInt();

                log.info("Found character {}: classType={}", characterId, classType);

                if (classType == targetClassType) {
                    targetCharacterId = characterId;
                    log.info("Found matching {} character: {}", characterClass, characterId);
                    break;
                }
            }

            if (targetCharacterId == null) {
                log.warn("No {} character found", characterClass);
                return armorItems;
            }

            // Get equipped armor for this character
            JsonNode equipmentNode = responseNode.path("characterEquipment").path("data")
                    .path(targetCharacterId).path("items");

            log.info("Found {} equipped items for {}", equipmentNode.size(), characterClass);

            // Fetch equipped items in parallel
            List<CompletableFuture<ArmorItem>> equippedFutures = new ArrayList<>();
            if (equipmentNode.isArray()) {
                for (JsonNode item : equipmentNode) {
                    long itemHash = item.path("itemHash").asLong();
                    long itemInstanceId = item.path("itemInstanceId").asLong();

                    CompletableFuture<ArmorItem> future = itemDefinitionService
                            .getItemDefinitionAsync(itemHash, itemInstanceId, accessToken)
                            .thenApply(armorItem -> {
                                if (armorItem != null) {
                                    armorItem.setEquipped(true);
                                    // Add instance stats if available
                                    enrichArmorWithStats(armorItem, itemInstanceId, itemStatsNode);
                                }
                                return armorItem;
                            });
                    equippedFutures.add(future);
                }
            }

            // Get inventory armor for this character
            JsonNode inventoryNode = responseNode.path("characterInventories").path("data")
                    .path(targetCharacterId).path("items");

            log.info("Found {} inventory items for {}", inventoryNode.size(), characterClass);

            // Fetch inventory items in parallel
            List<CompletableFuture<ArmorItem>> inventoryFutures = new ArrayList<>();
            if (inventoryNode.isArray()) {
                for (JsonNode item : inventoryNode) {
                    long itemHash = item.path("itemHash").asLong();
                    long itemInstanceId = item.path("itemInstanceId").asLong();

                    CompletableFuture<ArmorItem> future = itemDefinitionService
                            .getItemDefinitionAsync(itemHash, itemInstanceId, accessToken)
                            .thenApply(armorItem -> {
                                if (armorItem != null) {
                                    armorItem.setEquipped(false);
                                    // Add instance stats if available
                                    enrichArmorWithStats(armorItem, itemInstanceId, itemStatsNode);
                                }
                                return armorItem;
                            });
                    inventoryFutures.add(future);
                }
            }

            // Wait for all equipped items to complete and process in parallel
            CompletableFuture.allOf(equippedFutures.toArray(new CompletableFuture[0])).join();
            armorItems.addAll(equippedFutures.parallelStream()
                    .map(CompletableFuture::join)
                    .filter(item -> item != null)
                    .collect(Collectors.toList()));

            // Wait for all inventory items to complete and process in parallel
            CompletableFuture.allOf(inventoryFutures.toArray(new CompletableFuture[0])).join();
            armorItems.addAll(inventoryFutures.parallelStream()
                    .map(CompletableFuture::join)
                    .filter(item -> item != null)
                    .collect(Collectors.toList()));

            log.info("Total armor items found for {}: {}", characterClass, armorItems.size());

        } catch (Exception e) {
            log.error("Error fetching character armor items", e);
        }

        return armorItems;
    }

    /**
     * Maps character class name to Bungie class type integer
     */
    private int getClassType(String characterClass) {
        return switch (characterClass.toLowerCase()) {
            case "titan" -> 0;
            case "hunter" -> 1;
            case "warlock" -> 2;
            default -> -1;
        };
    }

    /**
     * Fetches all weapons (equipped + inventory) for a specific character
     * @param principal OAuth2User principal
     * @param accessToken OAuth2 access token
     * @param characterClass Character class to filter by (e.g., "warlock", "titan", "hunter")
     */
    @Cacheable(value = "characterWeapons", key = "#principal.getAttribute('membershipId') + '_' + #characterClass")
    public List<WeaponItem> getCharacterWeapons(OAuth2User principal, String accessToken, String characterClass) {
        List<WeaponItem> weaponItems = new ArrayList<>();

        try {
            log.info("Fetching all weapons for {} character", characterClass);

            String rawJson = self.fetchRawProfile(principal, accessToken);
            if (rawJson == null) return weaponItems;

            // Parse response
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode responseNode = root.path("Response");

            // Find the character ID for the specified class
            JsonNode charactersNode = responseNode.path("characters").path("data");
            if (charactersNode.isMissingNode() || !charactersNode.isObject()) {
                log.warn("No characters found in response");
                return weaponItems;
            }

            String targetCharacterId = null;
            int targetClassType = getClassType(characterClass);

            // Find the character with the matching class
            var fields = charactersNode.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                String characterId = entry.getKey();
                JsonNode character = entry.getValue();
                int classType = character.path("classType").asInt();

                if (classType == targetClassType) {
                    targetCharacterId = characterId;
                    log.info("Found matching {} character: {}", characterClass, characterId);
                    break;
                }
            }

            if (targetCharacterId == null) {
                log.warn("No {} character found", characterClass);
                return weaponItems;
            }

            // Get equipped weapons for this character
            JsonNode equipmentNode = responseNode.path("characterEquipment").path("data")
                    .path(targetCharacterId).path("items");

            log.info("Found {} equipped items for {}", equipmentNode.size(), characterClass);

            // Fetch equipped items in parallel
            List<CompletableFuture<WeaponItem>> equippedFutures = new ArrayList<>();
            if (equipmentNode.isArray()) {
                for (JsonNode item : equipmentNode) {
                    long itemHash = item.path("itemHash").asLong();
                    long itemInstanceId = item.path("itemInstanceId").asLong();

                    CompletableFuture<WeaponItem> future = itemDefinitionService
                            .getWeaponDefinitionAsync(itemHash, itemInstanceId, accessToken)
                            .thenApply(weaponItem -> {
                                if (weaponItem != null) {
                                    weaponItem.setEquipped(true);
                                }
                                return weaponItem;
                            });
                    equippedFutures.add(future);
                }
            }

            // Get inventory weapons for this character
            JsonNode inventoryNode = responseNode.path("characterInventories").path("data")
                    .path(targetCharacterId).path("items");

            log.info("Found {} inventory items for {}", inventoryNode.size(), characterClass);

            // Fetch inventory items in parallel
            List<CompletableFuture<WeaponItem>> inventoryFutures = new ArrayList<>();
            if (inventoryNode.isArray()) {
                for (JsonNode item : inventoryNode) {
                    long itemHash = item.path("itemHash").asLong();
                    long itemInstanceId = item.path("itemInstanceId").asLong();

                    CompletableFuture<WeaponItem> future = itemDefinitionService
                            .getWeaponDefinitionAsync(itemHash, itemInstanceId, accessToken)
                            .thenApply(weaponItem -> {
                                if (weaponItem != null) {
                                    weaponItem.setEquipped(false);
                                }
                                return weaponItem;
                            });
                    inventoryFutures.add(future);
                }
            }

            // Wait for all equipped items to complete and process in parallel
            CompletableFuture.allOf(equippedFutures.toArray(new CompletableFuture[0])).join();
            weaponItems.addAll(equippedFutures.parallelStream()
                    .map(CompletableFuture::join)
                    .filter(item -> item != null)
                    .collect(Collectors.toList()));

            // Wait for all inventory items to complete and process in parallel
            CompletableFuture.allOf(inventoryFutures.toArray(new CompletableFuture[0])).join();
            weaponItems.addAll(inventoryFutures.parallelStream()
                    .map(CompletableFuture::join)
                    .filter(item -> item != null)
                    .collect(Collectors.toList()));

            log.info("Total weapon items found for {}: {}", characterClass, weaponItems.size());

        } catch (Exception e) {
            log.error("Error fetching character weapons", e);
        }

        return weaponItems;
    }

    /**
     * Enriches armor item with instance stats from the API response
     */
    private void enrichArmorWithStats(ArmorItem armorItem, long itemInstanceId, JsonNode itemStatsNode) {
        if (armorItem == null || itemStatsNode == null || itemStatsNode.isMissingNode()) {
            return;
        }

        try {
            // Get stats for this specific item instance
            JsonNode statsForItem = itemStatsNode.path(String.valueOf(itemInstanceId)).path("stats");

            if (statsForItem.isMissingNode() || !statsForItem.isObject()) {
                log.debug("No instance stats found for itemInstanceId: {}", itemInstanceId);
                return;
            }

            // Extract armor stats
            Map<String, Integer> stats = new HashMap<>();
            int totalStats = 0;

            statsForItem.fields().forEachRemaining(entry -> {
                String statHashStr = entry.getKey();
                JsonNode statNode = entry.getValue();
                int statValue = statNode.path("value").asInt();

                // Map stat hash to friendly name
                String statName = itemDefinitionService.getStatNamePublic(Long.parseLong(statHashStr));

                // Only include the 6 main armor stats
                if (statName != null && itemDefinitionService.isArmorStat(statName)) {
                    stats.put(statName, statValue);
                }
            });

            // Calculate total
            for (Integer value : stats.values()) {
                totalStats += value;
            }

            // Update armor item with instance stats
            if (!stats.isEmpty()) {
                armorItem.setStats(stats);
                armorItem.setTotalStats(totalStats);
                log.debug("Enriched armor {} with instance stats: {}", armorItem.getName(), stats);
            }

        } catch (Exception e) {
            log.debug("Error enriching armor with stats for itemInstanceId: {}", itemInstanceId, e);
        }
    }

    /**
     * Transfers an item between vault and character
     * @param principal OAuth2User principal
     * @param accessToken OAuth2 access token
     * @param itemInstanceId The instance ID of the item to transfer
     * @param itemHash The hash of the item
     * @param transferToVault true to transfer to vault, false to transfer to character
     * @param characterId The character ID (required when transferring from vault to character)
     * @return true if transfer was successful
     */
    public boolean transferItem(OAuth2User principal, String accessToken, long itemInstanceId,
                               long itemHash, boolean transferToVault, String characterId) {
        try {
            log.info("Transferring item: instanceId={}, hash={}, toVault={}, characterId={}",
                    itemInstanceId, itemHash, transferToVault, characterId);

            // Get membership info
            String membershipId = principal.getAttribute("destinyMembershipId");
            if (membershipId == null) {
                membershipId = principal.getAttribute("membershipId");
                if (membershipId == null) {
                    log.error("No membershipId found in principal attributes");
                    return false;
                }
            }

            Object membershipTypeObj = principal.getAttribute("membershipType");
            if (membershipTypeObj == null) {
                log.error("No membershipType found in principal attributes");
                return false;
            }
            int membershipType = Integer.parseInt(membershipTypeObj.toString());

            // Build the transfer request
            String transferUrl = BUNGIE_API_BASE + "/Destiny2/Actions/Items/TransferItem/";
            log.info("Transfer URL: {}", transferUrl);

            HttpHeaders headers = new HttpHeaders();
            headers.set("X-API-Key", apiKey);
            headers.set("Authorization", "Bearer " + accessToken);
            headers.set("Content-Type", "application/json");

            // Create request body
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("itemReferenceHash", itemHash);
            requestBody.put("stackSize", 1);
            requestBody.put("transferToVault", transferToVault);
            requestBody.put("itemId", String.valueOf(itemInstanceId));
            requestBody.put("characterId", characterId);
            requestBody.put("membershipType", membershipType);

            String requestBodyJson = objectMapper.writeValueAsString(requestBody);
            log.info("Transfer request body: {}", requestBodyJson);

            HttpEntity<String> entity = new HttpEntity<>(requestBodyJson, headers);
            ResponseEntity<String> response = restTemplate.exchange(transferUrl, HttpMethod.POST, entity, String.class);

            log.info("Transfer API response status: {}", response.getStatusCode());
            log.debug("Transfer API response body: {}", response.getBody());

            // Parse response to check for errors
            JsonNode root = objectMapper.readTree(response.getBody());
            int errorCode = root.path("ErrorCode").asInt();

            if (errorCode == 1) {
                log.info("Item transferred successfully");

                // Clear relevant caches
                clearItemCaches();

                return true;
            } else {
                String errorMessage = root.path("Message").asText();
                log.error("Transfer failed with error code {}: {}", errorCode, errorMessage);
                return false;
            }

        } catch (Exception e) {
            log.error("Error transferring item", e);
            return false;
        }
    }

    /**
     * Gets all characters for the user
     * @param principal OAuth2User principal
     * @param accessToken OAuth2 access token
     * @return Map of character data
     */
    public Map<String, Object> getCharacters(OAuth2User principal, String accessToken) {
        Map<String, Object> charactersData = new HashMap<>();

        try {
            log.info("Fetching characters");

            String rawJson = self.fetchRawProfile(principal, accessToken);
            if (rawJson == null) return charactersData;

            // Parse response
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode responseNode = root.path("Response");
            JsonNode charactersNode = responseNode.path("characters").path("data");

            if (charactersNode.isMissingNode() || !charactersNode.isObject()) {
                log.warn("No characters found in response");
                return charactersData;
            }

            // Process each character
            var fields = charactersNode.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                String characterId = entry.getKey();
                JsonNode character = entry.getValue();

                Map<String, Object> characterInfo = new HashMap<>();
                characterInfo.put("characterId", characterId);
                characterInfo.put("classType", character.path("classType").asInt());
                characterInfo.put("className", getClassName(character.path("classType").asInt()));
                characterInfo.put("light", character.path("light").asInt());
                characterInfo.put("emblemPath", BUNGIE_ICON_BASE + character.path("emblemPath").asText());

                charactersData.put(characterId, characterInfo);
                log.info("Found character: {} - {}", characterId, characterInfo.get("className"));
            }

        } catch (Exception e) {
            log.error("Error fetching characters", e);
        }

        return charactersData;
    }

    /**
     * Maps class type integer to class name
     */
    private String getClassName(int classType) {
        return switch (classType) {
            case 0 -> "Titan";
            case 1 -> "Hunter";
            case 2 -> "Warlock";
            default -> "Unknown";
        };
    }

    /**
     * Fetches only weapons from the vault
     */
    @Cacheable(value = "vaultWeapons", key = "#principal.getAttribute('membershipId')")
    public List<WeaponItem> getVaultWeapons(OAuth2User principal, String accessToken) {
        List<WeaponItem> weaponItems = new ArrayList<>();

        try {
            log.info("Fetching vault weapons");
            List<ItemInfo> allItems = fetchVaultItemsList(principal, accessToken);

            if (allItems.isEmpty()) {
                return weaponItems;
            }

            // Filter for vault items only (bucket hash 138197802 is the general vault bucket)
            // We'll determine weapon vs armor after fetching definitions
            List<Long> vaultBuckets = List.of(138197802L); // General vault bucket

            List<ItemInfo> vaultOnlyItems = allItems.stream()
                    .filter(item -> {
                        Object bucketHash = item.metadata.get("bucketHash");
                        return bucketHash != null && vaultBuckets.contains(bucketHash);
                    })
                    .collect(Collectors.toList());

            log.info("Filtered {} vault items from {} total items (checking for weapons)", vaultOnlyItems.size(), allItems.size());

            // Fetch weapon definitions in parallel (filter weapons after fetching definitions)
            List<CompletableFuture<WeaponItem>> weaponFutures = new ArrayList<>();
            for (ItemInfo itemInfo : vaultOnlyItems) {
                CompletableFuture<WeaponItem> future = itemDefinitionService
                        .getWeaponDefinitionAsync(itemInfo.itemHash, itemInfo.itemInstanceId, accessToken)
                        .thenApply(weaponItem -> {
                            if (weaponItem != null) {
                                weaponItem.setEquipped(false);
                                // Override with instance stats if available
                                if (itemInfo.instanceStats != null && !itemInfo.instanceStats.isEmpty()) {
                                    Map<String, Integer> namedStats = new HashMap<>();
                                    for (Map.Entry<String, Integer> entry : itemInfo.instanceStats.entrySet()) {
                                        String statName = itemDefinitionService.getStatNamePublic(Long.parseLong(entry.getKey()));
                                        if (statName != null) {
                                            namedStats.put(statName, entry.getValue());
                                        }
                                    }
                                    // Merge with existing stats (instance stats take priority)
                                    if (weaponItem.getStats() == null) {
                                        weaponItem.setStats(namedStats);
                                    } else {
                                        weaponItem.getStats().putAll(namedStats);
                                    }
                                }
                            }
                            return weaponItem;
                        });
                weaponFutures.add(future);
            }

            // Wait for all weapon futures to complete
            CompletableFuture.allOf(weaponFutures.toArray(new CompletableFuture[0])).join();

            // Collect non-null weapons using parallel stream
            weaponItems.addAll(weaponFutures.parallelStream()
                    .map(CompletableFuture::join)
                    .filter(item -> item != null)
                    .collect(Collectors.toList()));

            log.info("Total vault weapons: {}", weaponItems.size());

        } catch (Exception e) {
            log.error("Error fetching vault weapons", e);
        }

        return weaponItems;
    }

    /**
     * Fetches only armor from the vault
     */
    @Cacheable(value = "vaultArmor", key = "#principal.getAttribute('membershipId')")
    public List<ArmorItem> getVaultArmor(OAuth2User principal, String accessToken) {
        List<ArmorItem> armorItems = new ArrayList<>();

        try {
            log.info("Fetching vault armor");
            VaultItemsResult result = fetchVaultItemsListWithStats(principal, accessToken);

            if (result.items.isEmpty()) {
                return armorItems;
            }

            // Filter for vault items only (bucket hash 138197802 is the general vault bucket)
            // We'll determine weapon vs armor after fetching definitions
            List<Long> vaultBuckets = List.of(138197802L); // General vault bucket

            List<ItemInfo> vaultOnlyItems = result.items.stream()
                    .filter(item -> {
                        Object bucketHash = item.metadata.get("bucketHash");
                        return bucketHash != null && vaultBuckets.contains(bucketHash);
                    })
                    .collect(Collectors.toList());

            log.info("Filtered {} vault items from {} total items (checking for armor)", vaultOnlyItems.size(), result.items.size());

            // Fetch armor definitions in parallel (filter armor after fetching definitions)
            List<CompletableFuture<ArmorItem>> armorFutures = new ArrayList<>();
            for (ItemInfo itemInfo : vaultOnlyItems) {
                CompletableFuture<ArmorItem> future = itemDefinitionService
                        .getItemDefinitionAsync(itemInfo.itemHash, itemInfo.itemInstanceId, accessToken)
                        .thenApply(armorItem -> {
                            if (armorItem != null) {
                                armorItem.setEquipped(false);
                                // Enrich with instance stats
                                enrichArmorWithStats(armorItem, itemInfo.itemInstanceId, result.itemStatsNode);
                            }
                            return armorItem;
                        });
                armorFutures.add(future);
            }

            // Wait for all armor futures to complete
            CompletableFuture.allOf(armorFutures.toArray(new CompletableFuture[0])).join();

            // Collect non-null armor using parallel stream
            armorItems.addAll(armorFutures.parallelStream()
                    .map(CompletableFuture::join)
                    .filter(item -> item != null)
                    .collect(Collectors.toList()));

            log.info("Total vault armor: {}", armorItems.size());

        } catch (Exception e) {
            log.error("Error fetching vault armor", e);
        }

        return armorItems;
    }

    /**
     * Helper method to fetch the list of all vault items with stats
     */
    @Cacheable(value = "vaultItemsList", key = "#principal.getAttribute('membershipId')")
    public VaultItemsResult fetchVaultItemsListWithStats(OAuth2User principal, String accessToken) {
        List<ItemInfo> items = new ArrayList<>();
        JsonNode itemStatsNode = null;

        try {
            String rawJson = self.fetchRawProfile(principal, accessToken);
            if (rawJson == null) return new VaultItemsResult(items, null);

            // Parse response
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode responseNode = root.path("Response");
            JsonNode vaultNode = responseNode.path("profileInventory").path("data").path("items");
            itemStatsNode = responseNode.path("itemComponents").path("stats").path("data");

            log.info("Found {} vault items", vaultNode.size());
            log.info("Item stats component available: {}", !itemStatsNode.isMissingNode());

            // Collect all item hashes, instance IDs, and bucket info
            Set<Long> uniqueBucketHashes = new HashSet<>();
            if (vaultNode.isArray()) {
                for (JsonNode item : vaultNode) {
                    long itemHash = item.path("itemHash").asLong();
                    long itemInstanceId = item.path("itemInstanceId").asLong();
                    long bucketHash = item.path("bucketHash").asLong();

                    uniqueBucketHashes.add(bucketHash);

                    Map<String, Object> metadata = new HashMap<>();
                    metadata.put("bucketHash", bucketHash);

                    items.add(new ItemInfo(itemHash, itemInstanceId, null, metadata));
                }
            }
            log.info("Unique bucket hashes in vault: {}", uniqueBucketHashes);

        } catch (Exception e) {
            log.error("Error fetching vault items list", e);
        }

        return new VaultItemsResult(items, itemStatsNode);
    }

    /**
     * Helper method to fetch the list of all vault items (without definitions)
     */
    @Cacheable(value = "vaultItemsList", key = "#principal.getAttribute('membershipId')")
    public List<ItemInfo> fetchVaultItemsList(OAuth2User principal, String accessToken) {
        List<ItemInfo> items = new ArrayList<>();

        try {
            String rawJson = self.fetchRawProfile(principal, accessToken);
            if (rawJson == null) return items;

            // Parse response
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode responseNode = root.path("Response");
            JsonNode vaultNode = responseNode.path("profileInventory").path("data").path("items");
            JsonNode itemInstancesNode = responseNode.path("itemComponents").path("instances").path("data");
            JsonNode itemStatsNode = responseNode.path("itemComponents").path("stats").path("data");

            log.info("Found {} vault items", vaultNode.size());
            log.info("Item stats component available: {}", !itemStatsNode.isMissingNode());

            // Collect all item hashes, instance IDs, bucket info, and parse instance stats
            if (vaultNode.isArray()) {
                for (JsonNode item : vaultNode) {
                    long itemHash = item.path("itemHash").asLong();
                    long itemInstanceId = item.path("itemInstanceId").asLong();
                    long bucketHash = item.path("bucketHash").asLong();

                    // Get instance stats for this item
                    Map<String, Integer> instanceStats = new HashMap<>();
                    if (itemInstanceId != 0 && itemInstancesNode.has(String.valueOf(itemInstanceId))) {
                        JsonNode instanceNode = itemInstancesNode.get(String.valueOf(itemInstanceId));
                        JsonNode statsNode = instanceNode.path("stats");
                        if (statsNode.isObject()) {
                            statsNode.fields().forEachRemaining(entry -> {
                                String statHashStr = entry.getKey();
                                int statValue = entry.getValue().path("value").asInt();
                                // Store with the stat hash key for now
                                instanceStats.put(statHashStr, statValue);
                            });
                        }
                    }

                    Map<String, Object> metadata = new HashMap<>();
                    metadata.put("bucketHash", bucketHash);
                    ItemInfo itemInfo = new ItemInfo(itemHash, itemInstanceId, instanceStats, metadata);
                    items.add(itemInfo);
                }
            }

        } catch (Exception e) {
            log.error("Error fetching vault items list", e);
        }

        return items;
    }

    /**
     * Clears all item-related caches
     */
    private void clearItemCaches() {
        log.info("Clearing item caches after transfer");
        for (String cacheName : List.of("rawProfile", "characterArmor", "characterWeapons",
                "vaultItems", "vaultWeapons", "vaultArmor", "vaultItemsList", "completeProfile")) {
            var cache = cacheManager.getCache(cacheName);
            if (cache != null) cache.clear();
        }
    }

    /**
     * Fetches complete profile data in a single API call and enriches with item definitions
     * Components: 102 (ProfileInventories/Vault), 200 (Characters), 201 (CharacterInventories),
     *             205 (CharacterEquipment), 300 (ItemInstances), 304 (ItemStats)
     */
    @Cacheable(value = "completeProfile", key = "#principal.getAttribute('membershipId')")
    public Map<String, Object> getCompleteProfile(OAuth2User principal, String accessToken) {
        Map<String, Object> result = new HashMap<>();

        try {
            log.info("Fetching complete profile in single API call");

            String membershipId = principal.getAttribute("destinyMembershipId");
            if (membershipId == null) {
                membershipId = principal.getAttribute("membershipId");
            }

            Object membershipTypeObj = principal.getAttribute("membershipType");
            if (membershipTypeObj == null) {
                log.error("No membershipType found");
                return result;
            }
            int membershipType = Integer.parseInt(membershipTypeObj.toString());

            // Single API call with all needed components
            String profileUrl = String.format("%s/Destiny2/%d/Profile/%s/?components=102,200,201,205,300,304",
                    BUNGIE_API_BASE, membershipType, membershipId);

            HttpHeaders headers = new HttpHeaders();
            headers.set("X-API-Key", apiKey);
            headers.set("Authorization", "Bearer " + accessToken);

            HttpEntity<String> entity = new HttpEntity<>(headers);
            ResponseEntity<String> response = restTemplate.exchange(profileUrl, HttpMethod.GET, entity, String.class);

            log.info("Complete profile API call successful");

            // Parse the unified response
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode responseNode = root.path("Response");

            // Get all item components for looking up stats, power levels, etc.
            JsonNode itemComponents = responseNode.path("itemComponents");
            JsonNode itemInstances = itemComponents.path("instances").path("data");
            JsonNode itemStats = itemComponents.path("stats").path("data");

            // Process and enrich character data with item definitions
            JsonNode charactersNode = responseNode.path("characters").path("data");
            JsonNode characterInventories = responseNode.path("characterInventories").path("data");
            JsonNode characterEquipment = responseNode.path("characterEquipment").path("data");
            JsonNode profileInventory = responseNode.path("profileInventory").path("data");

            // Enrich all items with their definitions
            Map<String, Object> enrichedCharacterInventories = new HashMap<>();
            characterInventories.fields().forEachRemaining(entry -> {
                String charId = entry.getKey();
                JsonNode items = entry.getValue().path("items");
                List<Map<String, Object>> enrichedItems = enrichItemsWithDefinitions(items, itemInstances, itemStats, accessToken);
                enrichedCharacterInventories.put(charId, Map.of("items", enrichedItems));
            });

            Map<String, Object> enrichedCharacterEquipment = new HashMap<>();
            characterEquipment.fields().forEachRemaining(entry -> {
                String charId = entry.getKey();
                JsonNode items = entry.getValue().path("items");
                List<Map<String, Object>> enrichedItems = enrichItemsWithDefinitions(items, itemInstances, itemStats, accessToken);
                enrichedCharacterEquipment.put(charId, Map.of("items", enrichedItems));
            });

            JsonNode vaultItems = profileInventory.path("items");
            List<Map<String, Object>> enrichedVaultItems = enrichItemsWithDefinitions(vaultItems, itemInstances, itemStats, accessToken);

            // Build final result with enriched data
            result.put("characters", objectMapper.convertValue(charactersNode, Map.class));
            result.put("characterInventories", enrichedCharacterInventories);
            result.put("characterEquipment", enrichedCharacterEquipment);
            result.put("profileInventory", Map.of("items", enrichedVaultItems));
            result.put("itemComponents", objectMapper.convertValue(itemComponents, Map.class));

            log.info("Profile data enriched with item definitions");

        } catch (Exception e) {
            log.error("Error fetching complete profile", e);
        }

        return result;
    }

    /**
     * Enriches raw item data with definitions (icons, names, etc.)
     */
    private List<Map<String, Object>> enrichItemsWithDefinitions(JsonNode items, JsonNode itemInstances,
                                                                   JsonNode itemStats, String accessToken) {
        List<Map<String, Object>> enrichedItems = new ArrayList<>();

        items.forEach(item -> {
            try {
                long itemHash = item.path("itemHash").asLong();
                String itemInstanceId = item.path("itemInstanceId").asText();
                long bucketHash = item.path("bucketHash").asLong();

                // Get item definition from cache/API
                Map<String, Object> definition = itemDefinitionService.getItemDefinitionMap(itemHash, accessToken);

                // Get instance-specific data
                int power = 0;
                if (itemInstances.has(itemInstanceId)) {
                    power = itemInstances.get(itemInstanceId).path("primaryStat").path("value").asInt(0);
                }

                // Build enriched item
                Map<String, Object> enrichedItem = new HashMap<>();
                enrichedItem.put("itemHash", itemHash);
                enrichedItem.put("itemInstanceId", itemInstanceId);
                enrichedItem.put("bucketHash", bucketHash);
                // slotBucketHash comes from the item definition — this is the actual slot (kinetic/energy/helmet/etc.)
                // whereas bucketHash for vault items is always 138197802 (the generic vault bucket)
                enrichedItem.put("slotBucketHash", definition.getOrDefault("slotBucketHash", bucketHash));
                enrichedItem.put("iconUrl", BUNGIE_ICON_BASE + definition.get("icon"));
                enrichedItem.put("name", definition.get("name"));
                enrichedItem.put("power", power);
                enrichedItem.put("damageType", definition.get("damageType"));

                enrichedItems.add(enrichedItem);
            } catch (Exception e) {
                log.warn("Failed to enrich item: {}", e.getMessage());
            }
        });

        return enrichedItems;
    }

    /**
     * Helper class to hold item hash, instance ID, and instance stats
     */
    private static class ItemInfo {
        final long itemHash;
        final long itemInstanceId;
        final Map<String, Integer> instanceStats;
        final Map<String, Object> metadata;

        ItemInfo(long itemHash, long itemInstanceId, Map<String, Integer> instanceStats, Map<String, Object> metadata) {
            this.itemHash = itemHash;
            this.itemInstanceId = itemInstanceId;
            this.instanceStats = instanceStats != null ? instanceStats : new HashMap<>();
            this.metadata = metadata != null ? metadata : new HashMap<>();
        }
    }

    /**
     * Helper class to hold vault items list and stats node
     */
    private static class VaultItemsResult {
        final List<ItemInfo> items;
        final JsonNode itemStatsNode;

        VaultItemsResult(List<ItemInfo> items, JsonNode itemStatsNode) {
            this.items = items;
            this.itemStatsNode = itemStatsNode;
        }
    }
}
