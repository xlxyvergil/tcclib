package com.xlxyvergil.xlvlib.sets;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.io.Reader;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * One immutable card -> explicitly allowed sources table. No item registry lookup.
 *
 * <p>Strict format: every member declares {@code card}, {@code mod} (its owning mod id, equal to the
 * card namespace) and a non-empty {@code slots} array. At datapack load time {@link #resolve} drops
 * members whose owning mod is not loaded and rejects members of loaded mods that reference an
 * unregistered source slot.</p>
 */
public final class SetDefinition {
    public record Member(ResourceLocation card, String modId, Set<ResourceLocation> slots) {
        public Member {
            slots = Set.copyOf(slots);
        }
    }

    private final Map<ResourceLocation, Member> members;
    private final String translationKey;

    private SetDefinition(Map<ResourceLocation, Member> members, String translationKey) {
        this.members = Map.copyOf(members);
        this.translationKey = translationKey;
    }

    // Stream rather than constructing a JsonObject: duplicate object keys must not disappear.
    public static SetDefinition parse(Reader reader) throws IOException {
        JsonReader in = new JsonReader(reader);
        in.beginObject();
        Map<ResourceLocation, Member> members = new HashMap<>();
        boolean sawMembers = false;
        String translationKey = null;
        while (in.hasNext()) {
            String field = in.nextName();
            if (field.equals("members") && !sawMembers) {
                sawMembers = true;
                in.beginArray();
                while (in.hasNext()) {
                    in.beginObject();
                    ResourceLocation card = null;
                    String modId = null;
                    Set<ResourceLocation> slots = null;
                    while (in.hasNext()) {
                        String key = in.nextName();
                        if (key.equals("card") && card == null) card = id(in);
                        else if (key.equals("mod") && modId == null) modId = modId(in);
                        else if (key.equals("slots") && slots == null) {
                            slots = new HashSet<>();
                            in.beginArray();
                            while (in.hasNext()) {
                                ResourceLocation slot = id(in);
                                if (!slots.add(slot)) throw new IOException("Duplicate slot " + slot);
                            }
                            in.endArray();
                            if (slots.isEmpty()) throw new IOException("Empty slots at " + in.getPath());
                        } else throw new IOException("Unexpected or duplicate field " + in.getPath());
                    }
                    if (card == null || modId == null || slots == null) throw new IOException("Missing card, mod or slots at " + in.getPath());
                    if (!card.getNamespace().equals(modId)) throw new IOException("Mod " + modId + " does not own card " + card);
                    if (members.putIfAbsent(card, new Member(card, modId, slots)) != null) throw new IOException("Duplicate card " + card);
                    in.endObject();
                }
                in.endArray();
                if (members.isEmpty()) throw new IOException("Empty members");
            } else if (field.equals("translationKey") && translationKey == null) {
                if (in.peek() != JsonToken.STRING) throw new IOException("Expected translationKey string at " + in.getPath());
                translationKey = in.nextString();
                if (translationKey.isBlank()) throw new IOException("Empty translationKey at " + in.getPath());
            } else {
                throw new IOException("Unexpected or duplicate field " + in.getPath());
            }
        }
        if (!sawMembers) throw new IOException("Expected members");
        in.endObject();
        if (in.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing data");
        return new SetDefinition(members, translationKey);
    }

    private static String modId(JsonReader in) throws IOException {
        if (in.peek() != JsonToken.STRING) throw new IOException("Expected mod id string at " + in.getPath());
        String value = in.nextString();
        if (!value.matches("[a-z][a-z0-9_.-]{1,63}")) throw new IOException("Invalid mod id " + value);
        return value;
    }

    private static ResourceLocation id(JsonReader in) throws IOException {
        if (in.peek() != JsonToken.STRING) throw new IOException("Expected string at " + in.getPath());
        String value = in.nextString();
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null || id.getPath().isEmpty() || !id.toString().equals(value)) throw new IOException("Invalid full ID " + value);
        return id;
    }

    /**
     * Filter members for the current runtime: members of mods that are not loaded are dropped entirely;
     * members of loaded mods must reference only registered source slots, otherwise the set is rejected.
     */
    public SetDefinition resolve(Predicate<String> modLoaded, Predicate<ResourceLocation> sourceRegistered) throws IOException {
        Map<ResourceLocation, Member> active = new HashMap<>();
        for (Member member : members.values()) {
            if (!modLoaded.test(member.modId())) continue;
            Set<ResourceLocation> activeSlots = new HashSet<>();
            for (ResourceLocation slot : member.slots()) {
                // A slot whose owning mod is not installed is simply unavailable (for example an optional Curios bridge).
                if (!modLoaded.test(slot.getNamespace())) continue;
                if (!sourceRegistered.test(slot)) {
                    throw new IOException("Unregistered set source " + slot + " for " + member.card());
                }
                activeSlots.add(slot);
            }
            if (!activeSlots.isEmpty()) active.put(member.card(), new Member(member.card(), member.modId(), activeSlots));
        }
        return new SetDefinition(active, this.translationKey);
    }

    /** Number of members available in this resolved definition. */
    public int memberCount() {
        return members.size();
    }

    /** Resolved members of this definition (card id -> allowed source slots). */
    public Collection<Member> members() {
        return members.values();
    }

    /** Optional display name translation key declared in the set JSON; may be {@code null}. */
    public String translationKey() {
        return translationKey;
    }

    public SetEffects.Result count(Function<ResourceLocation, Set<ResourceLocation>> source) {
        Set<ResourceLocation> active = new HashSet<>();
        for (Member member : members.values()) {
            for (ResourceLocation slot : member.slots()) {
                if (source.apply(slot).contains(member.card())) {
                    active.add(member.card());
                    break;
                }
            }
        }
        return new SetEffects.Result(active, members.size());
    }
}
