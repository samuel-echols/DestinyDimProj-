package dd2r.model;

import java.util.List;
import java.util.Map;

public class ArmorItem {
    private String name;
    private String description;
    private String iconUrl;
    private String tierType;
    private ArmorSlot slot;
    private int power;
    private long itemHash;
    private long itemInstanceId;
    private boolean equipped;

    // Enhanced fields
    private Map<String, Integer> stats; // e.g., {"Health": 10, "Grenade": 15, "Melee": 12, etc.}
    private Integer totalStats; // Sum of all stats
    private List<Mod> mods; // Armor mods equipped
    private String armorEnergy; // Solar, Arc, Void, Stasis, Strand
    private Integer energyCapacity; // 1-10
    private String intrinsicPerk; // Exotic armor intrinsic perk
    private Integer classType; // 0=Titan, 1=Hunter, 2=Warlock, 3=Any

    public static class Mod {
        private String name;
        private String description;
        private String iconUrl;
        private String energyCost;

        public Mod() {}

        public Mod(String name, String description, String iconUrl, String energyCost) {
            this.name = name;
            this.description = description;
            this.iconUrl = iconUrl;
            this.energyCost = energyCost;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getIconUrl() { return iconUrl; }
        public void setIconUrl(String iconUrl) { this.iconUrl = iconUrl; }
        public String getEnergyCost() { return energyCost; }
        public void setEnergyCost(String energyCost) { this.energyCost = energyCost; }
    }

    public enum ArmorSlot {
        HELMET("Helmet"),
        GAUNTLETS("Gauntlets"),
        CHEST("Chest Armor"),
        LEGS("Leg Armor"),
        CLASS_ITEM("Class Item");

        private final String displayName;

        ArmorSlot(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public ArmorItem() {
    }

    public ArmorItem(String name, String description, String iconUrl, String tierType, ArmorSlot slot, int power, long itemHash, long itemInstanceId) {
        this.name = name;
        this.description = description;
        this.iconUrl = iconUrl;
        this.tierType = tierType;
        this.slot = slot;
        this.power = power;
        this.itemHash = itemHash;
        this.itemInstanceId = itemInstanceId;
    }

    // Getters and setters
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getIconUrl() {
        return iconUrl;
    }

    public void setIconUrl(String iconUrl) {
        this.iconUrl = iconUrl;
    }

    public String getTierType() {
        return tierType;
    }

    public void setTierType(String tierType) {
        this.tierType = tierType;
    }

    public ArmorSlot getSlot() {
        return slot;
    }

    public void setSlot(ArmorSlot slot) {
        this.slot = slot;
    }

    public int getPower() {
        return power;
    }

    public void setPower(int power) {
        this.power = power;
    }

    public long getItemHash() {
        return itemHash;
    }

    public void setItemHash(long itemHash) {
        this.itemHash = itemHash;
    }

    public long getItemInstanceId() {
        return itemInstanceId;
    }

    public void setItemInstanceId(long itemInstanceId) {
        this.itemInstanceId = itemInstanceId;
    }

    public boolean isEquipped() {
        return equipped;
    }

    public void setEquipped(boolean equipped) {
        this.equipped = equipped;
    }

    public Map<String, Integer> getStats() {
        return stats;
    }

    public void setStats(Map<String, Integer> stats) {
        this.stats = stats;
    }

    public Integer getTotalStats() {
        return totalStats;
    }

    public void setTotalStats(Integer totalStats) {
        this.totalStats = totalStats;
    }

    public List<Mod> getMods() {
        return mods;
    }

    public void setMods(List<Mod> mods) {
        this.mods = mods;
    }

    public String getArmorEnergy() {
        return armorEnergy;
    }

    public void setArmorEnergy(String armorEnergy) {
        this.armorEnergy = armorEnergy;
    }

    public Integer getEnergyCapacity() {
        return energyCapacity;
    }

    public void setEnergyCapacity(Integer energyCapacity) {
        this.energyCapacity = energyCapacity;
    }

    public String getIntrinsicPerk() {
        return intrinsicPerk;
    }

    public void setIntrinsicPerk(String intrinsicPerk) {
        this.intrinsicPerk = intrinsicPerk;
    }

    public Integer getClassType() {
        return classType;
    }

    public void setClassType(Integer classType) {
        this.classType = classType;
    }
}
