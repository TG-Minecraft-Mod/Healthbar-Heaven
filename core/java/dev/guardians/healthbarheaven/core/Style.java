package dev.guardians.healthbarheaven.core;

/** The ways health can be drawn. {@code top} and {@code bottom} are the drawn extents around the centre. */
public enum Style {
    BAR("Bar", 6, 6),
    SEGMENTS("Segments", 6, 6),
    HEARTS("Hearts", 8, 8),
    ICONS("Mob icons", 8, 8),
    RING("Ring", 15, 15),
    NUMBER("Number", 6, 6),
    DOTS("Dots", 5, 5),
    FRAME("Name frame", 15, 12);

    public final String label;
    public final int top;
    public final int bottom;

    Style(String label, int top, int bottom) {
        this.label = label;
        this.top = top;
        this.bottom = bottom;
    }

    /** Styles that already spell out the health value. */
    public boolean hasNumber() {
        return this == RING || this == NUMBER || this == FRAME;
    }

    public boolean hasName() {
        return this == FRAME;
    }
}
