package com.xlxyvergil.tcclib.riven;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class RivenPoolTest {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("test", "pistol");

    @Test void resultIsMandatory() {
        RivenPool.Result result = new RivenPool.Result(ResourceLocation.tryParse("test:riven"),
                ResourceLocation.tryParse("test:riven_pistol"));
        assertSame(result, new RivenPool(ID, Map.of(), List.of(), result).result());
        assertEquals(1, RivenPool.class.getConstructors().length);
        assertEquals(4, RivenPool.class.getConstructors()[0].getParameterCount());
    }

    @Test void invalidVariantTypeIsRejected() {
        String json = "{\"result\":{\"item\":\"test:riven\",\"variant\":\"test:not_riven\"},\"affixes\":[]}";
        assertThrows(RuntimeException.class, () -> RivenPoolManager.parse(ID, JsonParser.parseString(json).getAsJsonObject()));
    }

    @Test void missingOrNullResultIsRejected() {
        for (String json : List.of("{}", "{\"result\":null}", "{\"result\":{}}")) {
            assertThrows(RuntimeException.class, () -> RivenPoolManager.parse(ID, JsonParser.parseString(json).getAsJsonObject()));
        }
    }

    @Test void mismatchedResultNamespacesAreRejectedBeforeRegistryLookup() {
        String json = "{\"result\":{\"item\":\"test:riven\",\"variant\":\"other:riven_pistol\"},\"affixes\":[]}";
        var failure = assertThrows(IllegalArgumentException.class,
                () -> RivenPoolManager.parse(ID, JsonParser.parseString(json).getAsJsonObject()));
        assertTrue(failure.getMessage().contains("invalid result"));
    }
}
