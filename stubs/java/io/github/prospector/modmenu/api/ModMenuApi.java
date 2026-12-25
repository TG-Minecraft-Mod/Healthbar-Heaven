package io.github.prospector.modmenu.api;

import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;

/** Only for compiling. Old Mod Menu (Minecraft 1.14 to 1.16) brings the real one. */
public interface ModMenuApi {
    String getModId();

    default Function<Screen, ? extends Screen> getConfigScreenFactory() {
        return null;
    }

    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return null;
    }
}