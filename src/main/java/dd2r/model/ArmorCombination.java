package dd2r.model;

import java.util.Map;

public class ArmorCombination {
    private ArmorItem helmet;
    private ArmorItem gauntlets;
    private ArmorItem chest;
    private ArmorItem legs;
    private ArmorItem classItem;

    // Total stats for this combination
    private Map<String, Integer> totalStats;

    // Which stat requirements were met
    private Map<String, Boolean> requirementsMet;

    // Overall score (how close to target stats)
    private double score;

    public ArmorCombination() {
    }

    public ArmorCombination(ArmorItem helmet, ArmorItem gauntlets, ArmorItem chest, ArmorItem legs, ArmorItem classItem) {
        this.helmet = helmet;
        this.gauntlets = gauntlets;
        this.chest = chest;
        this.legs = legs;
        this.classItem = classItem;
    }

    // Getters and Setters
    public ArmorItem getHelmet() {
        return helmet;
    }

    public void setHelmet(ArmorItem helmet) {
        this.helmet = helmet;
    }

    public ArmorItem getGauntlets() {
        return gauntlets;
    }

    public void setGauntlets(ArmorItem gauntlets) {
        this.gauntlets = gauntlets;
    }

    public ArmorItem getChest() {
        return chest;
    }

    public void setChest(ArmorItem chest) {
        this.chest = chest;
    }

    public ArmorItem getLegs() {
        return legs;
    }

    public void setLegs(ArmorItem legs) {
        this.legs = legs;
    }

    public ArmorItem getClassItem() {
        return classItem;
    }

    public void setClassItem(ArmorItem classItem) {
        this.classItem = classItem;
    }

    public Map<String, Integer> getTotalStats() {
        return totalStats;
    }

    public void setTotalStats(Map<String, Integer> totalStats) {
        this.totalStats = totalStats;
    }

    public Map<String, Boolean> getRequirementsMet() {
        return requirementsMet;
    }

    public void setRequirementsMet(Map<String, Boolean> requirementsMet) {
        this.requirementsMet = requirementsMet;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }
}
