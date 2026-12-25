package dev.guardians.healthbarheaven.core;

import java.io.File;

/** What the shared code asks from the part that is built for one Minecraft version. */
public interface Bridge {
    File gameDir();

    /** A new settings screen that returns to {@code parent}, which may be null. */
    Object settings(Object parent);
}