package org.cryptofyre.essentialUtils.features.chunkloader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChunkKeyTest {

    @Test
    void roundTripsStandardAndNegativeCoordinates() {
        ChunkLoaderFeature.ChunkKey key = new ChunkLoaderFeature.ChunkKey("world", -12, 34);
        assertEquals("world:-12:34", key.toString());
        assertEquals(key, ChunkLoaderFeature.ChunkKey.fromString(key.toString()));
    }

    @Test
    void supportsWorldNamesContainingColons() {
        ChunkLoaderFeature.ChunkKey key = new ChunkLoaderFeature.ChunkKey("minecraft:overworld", 0, -5);
        assertEquals(key, ChunkLoaderFeature.ChunkKey.fromString(key.toString()));
    }

    @Test
    void rejectsMalformedStrings() {
        assertNull(ChunkLoaderFeature.ChunkKey.fromString(null));
        assertNull(ChunkLoaderFeature.ChunkKey.fromString(""));
        assertNull(ChunkLoaderFeature.ChunkKey.fromString("world:1"));
        assertNull(ChunkLoaderFeature.ChunkKey.fromString(":1:2"));
        assertNull(ChunkLoaderFeature.ChunkKey.fromString("world:abc:2"));
        assertNull(ChunkLoaderFeature.ChunkKey.fromString("world:1:xyz"));
    }
}
