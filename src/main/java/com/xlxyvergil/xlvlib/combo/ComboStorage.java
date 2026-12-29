package com.xlxyvergil.xlvlib.combo;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Non-serializable attachment; access it only on the server player. */
public final class ComboStorage {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Xlvlib.MODID);
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ComboState>> STATE =
            TYPES.register("combo", () -> AttachmentType.builder(ComboState::new).build());

    private ComboStorage() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
