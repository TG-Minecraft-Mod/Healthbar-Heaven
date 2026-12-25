package dev.guardians.healthbarheaven.fabric;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;

/** Mod Menu changed its package in Minecraft 1.16. This hands out the entry that the installed one can load. */
public final class EntryChooser implements LanguageAdapter {
    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        boolean old = type.getName().startsWith("io.github.prospector.");
        try {
            return type.cast(Class.forName("dev.guardians.healthbarheaven.fabric." + (old ? "OldModMenuEntry" : "ModMenuEntry"))
                .getConstructor().newInstance());
        } catch (ReflectiveOperationException e) {
            throw new LanguageAdapterException(e);
        }
    }
}