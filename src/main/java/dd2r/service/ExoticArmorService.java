package dd2r.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Service for managing exotic armor information without requiring user inventory access.
 * Uses a curated list of exotic armor pieces for quick dropdown population.
 */
@Service
public class ExoticArmorService {

    private static final Logger log = LoggerFactory.getLogger(ExoticArmorService.class);

    // Static list of exotic armor by class and slot
    // This avoids expensive API calls just to populate the exotic dropdown
    private static final Map<String, Map<String, List<ExoticInfo>>> EXOTIC_ARMOR = new HashMap<>();

    public static class ExoticInfo {
        public final String name;
        public final String slot;
        public final long itemHash;

        public ExoticInfo(String name, String slot, long itemHash) {
            this.name = name;
            this.slot = slot;
            this.itemHash = itemHash;
        }

        public String getName() { return name; }
        public String getSlot() { return slot; }
        public long getItemHash() { return itemHash; }
    }

    static {
        // Initialize Titan exotics
        Map<String, List<ExoticInfo>> titanExotics = new HashMap<>();
        titanExotics.put("HELMET", Arrays.asList(
            new ExoticInfo("Helm of Saint-14", "HELMET", 3838590505L),
            new ExoticInfo("One-Eyed Mask", "HELMET", 419976108L),
            new ExoticInfo("Insurmountable Skullfort", "HELMET", 1095647061L),
            new ExoticInfo("Mask of the Quiet One", "HELMET", 2936268787L),
            new ExoticInfo("Eternal Warrior", "HELMET", 3807544519L),
            new ExoticInfo("Helm of Inmost Light", "HELMET", 2745886386L)
        ));
        titanExotics.put("GAUNTLETS", Arrays.asList(
            new ExoticInfo("Synthoceps", "GAUNTLETS", 4154534737L),
            new ExoticInfo("Wormgod Caress", "GAUNTLETS", 954488638L),
            new ExoticInfo("Doom Fang Pauldron", "GAUNTLETS", 3828041654L),
            new ExoticInfo("Ursa Furiosa", "GAUNTLETS", 1484561250L),
            new ExoticInfo("Acd/0 Feedback Fence", "GAUNTLETS", 3650142795L),
            new ExoticInfo("No Backup Plans", "GAUNTLETS", 437406379L)
        ));
        titanExotics.put("CHEST", Arrays.asList(
            new ExoticInfo("Heart of Inmost Light", "CHEST", 3425365276L),
            new ExoticInfo("Actium War Rig", "CHEST", 1331525398L),
            new ExoticInfo("Crest of Alpha Lupi", "CHEST", 3838590507L),
            new ExoticInfo("Precious Scars", "CHEST", 2448907086L),
            new ExoticInfo("Cuirass of the Falling Star", "CHEST", 1831171750L),
            new ExoticInfo("Armamentarium", "CHEST", 2272927194L)
        ));
        titanExotics.put("LEGS", Arrays.asList(
            new ExoticInfo("Dunemarchers", "LEGS", 2479526830L),
            new ExoticInfo("Lion Rampant", "LEGS", 2999505317L),
            new ExoticInfo("Peacekeeper", "LEGS", 435887347L),
            new ExoticInfo("Mk. 44 Stand Asides", "LEGS", 3276561968L),
            new ExoticInfo("Path of Burning Steps", "LEGS", 2362268871L)
        ));
        EXOTIC_ARMOR.put("TITAN", titanExotics);

        // Initialize Hunter exotics
        Map<String, List<ExoticInfo>> hunterExotics = new HashMap<>();
        hunterExotics.put("HELMET", Arrays.asList(
            new ExoticInfo("Celestial Nighthawk", "HELMET", 1334554973L),
            new ExoticInfo("Wormhusk Crown", "HELMET", 615140745L),
            new ExoticInfo("Foetracer", "HELMET", 1054956257L),
            new ExoticInfo("Knucklehead Radar", "HELMET", 1818956670L),
            new ExoticInfo("Mask of Bakris", "HELMET", 1240616355L),
            new ExoticInfo("Gyrfalcon's Hauberk", "HELMET", 3547536927L)
        ));
        hunterExotics.put("GAUNTLETS", Arrays.asList(
            new ExoticInfo("Young Ahamkara's Spine", "GAUNTLETS", 1853119042L),
            new ExoticInfo("Ophidia Spathe", "GAUNTLETS", 3690867896L),
            new ExoticInfo("Shinobu's Vow", "GAUNTLETS", 3382698708L),
            new ExoticInfo("Athrys's Embrace", "GAUNTLETS", 1346004340L),
            new ExoticInfo("Mechaneer's Tricksleeves", "GAUNTLETS", 1623653768L)
        ));
        hunterExotics.put("CHEST", Arrays.asList(
            new ExoticInfo("The Sixth Coyote", "CHEST", 1394016731L),
            new ExoticInfo("Lucky Raspberry", "CHEST", 2172333004L),
            new ExoticInfo("Raiden Flux", "CHEST", 1175110537L),
            new ExoticInfo("Omnioculus", "CHEST", 3796510434L),
            new ExoticInfo("Star-Eater Scales", "CHEST", 1851729453L)
        ));
        hunterExotics.put("LEGS", Arrays.asList(
            new ExoticInfo("St0mp-EE5", "LEGS", 3791851366L),
            new ExoticInfo("Orpheus Rig", "LEGS", 1875573986L),
            new ExoticInfo("Fr0st-EE5", "LEGS", 701628188L),
            new ExoticInfo("Gemini Jester", "LEGS", 3229322037L),
            new ExoticInfo("Lucky Pants", "LEGS", 215536705L)
        ));
        EXOTIC_ARMOR.put("HUNTER", hunterExotics);

        // Initialize Warlock exotics
        Map<String, List<ExoticInfo>> warlockExotics = new HashMap<>();
        warlockExotics.put("HELMET", Arrays.asList(
            new ExoticInfo("Crown of Tempests", "HELMET", 1751111304L),
            new ExoticInfo("Eye of Another World", "HELMET", 1067050993L),
            new ExoticInfo("Nezarec's Sin", "HELMET", 3366446208L),
            new ExoticInfo("Verity's Brow", "HELMET", 2662598915L),
            new ExoticInfo("Dawn Chorus", "HELMET", 2523259660L),
            new ExoticInfo("Apotheosis Veil", "HELMET", 821296861L)
        ));
        warlockExotics.put("GAUNTLETS", Arrays.asList(
            new ExoticInfo("Sunbracers", "GAUNTLETS", 4114594776L),
            new ExoticInfo("Contraverse Hold", "GAUNTLETS", 1281267539L),
            new ExoticInfo("Karnstein Armlets", "GAUNTLETS", 2963993746L),
            new ExoticInfo("Claws of Ahamkara", "GAUNTLETS", 3287736848L),
            new ExoticInfo("Ophidian Aspect", "GAUNTLETS", 1062235556L),
            new ExoticInfo("Winter's Guile", "GAUNTLETS", 3796184193L)
        ));
        warlockExotics.put("CHEST", Arrays.asList(
            new ExoticInfo("Starfire Protocol", "CHEST", 3527982328L),
            new ExoticInfo("Phoenix Protocol", "CHEST", 1775862093L),
            new ExoticInfo("Vesper of Radius", "CHEST", 2713462959L),
            new ExoticInfo("Mantle of Battle Harmony", "CHEST", 1323820748L),
            new ExoticInfo("Osmiomancy Gloves", "CHEST", 1337167606L)
        ));
        warlockExotics.put("LEGS", Arrays.asList(
            new ExoticInfo("Transversive Steps", "LEGS", 2230116950L),
            new ExoticInfo("Lunafaction Boots", "LEGS", 2735846413L),
            new ExoticInfo("Geomag Stabilizers", "LEGS", 3641607465L),
            new ExoticInfo("Boots of the Assembler", "LEGS", 3442721242L),
            new ExoticInfo("Secant Filaments", "LEGS", 3332036097L)
        ));
        EXOTIC_ARMOR.put("WARLOCK", warlockExotics);
    }

    /**
     * Get all exotic armor for a given character class
     * This is MUCH faster than fetching user inventory - instant response!
     *
     * @param characterClass "Titan", "Hunter", or "Warlock"
     * @return List of exotic armor info objects
     */
    public List<Map<String, Object>> getAllExotics(String characterClass) {
        String classKey = characterClass.toUpperCase();
        Map<String, List<ExoticInfo>> exoticsBySlot = EXOTIC_ARMOR.get(classKey);

        if (exoticsBySlot == null) {
            log.warn("Unknown character class: {}", characterClass);
            return Collections.emptyList();
        }

        List<Map<String, Object>> result = new ArrayList<>();

        for (Map.Entry<String, List<ExoticInfo>> entry : exoticsBySlot.entrySet()) {
            for (ExoticInfo exotic : entry.getValue()) {
                Map<String, Object> exoticData = new HashMap<>();
                exoticData.put("name", exotic.getName());
                exoticData.put("slot", exotic.getSlot());
                exoticData.put("itemHash", exotic.getItemHash());
                result.add(exoticData);
            }
        }

        log.debug("Returning {} exotics for {}", result.size(), characterClass);
        return result;
    }

}
