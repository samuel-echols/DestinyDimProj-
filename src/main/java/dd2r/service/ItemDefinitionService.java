package dd2r.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dd2r.model.ArmorItem;
import dd2r.model.WeaponItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Service
public class ItemDefinitionService {

    private static final Logger log = LoggerFactory.getLogger(ItemDefinitionService.class);

    private static final String BUNGIE_ICON_BASE = "https://www.bungie.net";

    @Value("${bungie.api-key}")
    private String apiKey;

    private final ObjectMapper objectMapper;
    private final ManifestService manifestService;

    public ItemDefinitionService(ManifestService manifestService) {
        this.objectMapper = new ObjectMapper();
        this.manifestService = manifestService;
    }

    /**
     * Fetches item definition from local manifest database with caching
     */
    @Cacheable(value = "itemDefinitions", key = "#itemHash + '_' + #itemInstanceId")
    public ArmorItem getItemDefinition(long itemHash, long itemInstanceId, String accessToken) {
        try {
            // Use local manifest instead of API call
            String itemDefJson = manifestService.getItemDefinition(itemHash);
            if (itemDefJson == null) {
                return null;
            }

            JsonNode itemDef = objectMapper.readTree(itemDefJson);

            // Check if it's armor
            int itemType = itemDef.path("itemType").asInt();
            int itemSubType = itemDef.path("itemSubType").asInt();

            if (itemType != 2) { // 2 = Armor
                return null;
            }

            // Map bucket hash to armor slot
            long bucketHash = itemDef.path("inventory").path("bucketTypeHash").asLong();
            ArmorItem.ArmorSlot slot = mapBucketToSlot(bucketHash);

            if (slot == null) {
                return null; // Not an armor piece we care about
            }

            String name = itemDef.path("displayProperties").path("name").asText();
            String description = itemDef.path("displayProperties").path("description").asText();
            String icon = itemDef.path("displayProperties").path("icon").asText();
            String iconUrl = icon.isEmpty() ? "" : BUNGIE_ICON_BASE + icon;
            String tierType = itemDef.path("inventory").path("tierTypeName").asText();
            int classType = itemDef.path("classType").asInt(3); // Default to 3 (Any) if not found

            ArmorItem armorItem = new ArmorItem();
            armorItem.setName(name);
            armorItem.setDescription(description);
            armorItem.setIconUrl(iconUrl);
            armorItem.setTierType(tierType);
            armorItem.setSlot(slot);
            armorItem.setItemHash(itemHash);
            armorItem.setItemInstanceId(itemInstanceId);
            armorItem.setClassType(classType);

            final Map<String, Integer> stats = new HashMap<>();
            JsonNode statsNode = itemDef.path("stats").path("stats");
            if (statsNode.isObject()) {
                statsNode.fields().forEachRemaining(entry -> {
                    JsonNode statNode = entry.getValue();
                    int statValue = statNode.path("value").asInt();
                    String statHash = entry.getKey();
                    String statName = getStatName(Long.parseLong(statHash));
                    if (statName != null && isArmorStat(statName)) {
                        stats.put(statName, statValue);
                    }
                });
            }

            // Calculate total stats
            int totalStats = 0;
            for (Integer value : stats.values()) {
                totalStats += value;
            }

            armorItem.setStats(stats);
            armorItem.setTotalStats(totalStats);

            log.debug("Fetched item definition for hash: {} with stats: {}", itemHash, stats);

            return armorItem;

        } catch (Exception e) {
            log.error("Error fetching item definition for hash: {}", itemHash, e);
            return null;
        }
    }

    /**
     * Fetches item definition as a Map for flexible use
     */
    @Cacheable(value = "itemDefinitions", key = "'map_' + #itemHash")
    public Map<String, Object> getItemDefinitionMap(long itemHash, String accessToken) {
        Map<String, Object> result = new HashMap<>();

        try {
            String itemDefJson = manifestService.getItemDefinition(itemHash);
            if (itemDefJson == null) {
                result.put("name", "Unknown Item");
                result.put("icon", "");
                result.put("damageType", WeaponItem.DamageType.KINETIC);
                return result;
            }

            JsonNode itemDef = objectMapper.readTree(itemDefJson);

            result.put("name", itemDef.path("displayProperties").path("name").asText("Unknown"));
            result.put("icon", itemDef.path("displayProperties").path("icon").asText(""));

            int damageTypeValue = itemDef.path("defaultDamageType").asInt(0);
            result.put("damageType", mapDamageType(damageTypeValue));

            // Slot bucket hash from the item definition (used to classify vault items by slot)
            result.put("slotBucketHash", itemDef.path("inventory").path("bucketTypeHash").asLong(0));

        } catch (Exception e) {
            log.error("Error reading item definition map for hash {}: {}", itemHash, e.getMessage());
            result.put("name", "Unknown Item");
            result.put("icon", "");
            result.put("damageType", WeaponItem.DamageType.KINETIC);
        }

        return result;
    }

    /**
     * Fetches item definition asynchronously for parallel processing
     */
    public CompletableFuture<ArmorItem> getItemDefinitionAsync(long itemHash, long itemInstanceId, String accessToken) {
        return CompletableFuture.supplyAsync(() -> getItemDefinition(itemHash, itemInstanceId, accessToken));
    }

    /**
     * Maps Bungie bucket hash to armor slot
     */
    private ArmorItem.ArmorSlot mapBucketToSlot(long bucketHash) {
        Map<Long, ArmorItem.ArmorSlot> bucketMap = new HashMap<>();
        bucketMap.put(3448274439L, ArmorItem.ArmorSlot.HELMET);
        bucketMap.put(3551918588L, ArmorItem.ArmorSlot.GAUNTLETS);
        bucketMap.put(14239492L, ArmorItem.ArmorSlot.CHEST);
        bucketMap.put(20886954L, ArmorItem.ArmorSlot.LEGS);
        bucketMap.put(1585787867L, ArmorItem.ArmorSlot.CLASS_ITEM);

        return bucketMap.get(bucketHash);
    }

    /**
     * Fetches weapon definition from Bungie manifest with caching
     */
    @Cacheable(value = "itemDefinitions", key = "#itemHash")
    public WeaponItem getWeaponDefinition(long itemHash, long itemInstanceId, String accessToken) {
        try {
            // Use local manifest instead of API call
            String itemDefJson = manifestService.getItemDefinition(itemHash);
            if (itemDefJson == null) {
                return null;
            }

            JsonNode itemDef = objectMapper.readTree(itemDefJson);

            // Check if it's a weapon
            int itemType = itemDef.path("itemType").asInt();
            if (itemType != 3) { // 3 = Weapon
                return null;
            }

            // Map bucket hash to weapon slot
            long bucketHash = itemDef.path("inventory").path("bucketTypeHash").asLong();
            WeaponItem.WeaponSlot slot = mapBucketToWeaponSlot(bucketHash);

            if (slot == null) {
                return null; // Not a weapon slot we care about
            }

            String name = itemDef.path("displayProperties").path("name").asText();
            String description = itemDef.path("displayProperties").path("description").asText();
            String icon = itemDef.path("displayProperties").path("icon").asText();
            String iconUrl = icon.isEmpty() ? "" : BUNGIE_ICON_BASE + icon;
            String tierType = itemDef.path("inventory").path("tierTypeName").asText();

            // Get weapon type from item sub type
            int itemSubType = itemDef.path("itemSubType").asInt();
            WeaponItem.WeaponType weaponType = mapSubTypeToWeaponType(itemSubType);

            // Get damage type
            int damageTypeValue = itemDef.path("defaultDamageType").asInt();
            WeaponItem.DamageType damageType = mapDamageType(damageTypeValue);

            WeaponItem weaponItem = new WeaponItem();
            weaponItem.setName(name);
            weaponItem.setDescription(description);
            weaponItem.setIconUrl(iconUrl);
            weaponItem.setTierType(tierType);
            weaponItem.setSlot(slot);
            weaponItem.setWeaponType(weaponType);
            weaponItem.setDamageType(damageType);
            weaponItem.setItemHash(itemHash);
            weaponItem.setItemInstanceId(itemInstanceId);

            // Extract weapon stats from definition (base stats)
            Map<String, Integer> stats = new HashMap<>();
            JsonNode statsNode = itemDef.path("stats").path("stats");
            if (statsNode.isObject()) {
                statsNode.fields().forEachRemaining(entry -> {
                    JsonNode statNode = entry.getValue();
                    int statValue = statNode.path("value").asInt();
                    String statHash = entry.getKey();
                    // Map stat hash to friendly name
                    String statName = getStatName(Long.parseLong(statHash));
                    if (statName != null) {
                        stats.put(statName, statValue);
                    }
                });
            }

            weaponItem.setStats(stats);

            // Extract RPM and Magazine
            if (stats.containsKey("Rounds Per Minute")) {
                weaponItem.setRpm(String.valueOf(stats.get("Rounds Per Minute")));
            }
            if (stats.containsKey("Magazine")) {
                weaponItem.setMagazine(String.valueOf(stats.get("Magazine")));
            }

            // Extract intrinsic perk/archetype from sockets
            JsonNode socketsNode = itemDef.path("sockets").path("socketEntries");
            if (socketsNode.isArray() && socketsNode.size() > 0) {
                // First socket usually contains the intrinsic perk/frame
                JsonNode firstSocket = socketsNode.get(0);
                long plugHash = firstSocket.path("singleInitialItemHash").asLong();
                if (plugHash != 0) {
                    String intrinsic = fetchPlugName(plugHash, accessToken);
                    weaponItem.setArchetype(intrinsic);
                    weaponItem.setIntrinsicPerk(intrinsic);
                }
            }

            log.debug("Fetched weapon definition for hash: {}", itemHash);

            return weaponItem;

        } catch (Exception e) {
            log.error("Error fetching weapon definition for hash: {}", itemHash, e);
            return null;
        }
    }

    /**
     * Fetches weapon definition asynchronously for parallel processing
     */
    public CompletableFuture<WeaponItem> getWeaponDefinitionAsync(long itemHash, long itemInstanceId, String accessToken) {
        return CompletableFuture.supplyAsync(() -> getWeaponDefinition(itemHash, itemInstanceId, accessToken));
    }

    /**
     * Maps Bungie bucket hash to weapon slot
     */
    private WeaponItem.WeaponSlot mapBucketToWeaponSlot(long bucketHash) {
        Map<Long, WeaponItem.WeaponSlot> bucketMap = new HashMap<>();
        bucketMap.put(1498876634L, WeaponItem.WeaponSlot.KINETIC);
        bucketMap.put(2465295065L, WeaponItem.WeaponSlot.ENERGY);
        bucketMap.put(953998645L, WeaponItem.WeaponSlot.POWER);

        return bucketMap.get(bucketHash);
    }

    /**
     * Maps Bungie item sub type to weapon type
     */
    private WeaponItem.WeaponType mapSubTypeToWeaponType(int subType) {
        return switch (subType) {
            case 5 -> WeaponItem.WeaponType.AUTO_RIFLE;
            case 6 -> WeaponItem.WeaponType.HAND_CANNON;
            case 13 -> WeaponItem.WeaponType.PULSE_RIFLE;
            case 14 -> WeaponItem.WeaponType.SCOUT_RIFLE;
            case 17 -> WeaponItem.WeaponType.SIDEARM;
            case 24 -> WeaponItem.WeaponType.SUBMACHINE_GUN;
            case 31 -> WeaponItem.WeaponType.BOW;
            case 7 -> WeaponItem.WeaponType.SHOTGUN;
            case 12 -> WeaponItem.WeaponType.SNIPER_RIFLE;
            case 9 -> WeaponItem.WeaponType.FUSION_RIFLE;
            case 23 -> WeaponItem.WeaponType.TRACE_RIFLE;
            case 33 -> WeaponItem.WeaponType.GLAIVE;
            case 10 -> WeaponItem.WeaponType.ROCKET_LAUNCHER;
            case 16 -> WeaponItem.WeaponType.GRENADE_LAUNCHER;
            case 22 -> WeaponItem.WeaponType.LINEAR_FUSION_RIFLE;
            case 8 -> WeaponItem.WeaponType.MACHINE_GUN;
            case 18 -> WeaponItem.WeaponType.SWORD;
            default -> WeaponItem.WeaponType.UNKNOWN;
        };
    }

    /**
     * Maps Bungie damage type value to DamageType enum
     */
    private WeaponItem.DamageType mapDamageType(int damageTypeValue) {
        return switch (damageTypeValue) {
            case 1 -> WeaponItem.DamageType.KINETIC;
            case 2 -> WeaponItem.DamageType.ARC;
            case 3 -> WeaponItem.DamageType.SOLAR;
            case 4 -> WeaponItem.DamageType.VOID;
            case 6 -> WeaponItem.DamageType.STASIS;
            case 7 -> WeaponItem.DamageType.STRAND;
            default -> WeaponItem.DamageType.KINETIC;
        };
    }

    /**
     * Maps stat hash to friendly stat name (public version for use by other services)
     */
    public String getStatNamePublic(long statHash) {
        return getStatName(statHash);
    }

    /**
     * Maps stat hash to friendly stat name
     */
    private String getStatName(long statHash) {
        if (statHash == 1480404414L) return "Impact";
        if (statHash == 1591432999L) return "Range";
        if (statHash == 1345609583L) return "Stability";
        if (statHash == 1885944937L) return "Zoom";
        if (statHash == 2715839340L) return "Recoil Direction";
        if (statHash == 4043523819L) return "Rounds Per Minute";
        if (statHash == 3871231066L) return "Magazine";
        if (statHash == 2961396640L) return "Charge Time";
        if (statHash == 4188031367L) return "Reload Speed";
        if (statHash == 943549884L) return "Handling";
        if (statHash == 1240592695L) return "Velocity";
        if (statHash == 2523465841L) return "Blast Radius";
        if (statHash == 3555269338L) return "Draw Time";
        if (statHash == 447667954L) return "Charge Draw Time";
        if (statHash == 4284893193L) return "Accuracy";
        if (statHash == 2762071195L) return "Air Assault";
        if (statHash == 3614673599L) return "Aim Assistance";

        // Armor stats
        if (statHash == 2996146975L) return "Health";
        if (statHash == 392767087L) return "Grenade";
        if (statHash == 1943323491L) return "Melee";
        if (statHash == 1735777505L) return "Super";
        if (statHash == 144602215L) return "Weapons";
        if (statHash == 4244567218L) return "Class";

        return null;
    }

    /**
     * Check if stat is an armor stat
     */
    public boolean isArmorStat(String statName) {
        return statName.equals("Health") ||
               statName.equals("Grenade") ||
               statName.equals("Melee") ||
               statName.equals("Super") ||
               statName.equals("Weapons") ||
               statName.equals("Class");
    }

    /**
     * Fetches plug (perk/mod) name from local manifest
     */
    private String fetchPlugName(long plugHash, String accessToken) {
        try {
            String plugDefJson = manifestService.getItemDefinition(plugHash);
            if (plugDefJson == null) return null;
            JsonNode plugDef = objectMapper.readTree(plugDefJson);
            return plugDef.path("displayProperties").path("name").asText(null);
        } catch (Exception e) {
            log.debug("Could not read plug name for hash: {}", plugHash);
            return null;
        }
    }

}
