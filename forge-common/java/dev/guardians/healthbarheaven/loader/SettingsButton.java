package dev.guardians.healthbarheaven.loader;

import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Makes the "Config" button in the mod list of Forge and NeoForge open the settings. That hook was renamed and moved
 * many times, so it is looked up by name; without it the key still opens the settings.
 */
public final class SettingsButton {
    private static final String[] HOLDERS = {"net.neoforged.fml.ModLoadingContext", "net.minecraftforge.fml.ModLoadingContext"};
    private static final String[] SCREENS = {
        "net.neoforged.neoforge.client.gui.IConfigScreenFactory",
        "net.neoforged.neoforge.client.ConfigScreenHandler$ConfigScreenFactory",
        "net.minecraftforge.client.ConfigScreenHandler$ConfigScreenFactory",
        "net.minecraftforge.client.ConfigGuiHandler$ConfigGuiFactory",
        "net.minecraftforge.fmlclient.ConfigGuiHandler$ConfigGuiFactory"
    };

    private SettingsButton() {
    }

    /** @param context what the loader gave the mod, or null to ask the loader for it */
    public static void add(Object context) {
        try {
            if (context == null) context = first(HOLDERS).getMethod("get").invoke(null);
            boolean client = isClient();
            Class<?> type = first(SCREENS);
            if (type == null) old(context, client);
            else if (client) register(context, type, type, screens(type));
        } catch (Throwable e) {
            System.out.println("[Healthbar Heaven] No Config button in the mod list here (" + e + "). The settings key still works.");
        }
    }

    private static boolean isClient() {
        for (String name : new String[]{"net.neoforged.fml.loading.FMLEnvironment", "net.minecraftforge.fml.loading.FMLEnvironment"}) {
            try {
                Class<?> env = Class.forName(name);
                Object dist;
                try {
                    dist = env.getMethod("getDist").invoke(null);
                } catch (NoSuchMethodException old) {
                    dist = env.getField("dist").get(null);
                }
                return "CLIENT".equals(((Enum<?>) dist).name());
            } catch (Throwable next) {
                // Another loader or version.
            }
        }
        return true;
    }

    private static Class<?> first(String[] names) {
        for (String n : names) {
            try {
                return Class.forName(n);
            } catch (Throwable next) {
                // Another version's name.
            }
        }
        return null;
    }

    private static Object open(Object parent) {
        return HealthbarHeaven.bridge().settings(parent);
    }

    private static final BiFunction<Object, Object, Object> TWO = new BiFunction<Object, Object, Object>() {
        @Override
        public Object apply(Object minecraft, Object parent) {
            return open(parent);
        }
    };

    private static Object screens(Class<?> type) throws Exception {
        if (type.isInterface()) {
            return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, new InvocationHandler() {
                @Override
                public Object invoke(Object self, Method m, Object[] args) {
                    if (m.getName().equals("createScreen")) return open(args[args.length - 1]);
                    if (m.getName().equals("equals")) return self == args[0];
                    if (m.getName().equals("hashCode")) return 1;
                    return "Healthbar Heaven settings";
                }
            });
        }
        try {
            return type.getConstructor(BiFunction.class).newInstance(TWO);
        } catch (NoSuchMethodException newer) {
            Constructor<?> c = type.getConstructor(Function.class);
            return c.newInstance(new Function<Object, Object>() {
                @Override
                public Object apply(Object parent) {
                    return open(parent);
                }
            });
        }
    }

    /** Forge 1.16.5 had fixed places instead of classes, and wants to hear that servers do not need the mod. */
    private static void old(Object context, boolean client) throws Exception {
        Class<?> point = Class.forName("net.minecraftforge.fml.ExtensionPoint");
        Field screen = point.getField("CONFIGGUIFACTORY"), server = point.getField("DISPLAYTEST");
        if (client) register(context, point, screen.get(null), TWO);
        Object any = Class.forName("org.apache.commons.lang3.tuple.Pair").getMethod("of", Object.class, Object.class)
            .invoke(null, new Supplier<String>() {
                @Override
                public String get() {
                    return "any";
                }
            }, new java.util.function.BiPredicate<Object, Object>() {
                @Override
                public boolean test(Object theirs, Object network) {
                    return true;
                }
            });
        register(context, point, server.get(null), any);
    }

    private static void register(Object context, Class<?> kind, Object key, final Object value) throws Exception {
        Object[] owners = {context, container(context)};
        for (Object owner : owners) {
            if (owner == null) continue;
            for (Method m : owner.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (!m.getName().equals("registerExtensionPoint") || p.length != 2 || Modifier.isStatic(m.getModifiers()) || !p[0].isInstance(key)) continue;
                m.setAccessible(true);
                m.invoke(owner, key, p[1] == Supplier.class ? new Supplier<Object>() {
                    @Override
                    public Object get() {
                        return value;
                    }
                } : value);
                return;
            }
        }
        throw new NoSuchMethodException("registerExtensionPoint for " + kind.getName());
    }

    private static Object container(Object context) {
        for (String name : new String[]{"getActiveContainer", "getContainer"}) {
            try {
                return context.getClass().getMethod(name).invoke(context);
            } catch (Throwable next) {
                // Not on this version.
            }
        }
        return null;
    }
}