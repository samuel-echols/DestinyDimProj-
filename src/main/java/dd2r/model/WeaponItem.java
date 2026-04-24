package dd2r.model;

import java.util.List;
import java.util.Map;

public class WeaponItem {
    private String name;
    private String description;
    private String iconUrl;
    private String tierType;
    private WeaponSlot slot;
    private WeaponType weaponType;
    private DamageType damageType;
    private int power;
    private long itemHash;
    private long itemInstanceId;
    private boolean equipped;

    // Enhanced fields
    private String archetype; // e.g., "Aggressive Frame", "Lightweight Frame"
    private Map<String, Integer> stats; // e.g., {"Range": 50, "Stability": 40, etc.}
    private List<Perk> perks; // List of perks with name, description, and icon
    private String rpm; // Rounds per minute for weapons
    private String magazine; // Magazine size
    private String intrinsicPerk; // Weapon's intrinsic perk/trait

    public static class Perk {
        private String name;
        private String description;
        private String iconUrl;
        private boolean isActive; // For selectable perks

        public Perk() {}

        public Perk(String name, String description, String iconUrl, boolean isActive) {
            this.name = name;
            this.description = description;
            this.iconUrl = iconUrl;
            this.isActive = isActive;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getIconUrl() { return iconUrl; }
        public void setIconUrl(String iconUrl) { this.iconUrl = iconUrl; }
        public boolean isActive() { return isActive; }
        public void setActive(boolean active) { isActive = active; }
    }

    public enum WeaponSlot {
        KINETIC("Kinetic Weapons"),
        ENERGY("Energy Weapons"),
        POWER("Power Weapons");

        private final String displayName;

        WeaponSlot(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum WeaponType {
        AUTO_RIFLE("Auto Rifle"),
        HAND_CANNON("Hand Cannon"),
        SCOUT_RIFLE("Scout Rifle"),
        PULSE_RIFLE("Pulse Rifle"),
        SIDEARM("Sidearm"),
        SUBMACHINE_GUN("Submachine Gun"),
        BOW("Bow"),
        SHOTGUN("Shotgun"),
        SNIPER_RIFLE("Sniper Rifle"),
        FUSION_RIFLE("Fusion Rifle"),
        TRACE_RIFLE("Trace Rifle"),
        GLAIVE("Glaive"),
        ROCKET_LAUNCHER("Rocket Launcher"),
        GRENADE_LAUNCHER("Grenade Launcher"),
        LINEAR_FUSION_RIFLE("Linear Fusion Rifle"),
        MACHINE_GUN("Machine Gun"),
        SWORD("Sword"),
        UNKNOWN("Unknown");

        private final String displayName;

        WeaponType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum DamageType {
        KINETIC("Kinetic", "#c5c5c5"),
        ARC("Arc", "#79bbe8"),
        SOLAR("Solar", "#f0631e"),
        VOID("Void", "#b184c5"),
        STASIS("Stasis", "#4d88ff"),
        STRAND("Strand", "#3bba5c");

        private final String displayName;
        private final String color;

        DamageType(String displayName, String color) {
            this.displayName = displayName;
            this.color = color;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getColor() {
            return color;
        }
    }

    public WeaponItem() {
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

    public WeaponSlot getSlot() {
        return slot;
    }

    public void setSlot(WeaponSlot slot) {
        this.slot = slot;
    }

    public WeaponType getWeaponType() {
        return weaponType;
    }

    public void setWeaponType(WeaponType weaponType) {
        this.weaponType = weaponType;
    }

    public DamageType getDamageType() {
        return damageType;
    }

    public void setDamageType(DamageType damageType) {
        this.damageType = damageType;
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

    public String getArchetype() {
        return archetype;
    }

    public void setArchetype(String archetype) {
        this.archetype = archetype;
    }

    public Map<String, Integer> getStats() {
        return stats;
    }

    public void setStats(Map<String, Integer> stats) {
        this.stats = stats;
    }

    public List<Perk> getPerks() {
        return perks;
    }

    public void setPerks(List<Perk> perks) {
        this.perks = perks;
    }

    public String getRpm() {
        return rpm;
    }

    public void setRpm(String rpm) {
        this.rpm = rpm;
    }

    public String getMagazine() {
        return magazine;
    }

    public void setMagazine(String magazine) {
        this.magazine = magazine;
    }

    public String getIntrinsicPerk() {
        return intrinsicPerk;
    }

    public void setIntrinsicPerk(String intrinsicPerk) {
        this.intrinsicPerk = intrinsicPerk;
    }
}
