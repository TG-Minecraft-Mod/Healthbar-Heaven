package dev.guardians.healthbarheaven.v1122;

import dev.guardians.healthbarheaven.core.Canvas;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;

final class GuiCanvas implements Canvas {
    private final FontRenderer font;

    GuiCanvas(FontRenderer font) {
        this.font = font;
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int argb) {
        if (argb >>> 24 != 0) Gui.drawRect(x1, y1, x2, y2, argb);
    }

    @Override
    public void text(String text, int x, int y, int argb, boolean shadow) {
        GlStateManager.enableBlend();
        font.drawString(text, x, y, argb, shadow);
    }

    @Override
    public int textWidth(String text) {
        return font.getStringWidth(text);
    }

    @Override
    public void push() {
        GlStateManager.pushMatrix();
    }

    @Override
    public void pop() {
        GlStateManager.popMatrix();
    }

    @Override
    public void translate(float x, float y) {
        GlStateManager.translate(x, y, 0);
    }

    @Override
    public void scale(float f) {
        GlStateManager.scale(f, f, 1);
    }

    /** Puts everything behind the hotbar and chat. */
    void behind() {
        push();
        GlStateManager.translate(0, 0, -500);
    }

    void done() {
        pop();
        GlStateManager.enableBlend();
        GlStateManager.color(1, 1, 1, 1);
    }
}