package dev.guardians.healthbarheaven.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import net.minecraft.client.gui.screens.Screen;

/** Settings button for Mod Menu on Minecraft 1.16 and newer. */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> (Screen) HealthbarHeaven.bridge().settings(parent);
    }
}