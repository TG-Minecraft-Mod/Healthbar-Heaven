package dev.guardians.healthbarheaven.core;

/** Turns a place in the world into a place on the screen. */
public final class Projection {
    public double camX, camY, camZ;
    /** Column-major: clip = m * (world - camera). */
    private final double[] m = new double[16];
    private float width, height;
    /** Results of the last {@link #project}. */
    public float x, y, depth;

    /** From the numbers every version before 26.1 has. {@code bob} is column-major, or null when there is none. */
    public void set(double fovDegrees, float yaw, float pitch, float[] bob, float width, float height) {
        double t = 1 / Math.tan(Math.toRadians(fovDegrees) / 2);
        double[] proj = new double[16];
        proj[0] = t * height / width;
        proj[5] = t;
        proj[10] = -1;
        proj[11] = -1;
        proj[14] = -0.1;
        double p = Math.toRadians(pitch), y = Math.toRadians(yaw + 180);
        double cp = Math.cos(p), sp = Math.sin(p), cy = Math.cos(y), sy = Math.sin(y);
        double[] view = {
            cy, sp * sy, -cp * sy, 0,
            0, cp, sp, 0,
            sy, -sp * cy, cp * cy, 0,
            0, 0, 0, 1
        };
        double[] a = proj;
        if (bob != null) a = mul(proj, bob);
        System.arraycopy(mul(a, view), 0, m, 0, 16);
        this.width = width;
        this.height = height;
    }

    /** From ready-made matrices, all column-major. {@code bob} may be null. */
    public void set(float[] proj, float[] bob, float[] view, float width, float height) {
        double[] a = widen(proj);
        if (bob != null) a = mul(a, bob);
        System.arraycopy(mul(a, view), 0, m, 0, 16);
        this.width = width;
        this.height = height;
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
        // The length of the vertical row is the zoom of the projection.
        double zoom = Math.sqrt(m[1] * m[1] + m[5] * m[5] + m[9] * m[9]);
        return (float) (zoom * height / 2 / depth);
    }

    private static double[] mul(double[] a, float[] b) {
        return mul(a, widen(b));
    }

    private static double[] mul(double[] a, double[] b) {
        double[] r = new double[16];
        for (int c = 0; c < 4; c++) {
            for (int i = 0; i < 4; i++) {
                double s = 0;
                for (int k = 0; k < 4; k++) s += a[k * 4 + i] * b[c * 4 + k];
                r[c * 4 + i] = s;
            }
        }
        return r;
    }

    private static double[] widen(float[] f) {
        double[] d = new double[16];
        for (int i = 0; i < 16; i++) d[i] = f[i];
        return d;
    }
}
