package dev.guardians.healthbarheaven.fabric;

import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import io.github.prospector.modmenu.api.ConfigScreenFactory;
import io.github.prospector.modmenu.api.ModMenuApi;
import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;

/** Settings button for the first Mod Menu versions. They asked for it in two different ways. */
public final class OldModMenuEntry implements ModMenuApi {
    @Override
    public String getModId() {
        return HealthbarHeaven.ID;
    }

    @Override
    public Function<Screen, ? extends Screen> getConfigScreenFactory() {
        return parent -> (Screen) HealthbarHeaven.bridge().settings(parent);
    }

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> (Screen) HealthbarHeaven.bridge().settings(parent);
    }
}