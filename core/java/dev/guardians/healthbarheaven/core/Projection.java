package dev.guardians.healthbarheaven.core;

import java.util.Arrays;

/** Turns a place in the world into a place on the screen. */
public final class Projection {
    public double camX, camY, camZ;
    /** Column-major: clip = m * (world - camera). */
    private final double[] m = new double[16];
    private final double[] a = new double[16];
    private final double[] b = new double[16];
    private final double[] c = new double[16];
    private float width, height;
    private double verticalZoom;
    /** Results of the last {@link #project}. */
    public float x, y, depth;

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    /** From the numbers every version before 26.1 has. {@code bob} is column-major, or null when there is none. */
    public void set(double fovDegrees, float yaw, float pitch, float[] bob, float width, float height) {
        double t = 1 / Math.tan(Math.toRadians(fovDegrees) / 2);
        Arrays.fill(a, 0);
        a[0] = t * height / width;
        a[5] = t;
        a[10] = -1;
        a[11] = -1;
        a[14] = -0.1;
        double p = Math.toRadians(pitch), y = Math.toRadians(yaw + 180);
        double cp = Math.cos(p), sp = Math.sin(p), cy = Math.cos(y), sy = Math.sin(y);
        double[] left = a;
        if (bob != null) {
            widen(bob, b);
            mul(a, b, c);
            left = c;
        }
        Arrays.fill(b, 0);
        b[0] = cy;
        b[1] = sp * sy;
        b[2] = -cp * sy;
        b[5] = cp;
        b[6] = sp;
        b[8] = sy;
        b[9] = -sp * cy;
        b[10] = cp * cy;
        b[15] = 1;
        mul(left, b, m);
        finish(width, height);
    }

    /** From ready-made matrices, all column-major. {@code bob} may be null. */
    public void set(float[] proj, float[] bob, float[] view, float width, float height) {
        widen(proj, a);
        double[] left = a;
        if (bob != null) {
            widen(bob, b);
            mul(a, b, c);
            left = c;
        }
        widen(view, b);
        mul(left, b, m);
        finish(width, height);
    }

    private void finish(float width, float height) {
        this.width = width;
        this.height = height;
        // The length of the vertical row is the zoom of the projection.
        verticalZoom = Math.sqrt(m[1] * m[1] + m[5] * m[5] + m[9] * m[9]) * height / 2;
    }

    /** False when the point is behind the camera. */
    public boolean project(double wx, double wy, double wz) {
        double dx = wx - camX, dy = wy - camY, dz = wz - camZ;
        double w = m[3] * dx + m[7] * dy + m[11] * dz + m[15];
        if (w < 0.05) return false;
        double cx = m[0] * dx + m[4] * dy + m[8] * dz + m[12];
        double cy = m[1] * dx + m[5] * dy + m[9] * dz + m[13];
        x = (float) ((cx / w + 1) / 2 * width);
        y = (float) ((1 - cy / w) / 2 * height);
        depth = (float) w;
        return true;
    }

    /** Screen units that one block covers at the last projected depth. */
    public float unitsPerBlock() {
        return (float) (verticalZoom / depth);
    }

    private static void mul(double[] x, double[] y, double[] out) {
        for (int col = 0; col < 4; col++) {
            int c4 = col * 4;
            for (int row = 0; row < 4; row++) {
                out[c4 + row] = x[row] * y[c4] + x[4 + row] * y[c4 + 1] + x[8 + row] * y[c4 + 2] + x[12 + row] * y[c4 + 3];
            }
        }
    }

    private static void widen(float[] f, double[] out) {
        for (int i = 0; i < 16; i++) out[i] = f[i];
    }
}
