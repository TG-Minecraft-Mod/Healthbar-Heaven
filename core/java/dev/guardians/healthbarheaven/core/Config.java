package dev.guardians.healthbarheaven.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;

/** All settings, kept in one small text file. */
public final class Config {
    /** When a health bar is allowed to appear. */
    public enum When {
        ALWAYS("Always"),
        HURT("When hurt"),
        LOOKING("When I look"),
        FIGHT("In a fight");

        public final String label;

        When(String label) {
            this.label = label;
        }
    }

    public static final int MIN_DISTANCE = 8, MAX_DISTANCE = 64;
    public static final int MIN_BARS = 5, MAX_BARS = 60;

    public final Map<Group, Look> looks = new EnumMap<Group, Look>(Group.class);
    public boolean enabled;
    public boolean advanced;
    public When when;
    public int distance;
    public int maxBars;
    public boolean showSelf;
    public boolean showBosses;
    public boolean angryIsHostile;
    public boolean damageNumbers;
    public boolean damageTrail;
    public boolean fadeFar;
    public boolean keepSizeFar;

    private File file;

    public Config() {
        for (Group g : Group.values()) looks.put(g, new Look(g));
        enabled = true;
        resetGeneral();
    }

    public void resetGeneral() {
        when = When.ALWAYS;
        distance = 32;
        maxBars = 30;
        showSelf = false;
        showBosses = false;
        angryIsHostile = true;
        damageNumbers = true;
        damageTrail = true;
        fadeFar = true;
        keepSizeFar = false;
    }

    public Look look(Group g) {
        return looks.get(g);
    }

    public static Config load(File file) {
        Config c = new Config();
        c.file = file;
        if (!file.isFile()) return c;
        Properties p = new Properties();
        try (Reader in = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[Healthbar Heaven] Could not read the settings, using the defaults: " + e);
            return c;
        }
        c.enabled = bool(p, "enabled", c.enabled);
        c.advanced = bool(p, "advanced", c.advanced);
        c.when = pick(p, "when", c.when, When.values());
        c.distance = Math.round(num(p, "distance", c.distance, MIN_DISTANCE, MAX_DISTANCE));
        c.maxBars = Math.round(num(p, "max_bars", c.maxBars, MIN_BARS, MAX_BARS));
        c.showSelf = bool(p, "show_self", c.showSelf);
        c.showBosses = bool(p, "show_bosses", c.showBosses);
        c.angryIsHostile = bool(p, "angry_is_hostile", c.angryIsHostile);
        c.damageNumbers = bool(p, "damage_numbers", c.damageNumbers);
        c.damageTrail = bool(p, "damage_trail", c.damageTrail);
        c.fadeFar = bool(p, "fade_far", c.fadeFar);
        c.keepSizeFar = bool(p, "keep_size_far", c.keepSizeFar);
        for (Look l : c.looks.values()) l.read(p);
        return c;
    }

    public void save() {
        if (file == null) return;
        Properties p = new Properties();
        p.setProperty("enabled", String.valueOf(enabled));
        p.setProperty("advanced", String.valueOf(advanced));
        p.setProperty("when", when.name());
        p.setProperty("distance", String.valueOf(distance));
        p.setProperty("max_bars", String.valueOf(maxBars));
        p.setProperty("show_self", String.valueOf(showSelf));
        p.setProperty("show_bosses", String.valueOf(showBosses));
        p.setProperty("angry_is_hostile", String.valueOf(angryIsHostile));
        p.setProperty("damage_numbers", String.valueOf(damageNumbers));
        p.setProperty("damage_trail", String.valueOf(damageTrail));
        p.setProperty("fade_far", String.valueOf(fadeFar));
        p.setProperty("keep_size_far", String.valueOf(keepSizeFar));
        for (Look l : looks.values()) l.write(p);
        File part = new File(file.getPath() + ".part");
        try {
            File dir = file.getParentFile();
            if (dir != null) Files.createDirectories(dir.toPath());
            // Written beside the real file first, so a crash can never leave half a file.
            try (Writer out = new OutputStreamWriter(new FileOutputStream(part), StandardCharsets.UTF_8)) {
                p.store(out, "Healthbar Heaven");
            }
            try {
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("[Healthbar Heaven] Could not save the settings: " + e);
            try {
                Files.deleteIfExists(part.toPath());
            } catch (IOException ignored) {
                // Keep the original save error.
            }
        }
    }

    static boolean bool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    static float num(Properties p, String key, float def, float min, float max) {
        try {
            float v = Float.parseFloat(p.getProperty(key, "").trim());
            return !Float.isFinite(v) ? def : Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    static <E extends Enum<E>> E pick(Properties p, String key, E def, E[] all) {
        String v = p.getProperty(key, "").trim();
        for (E e : all) {
            if (e.name().equalsIgnoreCase(v)) return e;
        }
        return def;
    }
}
