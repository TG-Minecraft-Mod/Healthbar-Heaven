package dev.guardians.healthbarheaven.core;

import java.util.Properties;

/** How the health bars of one {@link Group} look. */
public final class Look {
    public static final float MIN_HEIGHT = 0f, MAX_HEIGHT = 1.5f;
    public static final float MIN_SIZE = 0.5f, MAX_SIZE = 1.7f;
    public static final float MIN_WIDTH = 0.6f, MAX_WIDTH = 1.6f;
    public static final float MIN_OPACITY = 0.2f;

    public final Group group;
    public boolean shown;
    public Style style;
    public int color;
    public boolean colorByHealth;
    public float height;
    public float size;
    public float width;
    public float opacity;
    public float backOpacity;
    public boolean showName;
    public boolean showNumber;

    public Look(Group group) {
        this.group = group;
        reset();
    }

    public void reset() {
        shown = true;
        style = group.defaultStyle;
        color = group.defaultColor;
        colorByHealth = false;
        height = 0.4f;
        size = 1f;
        width = 1f;
        opacity = 1f;
        backOpacity = 0.85f;
        showName = false;
        showNumber = false;
    }

    /** Copies everything except the colour, so the groups stay easy to tell apart. */
    public void copyShapeFrom(Look o) {
        style = o.style;
        colorByHealth = o.colorByHealth;
        height = o.height;
        size = o.size;
        width = o.width;
        opacity = o.opacity;
        backOpacity = o.backOpacity;
        showName = o.showName;
        showNumber = o.showNumber;
    }

    public int colorAt(float fraction) {
        if (!colorByHealth) return color;
        return fraction > 0.6f ? 0x4FC95A : fraction > 0.3f ? 0xF2B632 : 0xE8433F;
    }

    void write(Properties p) {
        String k = group.name().toLowerCase(java.util.Locale.ROOT) + ".";
        p.setProperty(k + "shown", String.valueOf(shown));
        p.setProperty(k + "style", style.name());
        p.setProperty(k + "color", String.format(java.util.Locale.ROOT, "%06X", color & 0xFFFFFF));
        p.setProperty(k + "color_by_health", String.valueOf(colorByHealth));
        p.setProperty(k + "height", String.valueOf(height));
        p.setProperty(k + "size", String.valueOf(size));
        p.setProperty(k + "width", String.valueOf(width));
        p.setProperty(k + "opacity", String.valueOf(opacity));
        p.setProperty(k + "back_opacity", String.valueOf(backOpacity));
        p.setProperty(k + "show_name", String.valueOf(showName));
        p.setProperty(k + "show_number", String.valueOf(showNumber));
    }

    void read(Properties p) {
        String k = group.name().toLowerCase(java.util.Locale.ROOT) + ".";
        shown = Config.bool(p, k + "shown", shown);
        style = Config.pick(p, k + "style", style, Style.values());
        try {
            color = Integer.parseInt(p.getProperty(k + "color", "").trim(), 16) & 0xFFFFFF;
        } catch (NumberFormatException keepDefault) {
            // A missing or broken value keeps the default colour.
        }
        colorByHealth = Config.bool(p, k + "color_by_health", colorByHealth);
        height = Config.num(p, k + "height", height, MIN_HEIGHT, MAX_HEIGHT);
        size = Config.num(p, k + "size", size, MIN_SIZE, MAX_SIZE);
        width = Config.num(p, k + "width", width, MIN_WIDTH, MAX_WIDTH);
        opacity = Config.num(p, k + "opacity", opacity, MIN_OPACITY, 1f);
        backOpacity = Config.num(p, k + "back_opacity", backOpacity, 0f, 1f);
        showName = Config.bool(p, k + "show_name", showName);
        showNumber = Config.bool(p, k + "show_number", showNumber);
    }
}
