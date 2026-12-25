package dev.guardians.healthbarheaven.core;

import java.util.Arrays;

/** Compact primitive int-to-boolean map with zero boxing: 0 = absent, 1 = false, 2 = true. */
public final class IntFlags {
    public static final byte ABSENT = 0, FALSE = 1, TRUE = 2;

    private int[] keys = new int[32];
    private byte[] vals = new byte[32];
    private byte zeroVal;
    private int size;

    public byte get(int key) {
        if (key == 0) return zeroVal;
        int[] k = keys;
        int mask = k.length - 1;
        int i = mix(key) & mask;
        while (true) {
            int cur = k[i];
            if (cur == key) return vals[i];
            if (cur == 0) return ABSENT;
            i = (i + 1) & mask;
        }
    }

    public void put(int key, boolean value) {
        byte v = value ? TRUE : FALSE;
        if (key == 0) {
            zeroVal = v;
            return;
        }
        if ((size + 1) * 2 > keys.length) grow();
        putInternal(keys, vals, key, v);
    }

    public void clear() {
        if (size > 0) {
            Arrays.fill(keys, 0);
            size = 0;
        }
        zeroVal = ABSENT;
    }

    private void putInternal(int[] k, byte[] vs, int key, byte v) {
        int mask = k.length - 1;
        int i = mix(key) & mask;
        while (true) {
            int cur = k[i];
            if (cur == 0) {
                k[i] = key;
                vs[i] = v;
                size++;
                return;
            }
            if (cur == key) {
                vs[i] = v;
                return;
            }
            i = (i + 1) & mask;
        }
    }

    private void grow() {
        int[] oldK = keys;
        byte[] oldV = vals;
        int cap = oldK.length * 2;
        int[] newK = new int[cap];
        byte[] newV = new byte[cap];
        int mask = cap - 1;
        for (int i = 0; i < oldK.length; i++) {
            int key = oldK[i];
            if (key == 0) continue;
            int slot = mix(key) & mask;
            while (newK[slot] != 0) slot = (slot + 1) & mask;
            newK[slot] = key;
            newV[slot] = oldV[i];
        }
        keys = newK;
        vals = newV;
    }

    private static int mix(int x) {
        x ^= x >>> 16;
        x *= 0x7feb352d;
        x ^= x >>> 15;
        return x;
    }
}
