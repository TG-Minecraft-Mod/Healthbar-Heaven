package dev.guardians.healthbarheaven.core;

/** Who a health bar belongs to. Each group has its own look. */
public enum Group {
    PASSIVE("Passive", "Pig", 10, 0x4FC95A, Style.HEARTS),
    NEUTRAL("Neutral", "Wolf", 8, 0xF2B632, Style.SEGMENTS),
    HOSTILE("Hostile", "Zombie", 20, 0xE8433F, Style.BAR),
    PLAYER("Players", "Player", 20, 0x45A6F5, Style.FRAME);

    public final String label;
    public final String sampleName;
    public final int sampleHealth;
    public final int defaultColor;
    public final Style defaultStyle;

    Group(String label, String sampleName, int sampleHealth, int defaultColor, Style defaultStyle) {
        this.label = label;
        this.sampleName = sampleName;
        this.sampleHealth = sampleHealth;
        this.defaultColor = defaultColor;
        this.defaultStyle = defaultStyle;
    }

    /** Mobs that only fight back. Matched on the id so it works on versions that lack a shared type for them. */
    private static final String[] NEUTRAL_IDS = {
        "wolf", "bee", "polar_bear", "enderman", "zombie_pigman", "zombified_piglin", "piglin", "iron_golem", "villager_golem",
        "llama", "trader_llama", "dolphin", "panda", "goat", "pufferfish"
    };

    public static boolean isNeutralId(String id) {
        String path = id.substring(Math.max(id.lastIndexOf('.'), id.lastIndexOf(':')) + 1);
        for (String n : NEUTRAL_IDS) {
            if (n.equals(path)) return true;
        }
        return false;
    }
}
