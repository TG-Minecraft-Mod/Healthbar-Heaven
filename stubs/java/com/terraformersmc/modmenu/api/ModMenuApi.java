package com.terraformersmc.modmenu.api;

/** Only for compiling. Mod Menu brings the real one. */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return null;
    }
}