package com.wynnmountbars.feeding;

import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import com.wynnmountbars.parser.TextSanitizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Complete catalog of Wynncraft Mount Feeder gathering materials (14 tiers x 8 material types = 112 items).
 * Stat vector indices:
 *   0: Speed
 *   1: Acceleration
 *   2: Jump Height / Altitude
 *   3: Energy
 *   4: Handling
 *   5: Toughness
 *   6: Boost
 *   7: Training
 */
public final class FeedingMaterial {
    public static final int STAT_COUNT = 8;
    public static final int[] TIER_THRESHOLDS = {1, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 105, 110, 115};

    public static final MountStat[] HORSE_STATS = {
            MountStat.SPEED,
            MountStat.ACCELERATION,
            MountStat.JUMP_HEIGHT,
            MountStat.ENERGY,
            MountStat.HANDLING,
            MountStat.TOUGHNESS,
            MountStat.BOOST,
            MountStat.TRAINING
    };

    public static final MountStat[] WYVERN_STATS = {
            MountStat.SPEED,
            MountStat.ACCELERATION,
            MountStat.ALTITUDE,
            MountStat.ENERGY,
            MountStat.HANDLING,
            MountStat.TOUGHNESS,
            MountStat.BOOST,
            MountStat.TRAINING
    };

    public enum MaterialCategory {
        INGOT,
        GEM,
        PLANK,
        PAPER,
        STRING,
        GRAINS,
        OIL,
        MEAT
    }

    private static final List<FeedingMaterial> ALL_MATERIALS = buildAllMaterials();

    private final int tier;
    private final String name;
    private final MaterialCategory category;
    private final String serverTexturePath;
    private final int[] gains;
    private final int totalGain;

    private FeedingMaterial(
            int tier,
            String name,
            MaterialCategory category,
            String serverTexturePath,
            int s0,
            int s1,
            int s2,
            int s3,
            int s4,
            int s5,
            int s6,
            int s7) {
        this.tier = tier;
        this.name = name;
        this.category = category;
        this.serverTexturePath = serverTexturePath;
        this.gains = new int[] {s0, s1, s2, s3, s4, s5, s6, s7};
        this.totalGain = s0 + s1 + s2 + s3 + s4 + s5 + s6 + s7;
    }

    public int tier() {
        return tier;
    }

    public String name() {
        return name;
    }

    public MaterialCategory category() {
        return category;
    }

    public String serverTexturePath() {
        return serverTexturePath;
    }

    public int gain(int statIndex) {
        return gains[statIndex];
    }

    public int totalGain() {
        return totalGain;
    }

    public String formatRaises(MountType mountType, int multiplier) {
        MountStat[] stats = statsFor(mountType);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < STAT_COUNT; i++) {
            int pts = gains[i] * multiplier;
            if (pts > 0) {
                if (!sb.isEmpty()) {
                    sb.append(", ");
                }
                sb.append(shortStatName(stats[i])).append(" +").append(pts);
            }
        }
        return sb.toString();
    }

    public static MountStat[] statsFor(MountType type) {
        return type == MountType.WYVERN ? WYVERN_STATS : HORSE_STATS;
    }

    public static int statIndex(MountStat stat) {
        return switch (stat) {
            case SPEED -> 0;
            case ACCELERATION -> 1;
            case JUMP_HEIGHT, ALTITUDE -> 2;
            case ENERGY -> 3;
            case HANDLING -> 4;
            case TOUGHNESS -> 5;
            case BOOST -> 6;
            case TRAINING -> 7;
        };
    }

    public static String shortStatName(MountStat stat) {
        return switch (stat) {
            case SPEED -> "Spd";
            case ACCELERATION -> "Acc";
            case JUMP_HEIGHT -> "Jmp";
            case ALTITUDE -> "Alt";
            case ENERGY -> "Eng";
            case HANDLING -> "Hnd";
            case TOUGHNESS -> "Tgh";
            case BOOST -> "Bst";
            case TRAINING -> "Trn";
        };
    }

    public static List<FeedingMaterial> all() {
        return ALL_MATERIALS;
    }

    public static int maxUsableTier(int highestCurrentLevel) {
        int best = 1;
        for (int threshold : TIER_THRESHOLDS) {
            if (threshold <= highestCurrentLevel) {
                best = threshold;
            }
        }
        return best;
    }

    public static Optional<FeedingMaterial> identifyByName(String rawItemName) {
        if (rawItemName == null || rawItemName.isEmpty()) {
            return Optional.empty();
        }
        String lower = TextSanitizer.stripToPlain(rawItemName).toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) {
            return Optional.empty();
        }
        for (FeedingMaterial mat : ALL_MATERIALS) {
            if (lower.contains(mat.name.toLowerCase(Locale.ROOT))) {
                return Optional.of(mat);
            }
        }
        return Optional.empty();
    }

    private static List<FeedingMaterial> buildAllMaterials() {
        List<FeedingMaterial> list = new ArrayList<>(112);

        addTier(list, 1, "Copper", "Oak", "Wheat", "Gudgeon", 4, 8, 2, 4, 6);
        addTier(list, 10, "Granite", "Birch", "Barley", "Trout", 5, 10, 2, 5, 8);
        addTier(list, 20, "Gold", "Willow", "Oat", "Salmon", 5, 12, 3, 6, 9);
        addTier(list, 30, "Sandstone", "Acacia", "Malt", "Carp", 6, 14, 3, 6, 11);
        addTier(list, 40, "Iron", "Spruce", "Hops", "Icefish", 6, 16, 3, 7, 12);
        addTier(list, 50, "Silver", "Jungle", "Rye", "Piranha", 7, 18, 4, 8, 14);
        addTier(list, 60, "Cobalt", "Dark", "Millet", "Koi", 8, 20, 4, 9, 15);
        addTier(list, 70, "Kanderstone", "Light", "Decay", "Gylia", 8, 22, 4, 10, 17);
        addTier(list, 80, "Diamond", "Pine", "Rice", "Bass", 9, 24, 4, 10, 18);
        addTier(list, 90, "Molten", "Avo", "Sorghum", "Molten", 9, 26, 5, 11, 20);
        addTier(list, 100, "Voidstone", "Sky", "Hemp", "Starfish", 10, 28, 5, 12, 21);
        addTier(list, 105, "Dernic", "Dernic", "Dernic", "Dernic", 10, 29, 5, 12, 22);
        addTier(list, 110, "Titanium", "Maple", "Jute", "Sturgeon", 11, 30, 5, 13, 23);
        addTier(list, 115, "Cinnabar", "Redwood", "Heather", "Mahseer", 11, 31, 5, 13, 23);

        return Collections.unmodifiableList(list);
    }

    private static void addTier(
            List<FeedingMaterial> out,
            int tier,
            String minePrefix,
            String woodPrefix,
            String farmPrefix,
            String fishPrefix,
            int twoOne,
            int twoTwo,
            int threeOne,
            int threeTwo,
            int threeThree) {
        String ingotSlug = mineIngotSlug(minePrefix);
        String gemSlug = mineGemSlug(minePrefix);
        String woodSlug = woodPrefix.toLowerCase(Locale.ROOT);
        String grainSlug = farmPrefix.toLowerCase(Locale.ROOT);
        String stringSlug = farmStringSlug(farmPrefix);
        String fishSlug = fishSlug(fishPrefix);

        // Ingot: Energy(twoOne), Toughness(twoTwo)
        out.add(new FeedingMaterial(
                tier, minePrefix + " Ingot", MaterialCategory.INGOT,
                "textures/wynn/economy/mining/ingot_" + ingotSlug + ".png",
                0, 0, 0, twoOne, 0, twoTwo, 0, 0));
        // Gem: Speed(threeTwo), Energy(threeOne), Training(threeThree)
        out.add(new FeedingMaterial(
                tier, minePrefix + " Gem", MaterialCategory.GEM,
                "textures/wynn/economy/mining/gem_" + gemSlug + ".png",
                threeTwo, 0, 0, threeOne, 0, 0, 0, threeThree));
        // Plank: Speed(threeOne), Acceleration(threeThree), Toughness(threeTwo)
        out.add(new FeedingMaterial(
                tier, woodPrefix + " Plank", MaterialCategory.PLANK,
                "textures/wynn/economy/woodcutting/plank_" + woodSlug + ".png",
                threeOne, threeThree, 0, 0, 0, threeTwo, 0, 0));
        // Paper: Jump/Altitude(twoTwo), Boost(twoOne)
        out.add(new FeedingMaterial(
                tier, woodPrefix + " Paper", MaterialCategory.PAPER,
                "textures/wynn/economy/woodcutting/paper_" + woodSlug + ".png",
                0, 0, twoTwo, 0, 0, 0, twoOne, 0));
        // String: Acceleration(threeOne), Handling(threeTwo), Boost(threeThree)
        out.add(new FeedingMaterial(
                tier, farmPrefix + " String", MaterialCategory.STRING,
                "textures/wynn/economy/farming/string_" + stringSlug + ".png",
                0, threeOne, 0, 0, threeTwo, 0, threeThree, 0));
        // Grains: Speed(twoTwo), Jump/Altitude(twoOne)
        out.add(new FeedingMaterial(
                tier, farmPrefix + " Grains", MaterialCategory.GRAINS,
                "textures/wynn/economy/farming/grain_" + grainSlug + ".png",
                twoTwo, 0, twoOne, 0, 0, 0, 0, 0));
        // Oil: Jump/Altitude(threeOne), Handling(threeThree), Training(threeTwo)
        out.add(new FeedingMaterial(
                tier, fishPrefix + " Oil", MaterialCategory.OIL,
                "textures/wynn/economy/fishing/oil_" + fishSlug + ".png",
                0, 0, threeOne, 0, threeThree, 0, 0, threeTwo));
        // Meat: Acceleration(twoOne), Energy(twoTwo)
        out.add(new FeedingMaterial(
                tier, fishPrefix + " Meat", MaterialCategory.MEAT,
                "textures/wynn/economy/fishing/meat_" + fishSlug + ".png",
                0, twoOne, 0, twoTwo, 0, 0, 0, 0));
    }

    private static String mineIngotSlug(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return lower.equals("voidstone") ? "void" : lower;
    }

    private static String mineGemSlug(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        if (lower.equals("voidstone")) {
            return "void";
        }
        if (lower.equals("kanderstone")) {
            return "kander";
        }
        return lower;
    }

    private static String farmStringSlug(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        // Wynncraft server resource pack uses string_barley.png for Malt String
        return lower.equals("malt") ? "barley" : lower;
    }

    private static String fishSlug(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        if (lower.equals("icefish")) {
            return "ice";
        }
        if (lower.equals("starfish")) {
            return "star";
        }
        return lower;
    }
}
