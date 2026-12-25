package io.github.prospector.modmenu.api;

import net.minecraft.client.gui.screens.Screen;

/** Only for compiling. Old Mod Menu (Minecraft 1.14 to 1.16) brings the real one. */
public interface ConfigScreenFactory<S extends Screen> {
    S create(Screen parent);
}