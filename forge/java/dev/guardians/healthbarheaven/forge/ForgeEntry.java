package dev.guardians.healthbarheaven.forge;

import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import dev.guardians.healthbarheaven.loader.SettingsButton;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(HealthbarHeaven.ID)
public final class ForgeEntry {
    /** Forge for 1.20.6 and later hands this over; the newest one has no other way to get it. */
    public ForgeEntry(FMLJavaModLoadingContext context) {
        SettingsButton.add(context);
    }

    public ForgeEntry() {
        SettingsButton.add(null);
    }
}