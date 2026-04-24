package dd2r.model;

import java.time.LocalDateTime;
import java.util.Map;

public class Loadout {
    private String id;
    private String name;
    private String userId; // Bungie membership ID
    private String characterClass; // Warlock, Hunter, Titan

    // Armor pieces (itemInstanceId for each slot)
    private Long helmetInstanceId;
    private Long gauntletsInstanceId;
    private Long chestInstanceId;
    private Long legsInstanceId;
    private Long classItemInstanceId;

    // Optional: Store the item hashes too for reference
    private Long helmetHash;
    private Long gauntletsHash;
    private Long chestHash;
    private Long legsHash;
    private Long classItemHash;

    // Stat requirements that this loadout aims to meet
    private Map<String, Integer> targetStats; // e.g., {"Health": 100, "Grenade": 60}

    // Calculated total stats for this loadout
    private Map<String, Integer> totalStats;

    // Exotic selection (name of the exotic armor piece)
    private String exoticName;
    private String exoticSlot; // Which slot the exotic is in

    // Metadata
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String notes;

    public Loadout() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Loadout(String id, String name, String userId, String characterClass) {
        this.id = id;
        this.name = name;
        this.userId = userId;
        this.characterClass = characterClass;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getCharacterClass() {
        return characterClass;
    }

    public void setCharacterClass(String characterClass) {
        this.characterClass = characterClass;
    }

    public Long getHelmetInstanceId() {
        return helmetInstanceId;
    }

    public void setHelmetInstanceId(Long helmetInstanceId) {
        this.helmetInstanceId = helmetInstanceId;
    }

    public Long getGauntletsInstanceId() {
        return gauntletsInstanceId;
    }

    public void setGauntletsInstanceId(Long gauntletsInstanceId) {
        this.gauntletsInstanceId = gauntletsInstanceId;
    }

    public Long getChestInstanceId() {
        return chestInstanceId;
    }

    public void setChestInstanceId(Long chestInstanceId) {
        this.chestInstanceId = chestInstanceId;
    }

    public Long getLegsInstanceId() {
        return legsInstanceId;
    }

    public void setLegsInstanceId(Long legsInstanceId) {
        this.legsInstanceId = legsInstanceId;
    }

    public Long getClassItemInstanceId() {
        return classItemInstanceId;
    }

    public void setClassItemInstanceId(Long classItemInstanceId) {
        this.classItemInstanceId = classItemInstanceId;
    }

    public Long getHelmetHash() {
        return helmetHash;
    }

    public void setHelmetHash(Long helmetHash) {
        this.helmetHash = helmetHash;
    }

    public Long getGauntletsHash() {
        return gauntletsHash;
    }

    public void setGauntletsHash(Long gauntletsHash) {
        this.gauntletsHash = gauntletsHash;
    }

    public Long getChestHash() {
        return chestHash;
    }

    public void setChestHash(Long chestHash) {
        this.chestHash = chestHash;
    }

    public Long getLegsHash() {
        return legsHash;
    }

    public void setLegsHash(Long legsHash) {
        this.legsHash = legsHash;
    }

    public Long getClassItemHash() {
        return classItemHash;
    }

    public void setClassItemHash(Long classItemHash) {
        this.classItemHash = classItemHash;
    }

    public Map<String, Integer> getTargetStats() {
        return targetStats;
    }

    public void setTargetStats(Map<String, Integer> targetStats) {
        this.targetStats = targetStats;
    }

    public Map<String, Integer> getTotalStats() {
        return totalStats;
    }

    public void setTotalStats(Map<String, Integer> totalStats) {
        this.totalStats = totalStats;
    }

    public String getExoticName() {
        return exoticName;
    }

    public void setExoticName(String exoticName) {
        this.exoticName = exoticName;
    }

    public String getExoticSlot() {
        return exoticSlot;
    }

    public void setExoticSlot(String exoticSlot) {
        this.exoticSlot = exoticSlot;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
