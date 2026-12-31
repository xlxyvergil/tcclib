package com.xlxyvergil.xlvlib.sets;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.io.Reader;
import java.util.*;
import java.util.function.Function;

/** One immutable card -> explicitly allowed sources table. No item registry lookup. */
public final class SetDefinition {
    private final Map<ResourceLocation, Set<ResourceLocation>> members;

    private SetDefinition(Map<ResourceLocation, Set<ResourceLocation>> members) {
        this.members = Map.copyOf(members);
    }

    // Stream rather than constructing a JsonObject: duplicate object keys must not disappear.
    public static SetDefinition parse(Reader reader) throws IOException {
        JsonReader in = new JsonReader(reader);
        in.beginObject();
        if (!in.hasNext() || !"members".equals(in.nextName())) throw new IOException("Expected members");
        in.beginArray();
        Map<ResourceLocation, Set<ResourceLocation>> members = new HashMap<>();
        while (in.hasNext()) {
            in.beginObject();
            ResourceLocation card = null;
            Set<ResourceLocation> slots = new HashSet<>();
            while (in.hasNext()) {
                String key = in.nextName();
                if (key.equals("card") && card == null) card = id(in);
                else if (key.equals("slots") && slots.isEmpty()) {
                    in.beginArray();
                    while (in.hasNext()) {
                        ResourceLocation slot = id(in);
                        if (!slots.add(slot)) throw new IOException("Duplicate slot " + slot);
                    }
                    in.endArray();
                    if (slots.isEmpty()) throw new IOException("Empty slots at " + in.getPath());
                } else throw new IOException("Unexpected or duplicate field " + in.getPath());
            }
            if (card == null || slots.isEmpty()) throw new IOException("Missing card or slots at " + in.getPath());
            if (members.putIfAbsent(card, Set.copyOf(slots)) != null) throw new IOException("Duplicate card " + card);
            in.endObject();
        }
        in.endArray();
        if (members.isEmpty()) throw new IOException("Empty members");
        if (in.hasNext()) throw new IOException("Unexpected or duplicate field " + in.nextName());
        in.endObject();
        if (in.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing data");
        return new SetDefinition(members);
    }

    private static ResourceLocation id(JsonReader in) throws IOException {
        if (in.peek() != JsonToken.STRING) throw new IOException("Expected string at " + in.getPath());
        String value = in.nextString();
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null || id.getPath().isEmpty() || !id.toString().equals(value)) throw new IOException("Invalid full ID " + value);
        return id;
    }

    public SetEffects.Result count(Function<ResourceLocation, Set<ResourceLocation>> source) {
        Set<ResourceLocation> active = new HashSet<>();
        members.forEach((card, slots) -> {
            for (ResourceLocation slot : slots) {
                if (source.apply(slot).contains(card)) {
                    active.add(card);
                    break;
                }
            }
        });
        return new SetEffects.Result(active, members.size());
    }
}
