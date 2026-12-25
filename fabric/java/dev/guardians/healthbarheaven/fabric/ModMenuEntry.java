package dev.guardians.healthbarheaven.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import net.minecraft.client.gui.screens.Screen;

/** Lets Mod Menu, and OneConfig through it, open the settings. */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> (Screen) HealthbarHeaven.bridge().settings(parent);
    }
}