package dd2r.service;

import dd2r.model.ArmorCombination;
import dd2r.model.ArmorItem;
import dd2r.model.Loadout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class LoadoutService {

    private static final Logger log = LoggerFactory.getLogger(LoadoutService.class);

    // In-memory storage for loadouts (in a real app, this would be a database)
    private final Map<String, Map<String, Loadout>> userLoadouts = new ConcurrentHashMap<>();

    // Maximum number of loadouts per user
    private static final int MAX_LOADOUTS = 10;

    /**
     * Get all loadouts for a user
     */
    public List<Loadout> getLoadoutsForUser(String userId) {
        Map<String, Loadout> loadouts = userLoadouts.get(userId);
        if (loadouts == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(loadouts.values());
    }

    /**
     * Get a specific loadout by ID
     */
    public Loadout getLoadout(String userId, String loadoutId) {
        Map<String, Loadout> loadouts = userLoadouts.get(userId);
        if (loadouts == null) {
            return null;
        }
        return loadouts.get(loadoutId);
    }

    /**
     * Create a new loadout
     */
    public Loadout createLoadout(String userId, Loadout loadout) {
        Map<String, Loadout> loadouts = userLoadouts.computeIfAbsent(userId, k -> new ConcurrentHashMap<>());

        if (loadouts.size() >= MAX_LOADOUTS) {
            throw new IllegalStateException("Maximum number of loadouts (" + MAX_LOADOUTS + ") reached");
        }

        String id = UUID.randomUUID().toString();
        loadout.setId(id);
        loadout.setUserId(userId);

        loadouts.put(id, loadout);
        log.info("Created loadout {} for user {}", id, userId);

        return loadout;
    }

    /**
     * Update an existing loadout
     */
    public Loadout updateLoadout(String userId, String loadoutId, Loadout updatedLoadout) {
        Map<String, Loadout> loadouts = userLoadouts.get(userId);
        if (loadouts == null || !loadouts.containsKey(loadoutId)) {
            return null;
        }

        updatedLoadout.setId(loadoutId);
        updatedLoadout.setUserId(userId);
        updatedLoadout.setUpdatedAt(java.time.LocalDateTime.now());

        loadouts.put(loadoutId, updatedLoadout);
        log.info("Updated loadout {} for user {}", loadoutId, userId);

        return updatedLoadout;
    }

    /**
     * Delete a loadout
     */
    public boolean deleteLoadout(String userId, String loadoutId) {
        Map<String, Loadout> loadouts = userLoadouts.get(userId);
        if (loadouts == null) {
            return false;
        }

        Loadout removed = loadouts.remove(loadoutId);
        if (removed != null) {
            log.info("Deleted loadout {} for user {}", loadoutId, userId);
            return true;
        }
        return false;
    }

    /**
     * Find armor combinations that meet stat requirements with pagination
     */
    public Map<String, Object> findArmorCombinationsWithPagination(
            List<ArmorItem> availableArmor,
            Map<String, Integer> targetStats,
            String exoticName,
            int page,
            int pageSize) {

        // Find all valid combinations
        List<ArmorCombination> allCombinations = findArmorCombinations(
                availableArmor, targetStats, exoticName, Integer.MAX_VALUE);

        // Calculate pagination
        int totalCombinations = allCombinations.size();
        int totalPages = (int) Math.ceil((double) totalCombinations / pageSize);
        int startIndex = (page - 1) * pageSize;
        int endIndex = Math.min(startIndex + pageSize, totalCombinations);

        // Get the page of results
        List<ArmorCombination> pageResults = (startIndex < totalCombinations)
                ? allCombinations.subList(startIndex, endIndex)
                : new ArrayList<>();

        // Build response
        Map<String, Object> response = new HashMap<>();
        response.put("combinations", pageResults);
        response.put("page", page);
        response.put("pageSize", pageSize);
        response.put("totalCombinations", totalCombinations);
        response.put("totalPages", totalPages);

        log.info("Returning page {} of {} (showing {} combinations out of {})",
                page, totalPages, pageResults.size(), totalCombinations);

        return response;
    }

    /**
     * Find armor combinations that meet stat requirements
     */
    public List<ArmorCombination> findArmorCombinations(
            List<ArmorItem> availableArmor,
            Map<String, Integer> targetStats,
            String exoticName,
            int maxResults) {

        log.info("Finding armor combinations. Available armor: {}, Target stats: {}, Exotic: {}",
                availableArmor.size(), targetStats, exoticName);

        // Group armor by slot and deduplicate by instance ID
        // This prevents duplicate armor pieces (e.g., same item at different power levels from being counted multiple times)
        Map<ArmorItem.ArmorSlot, List<ArmorItem>> armorBySlot = availableArmor.stream()
                .filter(item -> item.getStats() != null && !item.getStats().isEmpty())
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(
                                ArmorItem::getItemInstanceId,
                                item -> item,
                                (existing, replacement) -> existing // Keep first occurrence
                        ),
                        map -> map.values().stream()
                                .collect(Collectors.groupingBy(ArmorItem::getSlot))
                ));

        List<ArmorItem> helmets = armorBySlot.getOrDefault(ArmorItem.ArmorSlot.HELMET, new ArrayList<>());
        List<ArmorItem> gauntlets = armorBySlot.getOrDefault(ArmorItem.ArmorSlot.GAUNTLETS, new ArrayList<>());
        List<ArmorItem> chests = armorBySlot.getOrDefault(ArmorItem.ArmorSlot.CHEST, new ArrayList<>());
        List<ArmorItem> legs = armorBySlot.getOrDefault(ArmorItem.ArmorSlot.LEGS, new ArrayList<>());
        List<ArmorItem> classItems = armorBySlot.getOrDefault(ArmorItem.ArmorSlot.CLASS_ITEM, new ArrayList<>());

        // If an exotic is specified, filter to only that exotic and only legendary for other slots
        if (exoticName != null && !exoticName.isEmpty() && !exoticName.equals("none")) {
            log.info("Filtering for exotic: '{}'", exoticName);
            helmets = filterByExotic(helmets, exoticName, "Exotic", "Legendary");
            gauntlets = filterByExotic(gauntlets, exoticName, "Exotic", "Legendary");
            chests = filterByExotic(chests, exoticName, "Exotic", "Legendary");
            legs = filterByExotic(legs, exoticName, "Exotic", "Legendary");
            classItems = filterByExotic(classItems, exoticName, "Exotic", "Legendary");

            // Check if we found the exotic in any slot and log which slot
            long helmetExoticCount = helmets.stream().filter(h -> h.getName().equalsIgnoreCase(exoticName) && "Exotic".equalsIgnoreCase(h.getTierType())).count();
            long gauntletExoticCount = gauntlets.stream().filter(g -> g.getName().equalsIgnoreCase(exoticName) && "Exotic".equalsIgnoreCase(g.getTierType())).count();
            long chestExoticCount = chests.stream().filter(c -> c.getName().equalsIgnoreCase(exoticName) && "Exotic".equalsIgnoreCase(c.getTierType())).count();
            long legExoticCount = legs.stream().filter(l -> l.getName().equalsIgnoreCase(exoticName) && "Exotic".equalsIgnoreCase(l.getTierType())).count();
            long classItemExoticCount = classItems.stream().filter(ci -> ci.getName().equalsIgnoreCase(exoticName) && "Exotic".equalsIgnoreCase(ci.getTierType())).count();

            long totalExoticCount = helmetExoticCount + gauntletExoticCount + chestExoticCount + legExoticCount + classItemExoticCount;

            if (totalExoticCount == 0) {
                log.warn("Exotic '{}' not found in any armor slot! Check if the exotic name matches exactly.", exoticName);
            } else {
                log.info("Found {} instance(s) of exotic '{}' - Helmets: {}, Gauntlets: {}, Chests: {}, Legs: {}, Class Items: {}",
                        totalExoticCount, exoticName, helmetExoticCount, gauntletExoticCount, chestExoticCount, legExoticCount, classItemExoticCount);
            }
        } else {
            // If no exotic specified, only use legendary armor
            helmets = filterByTier(helmets, "Legendary");
            gauntlets = filterByTier(gauntlets, "Legendary");
            chests = filterByTier(chests, "Legendary");
            legs = filterByTier(legs, "Legendary");
            classItems = filterByTier(classItems, "Legendary");
        }

        log.info("After filtering - Helmets: {}, Gauntlets: {}, Chests: {}, Legs: {}, Class Items: {}",
                helmets.size(), gauntlets.size(), chests.size(), legs.size(), classItems.size());

        // OPTIMIZATION: Limit armor pieces per slot to prevent exponential explosion
        // For large collections, keep only the best pieces based on total stats and relevant stats
        // With parallel processing, we can handle more items per slot
        int MAX_ITEMS_PER_SLOT = 40; // Balanced for speed and variety

        // Make lists final for lambda expressions
        final List<ArmorItem> optimizedHelmets = optimizeArmorList(helmets, targetStats, MAX_ITEMS_PER_SLOT);
        final List<ArmorItem> optimizedGauntlets = optimizeArmorList(gauntlets, targetStats, MAX_ITEMS_PER_SLOT);
        final List<ArmorItem> optimizedChests = optimizeArmorList(chests, targetStats, MAX_ITEMS_PER_SLOT);
        final List<ArmorItem> optimizedLegs = optimizeArmorList(legs, targetStats, MAX_ITEMS_PER_SLOT);
        final List<ArmorItem> optimizedClassItems = optimizeArmorList(classItems, targetStats, MAX_ITEMS_PER_SLOT);

        log.info("After optimization - Helmets: {}, Gauntlets: {}, Chests: {}, Legs: {}, Class Items: {}",
                optimizedHelmets.size(), optimizedGauntlets.size(), optimizedChests.size(), optimizedLegs.size(), optimizedClassItems.size());

        long estimatedCombinations = (long) optimizedHelmets.size() * optimizedGauntlets.size() * optimizedChests.size() * optimizedLegs.size() * optimizedClassItems.size();
        log.info("Estimated combinations to check: {} (using parallel processing)", estimatedCombinations);

        // Use parallel processing to utilize all CPU cores
        int availableProcessors = Runtime.getRuntime().availableProcessors();
        log.info("Using {} CPU cores for parallel processing", availableProcessors);

        long startTime = System.currentTimeMillis();

        log.info("Searching for combinations that meet target stats: {}", targetStats);

        // Generate combinations in parallel using streams
        // Don't use limit() - it can cause us to miss valid combinations with low requirements
        List<ArmorCombination> validCombinations = optimizedHelmets.parallelStream()
                .flatMap(helmet -> optimizedGauntlets.stream()
                        .flatMap(gauntlet -> optimizedChests.stream()
                                .flatMap(chest -> optimizedLegs.stream()
                                        .flatMap(leg -> optimizedClassItems.stream()
                                                .map(classItem -> {
                                                    // Create combination
                                                    ArmorCombination combination = new ArmorCombination(helmet, gauntlet, chest, leg, classItem);
                                                    Map<String, Integer> totalStats = calculateTotalStats(combination);
                                                    combination.setTotalStats(totalStats);

                                                    Map<String, Boolean> requirementsMet = checkRequirements(totalStats, targetStats);
                                                    combination.setRequirementsMet(requirementsMet);

                                                    double score = calculateScore(totalStats, targetStats);
                                                    combination.setScore(score);

                                                    return combination;
                                                })
                                        )
                                )
                        )
                )
                // Filter to only combinations that meet all requirements
                .filter(combination -> combination.getRequirementsMet().values().stream().allMatch(met -> met))
                .collect(Collectors.toList());

        // If an exotic was specified, ensure all combinations actually contain it
        if (exoticName != null && !exoticName.isEmpty() && !exoticName.equals("none")) {
            final String exoticNameFinal = exoticName;
            validCombinations = validCombinations.stream()
                    .filter(combination -> {
                        boolean hasExotic = combination.getHelmet().getName().equalsIgnoreCase(exoticNameFinal) ||
                                combination.getGauntlets().getName().equalsIgnoreCase(exoticNameFinal) ||
                                combination.getChest().getName().equalsIgnoreCase(exoticNameFinal) ||
                                combination.getLegs().getName().equalsIgnoreCase(exoticNameFinal) ||
                                combination.getClassItem().getName().equalsIgnoreCase(exoticNameFinal);

                        if (!hasExotic) {
                            log.debug("Filtering out combination without exotic: H={}, Ga={}, Ch={}, L={}, C={}",
                                    combination.getHelmet().getName(),
                                    combination.getGauntlets().getName(),
                                    combination.getChest().getName(),
                                    combination.getLegs().getName(),
                                    combination.getClassItem().getName());
                        }

                        return hasExotic;
                    })
                    .collect(Collectors.toList());

            log.info("After exotic validation: {} combinations contain '{}'", validCombinations.size(), exoticName);
        }

        long endTime = System.currentTimeMillis();
        log.info("Found {} valid combinations in {} ms using parallel processing",
                validCombinations.size(), (endTime - startTime));

        // Deduplicate combinations based on unique armor piece instance IDs
        // This prevents showing the same combination multiple times
        List<ArmorCombination> uniqueCombinations = deduplicateCombinations(validCombinations);

        if (uniqueCombinations.size() < validCombinations.size()) {
            log.info("Removed {} duplicate combinations, {} unique combinations remain",
                    validCombinations.size() - uniqueCombinations.size(), uniqueCombinations.size());
        }

        // Sort by score (best matches first) and limit results
        return uniqueCombinations.stream()
                .sorted(Comparator.comparingDouble(ArmorCombination::getScore).reversed())
                .limit(maxResults)
                .collect(Collectors.toList());
    }

    /**
     * Remove duplicate combinations that use the same armor pieces
     * Deduplicates based on the unique combination of item instance IDs
     */
    private List<ArmorCombination> deduplicateCombinations(List<ArmorCombination> combinations) {
        Map<String, ArmorCombination> uniqueMap = new java.util.LinkedHashMap<>();

        for (ArmorCombination combo : combinations) {
            // Create a unique key from all item instance IDs
            String key = combo.getHelmet().getItemInstanceId() + "_" +
                         combo.getGauntlets().getItemInstanceId() + "_" +
                         combo.getChest().getItemInstanceId() + "_" +
                         combo.getLegs().getItemInstanceId() + "_" +
                         combo.getClassItem().getItemInstanceId();

            // Keep the first occurrence (or the one with better score if you prefer)
            if (!uniqueMap.containsKey(key)) {
                uniqueMap.put(key, combo);
            } else {
                // Optional: keep the one with better score
                ArmorCombination existing = uniqueMap.get(key);
                if (combo.getScore() > existing.getScore()) {
                    uniqueMap.put(key, combo);
                }
            }
        }

        return new ArrayList<>(uniqueMap.values());
    }

    /**
     * Optimize armor list by keeping only the best pieces for the given target stats
     * This prevents exponential explosion of combinations for large collections
     *
     * Uses dominance pruning: if armor piece A is >= armor piece B in all relevant stats,
     * then B can be safely removed as it will never produce a better combination than A.
     */
    private List<ArmorItem> optimizeArmorList(List<ArmorItem> items, Map<String, Integer> targetStats, int maxItems) {
        if (items.size() <= maxItems) {
            return items;
        }

        // STEP 1: Dominance-based pruning
        // Remove items that are strictly dominated by another item in all relevant stats
        List<ArmorItem> prunedItems = pruneByDominance(items, targetStats);

        log.debug("Dominance pruning: {} items -> {} items", items.size(), prunedItems.size());

        // If still too many, use scoring to reduce further
        if (prunedItems.size() <= maxItems) {
            return prunedItems;
        }

        // STEP 2: Score-based reduction (only if needed after pruning)
        List<ArmorItem> scoredItems = prunedItems.stream()
                .map(item -> {
                    double score = 0.0;

                    // Add total stats score
                    if (item.getTotalStats() != null) {
                        score += item.getTotalStats();
                    }

                    // Add bonus for relevant stats (stats in target)
                    if (item.getStats() != null && targetStats != null) {
                        for (Map.Entry<String, Integer> targetStat : targetStats.entrySet()) {
                            Integer itemStatValue = item.getStats().get(targetStat.getKey());
                            if (itemStatValue != null) {
                                // Bonus: 2x the value of relevant stats
                                score += itemStatValue * 2.0;
                            }
                        }
                    }

                    return new ScoredArmorItem(item, score);
                })
                .sorted(Comparator.comparingDouble(ScoredArmorItem::getScore).reversed())
                .limit(maxItems)
                .map(ScoredArmorItem::getItem)
                .collect(Collectors.toList());

        log.debug("Score-based reduction: {} items -> {} items", prunedItems.size(), scoredItems.size());
        return scoredItems;
    }

    /**
     * Prune items using dominance relationship.
     * Item A dominates item B if:
     * - A has >= stats than B in ALL target stats
     * - A has >= total stats than B
     *
     * If A dominates B, then B can never produce a better combination than A.
     */
    private List<ArmorItem> pruneByDominance(List<ArmorItem> items, Map<String, Integer> targetStats) {
        List<ArmorItem> nonDominatedItems = new ArrayList<>();

        // Get all stat names we care about (target stats + overall quality)
        Set<String> relevantStats = new HashSet<>();
        if (targetStats != null && !targetStats.isEmpty()) {
            relevantStats.addAll(targetStats.keySet());
        } else {
            // If no target stats, consider all armor stats
            relevantStats.addAll(Set.of("Health", "Grenade", "Melee", "Super", "Weapons", "Class"));
        }

        for (ArmorItem candidate : items) {
            boolean isDominated = false;

            // Check if any existing non-dominated item dominates this candidate
            for (ArmorItem existing : nonDominatedItems) {
                if (dominates(existing, candidate, relevantStats)) {
                    isDominated = true;
                    break;
                }
            }

            if (!isDominated) {
                // Remove any items from nonDominatedItems that this candidate dominates
                nonDominatedItems.removeIf(existing -> dominates(candidate, existing, relevantStats));

                // Add the candidate
                nonDominatedItems.add(candidate);
            }
        }

        return nonDominatedItems;
    }

    /**
     * Check if item A dominates item B.
     * A dominates B if A is >= B in all relevant stats AND A is strictly > B in at least one stat.
     */
    private boolean dominates(ArmorItem a, ArmorItem b, Set<String> relevantStats) {
        if (a.getStats() == null || b.getStats() == null) {
            return false;
        }

        boolean strictlyBetterInAtLeastOne = false;

        // Check each relevant stat
        for (String stat : relevantStats) {
            int aValue = a.getStats().getOrDefault(stat, 0);
            int bValue = b.getStats().getOrDefault(stat, 0);

            if (aValue < bValue) {
                // A is worse than B in this stat, cannot dominate
                return false;
            }

            if (aValue > bValue) {
                strictlyBetterInAtLeastOne = true;
            }
        }

        // Also compare total stats as a tiebreaker
        int aTotalStats = a.getTotalStats() != null ? a.getTotalStats() : 0;
        int bTotalStats = b.getTotalStats() != null ? b.getTotalStats() : 0;

        if (aTotalStats < bTotalStats) {
            return false;
        }

        if (aTotalStats > bTotalStats) {
            strictlyBetterInAtLeastOne = true;
        }

        // A dominates B only if it's >= in all stats AND strictly better in at least one
        return strictlyBetterInAtLeastOne;
    }

    /**
     * Helper class for scoring armor items
     */
    private static class ScoredArmorItem {
        private final ArmorItem item;
        private final double score;

        public ScoredArmorItem(ArmorItem item, double score) {
            this.item = item;
            this.score = score;
        }

        public ArmorItem getItem() {
            return item;
        }

        public double getScore() {
            return score;
        }
    }

    /**
     * Filter armor pieces to include only the specified exotic or only legendary items
     */
    private List<ArmorItem> filterByExotic(List<ArmorItem> items, String exoticName, String exoticTier, String nonExoticTier) {
        List<ArmorItem> result = items.stream()
                .filter(item -> {
                    if (item.getName().equalsIgnoreCase(exoticName)) {
                        boolean matches = exoticTier.equalsIgnoreCase(item.getTierType());
                        if (matches) {
                            log.debug("Found exotic match: {} (tier: {})", item.getName(), item.getTierType());
                        }
                        return matches;
                    } else {
                        return nonExoticTier.equalsIgnoreCase(item.getTierType());
                    }
                })
                .collect(Collectors.toList());

        log.debug("filterByExotic for '{}': {} items before filter, {} items after filter",
                exoticName, items.size(), result.size());

        return result;
    }

    /**
     * Filter armor pieces by tier type
     */
    private List<ArmorItem> filterByTier(List<ArmorItem> items, String tierType) {
        return items.stream()
                .filter(item -> tierType.equalsIgnoreCase(item.getTierType()))
                .collect(Collectors.toList());
    }

    /**
     * Calculate total stats for an armor combination
     */
    private Map<String, Integer> calculateTotalStats(ArmorCombination combination) {
        Map<String, Integer> totalStats = new HashMap<>();

        // Define all possible stats
        String[] statNames = {"Health", "Grenade", "Melee", "Super", "Weapons", "Class"};
        for (String stat : statNames) {
            totalStats.put(stat, 0);
        }

        // Sum stats from all armor pieces
        addStatsFromArmor(totalStats, combination.getHelmet());
        addStatsFromArmor(totalStats, combination.getGauntlets());
        addStatsFromArmor(totalStats, combination.getChest());
        addStatsFromArmor(totalStats, combination.getLegs());
        addStatsFromArmor(totalStats, combination.getClassItem());

        return totalStats;
    }

    /**
     * Add stats from an armor piece to the total
     */
    private void addStatsFromArmor(Map<String, Integer> totalStats, ArmorItem armor) {
        if (armor == null || armor.getStats() == null) {
            return;
        }

        for (Map.Entry<String, Integer> entry : armor.getStats().entrySet()) {
            String stat = entry.getKey();
            Integer value = entry.getValue();
            totalStats.put(stat, totalStats.getOrDefault(stat, 0) + value);
        }
    }

    /**
     * Check if requirements are met
     */
    private Map<String, Boolean> checkRequirements(Map<String, Integer> totalStats, Map<String, Integer> targetStats) {
        Map<String, Boolean> requirementsMet = new HashMap<>();

        for (Map.Entry<String, Integer> entry : targetStats.entrySet()) {
            String stat = entry.getKey();
            Integer targetValue = entry.getValue();
            Integer actualValue = totalStats.getOrDefault(stat, 0);

            requirementsMet.put(stat, actualValue >= targetValue);
        }

        return requirementsMet;
    }

    /**
     * Calculate a score for how well the combination matches the target
     * Higher score = better match
     */
    private double calculateScore(Map<String, Integer> totalStats, Map<String, Integer> targetStats) {
        double score = 0.0;

        // Bonus for meeting requirements
        for (Map.Entry<String, Integer> entry : targetStats.entrySet()) {
            String stat = entry.getKey();
            Integer targetValue = entry.getValue();
            Integer actualValue = totalStats.getOrDefault(stat, 0);

            if (actualValue >= targetValue) {
                // Met requirement: +100 points
                score += 100.0;

                // Small bonus for exact match (no wasted stats)
                if (actualValue.equals(targetValue)) {
                    score += 10.0;
                }

                // Small penalty for exceeding requirement (wasted stats)
                int excess = actualValue - targetValue;
                score -= excess * 0.5;
            } else {
                // Didn't meet requirement: penalty based on how far off
                int deficit = targetValue - actualValue;
                score -= deficit * 2.0;
            }
        }

        // Bonus for overall higher stats in non-targeted areas
        for (Map.Entry<String, Integer> entry : totalStats.entrySet()) {
            String stat = entry.getKey();
            Integer value = entry.getValue();

            if (!targetStats.containsKey(stat)) {
                score += value * 0.1; // Small bonus for extra stats
            }
        }

        return score;
    }
}
