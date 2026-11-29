package simulation.zone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Random;
import org.junit.jupiter.api.Test;

class LongIntMapTest {

    @Test
    void seComporteCommeUneHashMap() {
        LongIntMap map = new LongIntMap();
        HashMap<Long, Integer> ref = new HashMap<>();
        Random rng = new Random(42);
        for (int i = 0; i < 200_000; i++) {
            // petites coordonnées : beaucoup de collisions, d'ajouts et de retraits sur les mêmes cases
            long k = Cell.of(rng.nextInt(40) - 20, rng.nextInt(40) - 20);
            switch (rng.nextInt(3)) {
                case 0:
                    int v = rng.nextInt(50) + 1;
                    assertEquals(ref.put(k, v) == null, map.put(k, v));
                    break;
                case 1:
                    assertEquals(ref.remove(k) != null, map.remove(k));
                    break;
                default:
                    assertEquals(ref.getOrDefault(k, 0), map.get(k, 0));
                    assertEquals(ref.containsKey(k), map.containsKey(k));
            }
            assertEquals(ref.size(), map.size());
        }
        for (long k : map.keys()) {
            assertEquals(ref.get(k), map.get(k, 0));
        }
    }
}
