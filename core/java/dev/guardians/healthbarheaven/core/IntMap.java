package dev.guardians.healthbarheaven.core;

import java.util.Arrays;

/** Compact primitive int-to-object map with zero boxing and allocation-free pruning. */
final class IntMap<V> {
    interface Check<V> {
        boolean remove(V value);
    }

    private int[] keys = new int[32];
    private Object[] vals = new Object[32];
    private boolean hasZero;
    private V zeroVal;
    private int size;

    int size() {
        return size + (hasZero ? 1 : 0);
    }

    boolean isEmpty() {
        return size == 0 && !hasZero;
    }

    @SuppressWarnings("unchecked")
    V get(int key) {
        if (key == 0) return hasZero ? zeroVal : null;
        int[] k = keys;
        int mask = k.length - 1;
        int i = mix(key) & mask;
        while (true) {
            int cur = k[i];
            if (cur == key) return (V) vals[i];
            if (cur == 0) return null;
            i = (i + 1) & mask;
        }
    }

    void put(int key, V value) {
        if (key == 0) {
            hasZero = true;
            zeroVal = value;
            return;
        }
        if ((size + 1) * 2 > keys.length) grow();
        int[] k = keys;
        int mask = k.length - 1;
        int i = mix(key) & mask;
        while (true) {
            int cur = k[i];
            if (cur == 0) {
                k[i] = key;
                vals[i] = value;
                size++;
                return;
            }
            if (cur == key) {
                vals[i] = value;
                return;
            }
            i = (i + 1) & mask;
        }
    }

    @SuppressWarnings("unchecked")
    void removeIf(Check<V> check) {
        if (hasZero && check.remove(zeroVal)) {
            hasZero = false;
            zeroVal = null;
        }
        int i = 0;
        while (i < keys.length) {
            if (keys[i] != 0 && check.remove((V) vals[i])) {
                removeSlot(i);
                continue;
            }
            i++;
        }
    }

    private void removeSlot(int slot) {
        int[] k = keys;
        Object[] v = vals;
        int mask = k.length - 1;
        int hole = slot;
        int next = (hole + 1) & mask;
        while (k[next] != 0) {
            int ideal = mix(k[next]) & mask;
            if (((next - ideal) & mask) >= ((next - hole) & mask)) {
                k[hole] = k[next];
                v[hole] = v[next];
                hole = next;
            }
            next = (next + 1) & mask;
        }
        k[hole] = 0;
        v[hole] = null;
        size--;
    }

    void clear() {
        if (size > 0) {
            Arrays.fill(keys, 0);
            Arrays.fill(vals, null);
            size = 0;
        }
        hasZero = false;
        zeroVal = null;
    }

    private void grow() {
        int[] oldK = keys;
        Object[] oldV = vals;
        int cap = oldK.length * 2;
        int[] newK = new int[cap];
        Object[] newV = new Object[cap];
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
