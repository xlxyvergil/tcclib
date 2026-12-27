package com.xlxyvergil.tcclib.riftsilver;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RiftSilverEntriesTest {
    @Test void strictWeights() {
        assertEquals(2025, RiftSilverEntries.Weights.parse(JsonParser.parseString("2025")));
        for (String bad : List.of("0", "-1", "1.0", "1e2", "\"2\"", "2147483648", "null")) {
            assertThrows(IllegalArgumentException.class, () -> RiftSilverEntries.Weights.parse(JsonParser.parseString(bad)), bad);
        }
    }
    @Test void weightedBoundaries() {
        List<Integer> ends = List.of(2, 5, 6);
        assertEquals(0, RiftSilverEntries.Weights.index(ends, 0));
        assertEquals(0, RiftSilverEntries.Weights.index(ends, 1));
        assertEquals(1, RiftSilverEntries.Weights.index(ends, 2));
        assertEquals(1, RiftSilverEntries.Weights.index(ends, 4));
        assertEquals(2, RiftSilverEntries.Weights.index(ends, 5));
        assertEquals(-1, RiftSilverEntries.Weights.index(ends, 6));
    }
}
