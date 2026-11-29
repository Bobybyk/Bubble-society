package simulation.zone;

import java.util.Arrays;

/**
 * Table de hachage de long vers int, sans objets intermédiaires : une {@code HashMap<Long, Integer>}
 * crée un {@code Long} à chaque consultation, et les collisions des boules avec les murs en font des
 * centaines de milliers par seconde. Adressage ouvert, sondage linéaire, suppression par décalage.
 */
final class LongIntMap {

    private long[] keys;
    private int[] values;
    private boolean[] used;
    private int size;
    private int mask;

    LongIntMap() {
        allocate(64);
    }

    private void allocate(int capacity) {
        keys = new long[capacity];
        values = new int[capacity];
        used = new boolean[capacity];
        mask = capacity - 1;
    }

    private static int hash(long k) {
        long h = k * 0x9E3779B97F4A7C15L;
        return (int) (h ^ (h >>> 32));
    }

    private int slot(long k) {
        int i = hash(k) & mask;
        while (used[i] && keys[i] != k) {
            i = (i + 1) & mask;
        }
        return i;
    }

    boolean containsKey(long k) {
        return used[slot(k)];
    }

    /** @return la valeur, ou {@code missing} si la clé est absente. */
    int get(long k, int missing) {
        int i = slot(k);
        return used[i] ? values[i] : missing;
    }

    /** @return true si la clé était absente. */
    boolean put(long k, int v) {
        int i = slot(k);
        if (used[i]) {
            values[i] = v;
            return false;
        }
        used[i] = true;
        keys[i] = k;
        values[i] = v;
        if (++size * 2 > keys.length) {
            grow();
        }
        return true;
    }

    /** @return true si la clé était présente. */
    boolean remove(long k) {
        int i = slot(k);
        if (!used[i]) {
            return false;
        }
        used[i] = false;
        size--;
        // recolle les clés suivantes de la même grappe pour que les recherches les trouvent encore
        int j = i;
        while (true) {
            j = (j + 1) & mask;
            if (!used[j]) {
                return true;
            }
            int home = hash(keys[j]) & mask;
            boolean between = i <= j ? (i < home && home <= j) : (i < home || home <= j);
            if (!between) {
                keys[i] = keys[j];
                values[i] = values[j];
                used[i] = true;
                used[j] = false;
                i = j;
            }
        }
    }

    int size() {
        return size;
    }

    /** Clés présentes, dans l'ordre de la table. */
    long[] keys() {
        long[] out = new long[size];
        int n = 0;
        for (int i = 0; i < keys.length; i++) {
            if (used[i]) {
                out[n++] = keys[i];
            }
        }
        return out;
    }

    private void grow() {
        long[] oldKeys = keys;
        int[] oldValues = values;
        boolean[] oldUsed = used;
        allocate(oldKeys.length * 2);
        size = 0;
        for (int i = 0; i < oldKeys.length; i++) {
            if (oldUsed[i]) {
                put(oldKeys[i], oldValues[i]);
            }
        }
    }

    @Override
    public String toString() {
        return Arrays.toString(keys());
    }
}
