package com.terraformersmc.modmenu.api;

import net.minecraft.client.gui.screens.Screen;

/** Only for compiling. Mod Menu brings the real one. */
public interface ConfigScreenFactory<S extends Screen> {
    S create(Screen parent);
}