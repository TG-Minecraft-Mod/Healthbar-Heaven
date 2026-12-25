package dev.guardians.healthbarheaven.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the part that fits the running Minecraft version and holds the shared state. */
public final class HealthbarHeaven {
    public static final String ID = "healthbar_heaven";
    public static final String KEY_NAME = "Healthbar Heaven settings";
    private static final String PACKAGE = "dev.guardians.healthbarheaven.";

    public static final Overlay OVERLAY = new Overlay();
    private static Config config;
    private static Bridge bridge;
    private static String part;

    private HealthbarHeaven() {
    }

    public static synchronized Config config() {
        if (config == null) config = Config.load(new File(bridge().gameDir(), "config/" + ID + ".properties"));
        return config;
    }

    public static synchronized Bridge bridge() {
        if (bridge == null) {
            String name = PACKAGE + part() + ".Game";
            try {
                bridge = (Bridge) Class.forName(name).getConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Healthbar Heaven could not start " + name, e);
            }
        }
        return bridge;
    }

    /** The package of the part for this Minecraft version, or null when no part fits. */
    public static synchronized String part() {
        if (part == null) {
            List<String[]> parts = parts();
            // The jar for 1.12.2 has only one.
            String version = parts.size() == 1 ? parts.get(0)[1] : minecraftVersion();
            part = choose(parts, version);
            System.out.println("[Healthbar Heaven] Minecraft " + version + " uses part " + part);
        }
        return part;
    }

    /** Lines of "part=first version", oldest first. Written by the build. */
    private static List<String[]> parts() {
        List<String[]> list = new ArrayList<String[]>();
        try (InputStream in = HealthbarHeaven.class.getResourceAsStream("/" + ID + ".parts");
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (line.indexOf('=') > 0) list.add(line.trim().split("="));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Healthbar Heaven's jar is damaged", e);
        }
        return list;
    }

    static String choose(List<String[]> parts, String version) {
        String best = null;
        for (String[] p : parts) {
            if (best == null || compare(version, p[1]) >= 0) best = p[0];
        }
        return best;
    }

    static int compare(String a, String b) {
        int[] x = numbers(a), y = numbers(b);
        for (int i = 0; i < 3; i++) {
            if (x[i] != y[i]) return x[i] < y[i] ? -1 : 1;
        }
        return 0;
    }

    private static int[] numbers(String v) {
        int[] n = new int[3];
        Matcher m = Pattern.compile("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?").matcher(v);
        if (m.find()) {
            for (int i = 0; i < 3; i++) n[i] = m.group(i + 1) == null ? 0 : Integer.parseInt(m.group(i + 1));
        }
        return n;
    }

    // ---------------------------------------------------------------- which Minecraft is this?

    private static String minecraftVersion() {
        String v = fabric();
        if (v == null) v = forge("net.neoforged.fml.loading.FMLLoader");
        if (v == null) v = forge("net.minecraftforge.fml.loading.FMLLoader");
        if (v == null) v = versionJson();
        if (v == null) throw new IllegalStateException("Healthbar Heaven could not find the Minecraft version");
        return v;
    }

    private static String fabric() {
        try {
            Class<?> type = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object loader = type.getMethod("getInstance").invoke(null);
            Object mc = ((java.util.Optional<?>) type.getMethod("getModContainer", String.class).invoke(loader, "minecraft")).get();
            Object meta = Class.forName("net.fabricmc.loader.api.ModContainer").getMethod("getMetadata").invoke(mc);
            Object version = Class.forName("net.fabricmc.loader.api.metadata.ModMetadata").getMethod("getVersion").invoke(meta);
            return (String) Class.forName("net.fabricmc.loader.api.Version").getMethod("getFriendlyString").invoke(version);
        } catch (Throwable notFabric) {
            return null;
        }
    }

    /** The place changed several times, so every known one is tried. */
    private static String forge(String loaderClass) {
        Class<?> loader;
        try {
            loader = Class.forName(loaderClass);
        } catch (Throwable notThere) {
            return null;
        }
        Object holder = null;
        try {
            holder = loader.getMethod("getCurrent").invoke(null);
        } catch (Throwable older) {
            // Only new NeoForge has one.
        }
        for (String name : new String[]{"getVersionInfo", "versionInfo"}) {
            try {
                Object info = loader.getMethod(name).invoke(holder);
                return (String) info.getClass().getMethod("mcVersion").invoke(info);
            } catch (Throwable next) {
                // Try the next place.
            }
        }
        try {
            java.lang.reflect.Field f = loader.getDeclaredField("mcVersion");
            f.setAccessible(true);
            return (String) f.get(null);
        } catch (Throwable next) {
            return null;
        }
    }

    private static String versionJson() {
        for (ClassLoader cl : new ClassLoader[]{Thread.currentThread().getContextClassLoader(), HealthbarHeaven.class.getClassLoader()}) {
            if (cl == null) continue;
            try (InputStream in = cl.getResourceAsStream("version.json");
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder s = new StringBuilder();
                for (String line; (line = r.readLine()) != null; ) s.append(line);
                Matcher m = Pattern.compile("\"(?:id|name)\"\\s*:\\s*\"(\\d+\\.[\\d.]+)").matcher(s);
                if (m.find()) return m.group(1);
            } catch (Throwable next) {
                // Try the next class loader.
            }
        }
        return null;
    }
}