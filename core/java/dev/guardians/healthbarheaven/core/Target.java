package dev.guardians.healthbarheaven.core;

/** One mob or player this frame, without any Minecraft types. */
public final class Target {
    public int id;
    public Group group;
    public String name;
    public float health, max, absorb;
    /** Middle of the top of the head. */
    public double x, y, z;
    public boolean hasNameTag;
    public boolean looking;
    public boolean hurt;
    /** False when a block is in the way. */
    public boolean inSight;
}
