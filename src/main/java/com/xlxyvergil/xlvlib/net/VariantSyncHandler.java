package com.xlxyvergil.xlvlib.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvlib.riftsilver.RiftSilverEntries;
import com.xlxyvergil.xlvlib.riftsilver.RiftSilverSynced;
import com.xlxyvergil.xlvlib.riven.RivenData;
import com.xlxyvergil.xlvlib.riven.RivenDisplaySnapshot;
import com.xlxyvergil.xlvlib.riven.RivenTypeDefinition;
import com.xlxyvergil.xlvlib.riven.RivenTypeManager;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotSync;
import com.xlxyvergil.xlvlib.weapon.WeaponTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Builds and delivers one bounded generation on login and datapack reload. */
public final class VariantSyncHandler {
    private static final String SLOTS = "$slots";
    private static final String RIVEN = "$riven_types";
    private static final String WEIGHTS = "$riven_weights";
    private static final String SILVER = "$silver";
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static long received = -1;
    private static boolean remoteApplied;
    private VariantSyncHandler() { }

    /** Only remote snapshots own the shared definition tables; integrated server data must survive logout. */
    public static void clearClientSession() {
        if (remoteApplied) {
            WeaponTypes.applySnapshot(Map.of());
            ItemVariantDatapackSource.clearAll();
            RivenTypeManager.applySnapshot(Map.of());
        }
        RivenDisplaySnapshot.clear();
        RiftSilverSynced.apply(List.of());
        remoteApplied = false;
        received = -1;
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        VariantGeneration generation = snapshot(SEQUENCE.incrementAndGet());
        ItemVariantSyncS2CPacket packet = new ItemVariantSyncS2CPacket(generation);
        ServerPlayer player = event.getPlayer();
        if (player != null) {
            LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        } else {
            for (ServerPlayer online : event.getPlayerList().getPlayers()) {
                LibNet.CHANNEL.send(PacketDistributor.PLAYER.with(() -> online), packet);
            }
        }
    }

    private static VariantGeneration snapshot(long sequence) {
        Map<String, Map<ResourceLocation, String>> tables = new LinkedHashMap<>();
        tables.put(WeaponTypes.DIRECTORY, WeaponTypes.rawSnapshot());
        for (ItemVariantDatapackSource source : ItemVariantDatapackSource.sources()) {
            if (tables.putIfAbsent(source.directory(), source.allRawJson()) != null) throw new IllegalStateException("Duplicate source");
        }
        tables.put(SLOTS, WeaponModSlotSync.snapshotRawForSync());
        Map<ResourceLocation, String> types = new LinkedHashMap<>();
        RivenTypeManager.snapshot().forEach((id, type) -> types.put(id, type.toJson().toString()));
        tables.put(RIVEN, types);
        Map<ResourceLocation, String> weights = new LinkedHashMap<>();
        for (RivenDisplaySnapshot.Entry entry : RivenDisplaySnapshot.createServerSnapshot()) {
            weights.put(entry.type(), Double.toString(entry.weight()));
        }
        tables.put(WEIGHTS, weights);
        Map<ResourceLocation, String> silver = new LinkedHashMap<>();
        int index = 0;
        for (RiftSilverSynced.Entry entry : RiftSilverEntries.INSTANCE.syncedEntries()) {
            JsonObject json = new JsonObject();
            json.addProperty("item", entry.item().toString());
            json.addProperty("variant", entry.variant().toString());
            json.addProperty("weight", entry.weight());
            silver.put(new ResourceLocation("xlvlib", "entry_" + index++), json.toString());
        }
        tables.put(SILVER, silver);
        return new VariantGeneration(sequence, tables);
    }

    /** Called on the client game thread after the complete packet has been decoded. */
    public static void onGenerationReceived(VariantGeneration generation, boolean integrated) {
        if (generation.generation() <= received) return;
        Map<String, Map<ResourceLocation, String>> tables = generation.tables();
        int expected = 5 + ItemVariantDatapackSource.sources().size();
        if (tables.size() != expected || !tables.containsKey(WeaponTypes.DIRECTORY)
                || !tables.containsKey(SLOTS) || !tables.containsKey(RIVEN)
                || !tables.containsKey(WEIGHTS) || !tables.containsKey(SILVER)) throw new IllegalArgumentException("Incomplete generation");
        if (!WeaponModSlotSync.validateSynced(tables.get(SLOTS))) throw new IllegalArgumentException("Incompatible slot registry");
        if (!WeaponTypes.validateSnapshot(tables.get(WeaponTypes.DIRECTORY))) throw new IllegalArgumentException("Invalid weapon type graph");
        Map<String, Map<ResourceLocation, JsonObject>> parsed = new LinkedHashMap<>();
        for (ItemVariantDatapackSource source : ItemVariantDatapackSource.sources()) {
            Map<ResourceLocation, String> raw = tables.get(source.directory());
            if (raw == null) throw new IllegalArgumentException("Missing source " + source.directory());
            Map<ResourceLocation, JsonObject> values = new LinkedHashMap<>();
            raw.forEach((id, text) -> {
                JsonObject object = JsonParser.parseString(text).getAsJsonObject();
                var definition = "weapon_mods".equals(source.directory())
                        ? com.xlxyvergil.xlvlib.weapon.api.WeaponModDefinitionParser.parse(id, object)
                        : com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition.fromJson(id, object);
                if (definition == null) throw new IllegalArgumentException("Invalid variant " + id);
                values.put(id, object);
            });
            parsed.put(source.directory(), values);
        }
        tables.get(RIVEN).forEach((id, text) -> {
            RivenTypeDefinition definition = RivenTypeDefinition.parse(id, JsonParser.parseString(text).getAsJsonObject());
            for (ResourceLocation kind : definition.weaponKinds()) {
                if (!WeaponTypes.knownCodeType(kind) && !tables.get(WeaponTypes.DIRECTORY).containsKey(kind)) throw new IllegalArgumentException("Unknown weapon type " + kind);
            }
        });
        List<RivenDisplaySnapshot.Entry> display = new ArrayList<>();
        tables.get(WEIGHTS).forEach((id, text) -> {
            if (!tables.get(RIVEN).containsKey(id)) throw new IllegalArgumentException("Unknown riven type " + id);
            double weight = Double.parseDouble(text);
            ItemStack sample = new ItemStack(com.xlxyvergil.xlvlib.registry.LibContent.RIVEN.get());
            WeaponModNbt.writeVariant(sample, id, RivenData.SERIES_ID);
            ItemNbtHelper.updateTag(sample, tag -> tag.putBoolean(RivenDisplaySnapshot.DISPLAY_KEY, true));
            display.add(new RivenDisplaySnapshot.Entry(id, weight, sample));
        });
        double displayTotal = 0;
        for (RivenDisplaySnapshot.Entry entry : display) {
            displayTotal += entry.weight();
            if (!Double.isFinite(displayTotal)) throw new IllegalArgumentException("Riven weight overflow");
        }
        List<RiftSilverSynced.Entry> silver = new ArrayList<>();
        long totalWeight = 0;
        for (String text : tables.get(SILVER).values()) {
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            String itemText = json.get("item").getAsString();
            String variantText = json.get("variant").getAsString();
            if (!itemText.contains(":") || !variantText.contains(":")) throw new IllegalArgumentException("Incomplete silver ID");
            ResourceLocation item = ResourceLocation.tryParse(itemText);
            ResourceLocation variant = ResourceLocation.tryParse(variantText);
            String weightText = json.get("weight").getAsString();
            if (!json.get("weight").isJsonPrimitive() || !json.getAsJsonPrimitive("weight").isNumber() || !weightText.matches("[1-9][0-9]*")) throw new IllegalArgumentException("Invalid silver weight");
            int weight = Integer.parseInt(weightText);
            if (item == null || variant == null || weight <= 0 || (totalWeight += weight) > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid silver entry");
            silver.add(new RiftSilverSynced.Entry(item, variant, weight));
        }
        if (!integrated) {
            WeaponTypes.applySnapshot(tables.get(WeaponTypes.DIRECTORY));
            for (ItemVariantDatapackSource source : ItemVariantDatapackSource.sources()) source.applySnapshot(parsed.get(source.directory()), "server");
            RivenTypeManager.applySnapshot(tables.get(RIVEN));
        }
        RivenDisplaySnapshot.publish(display);
        RiftSilverSynced.apply(silver);
        remoteApplied = !integrated;
        received = generation.generation();
    }
}
