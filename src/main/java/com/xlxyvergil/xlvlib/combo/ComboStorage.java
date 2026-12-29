package com.xlxyvergil.xlvlib.combo;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Non-serializable capability, attached only to server player instances. */
public final class ComboStorage {
    public static final Capability<ComboState> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {});

    private ComboStorage() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.register(ComboState.class);
    }

    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof ServerPlayer)) return;
        Provider provider = new Provider();
        event.addCapability(Xlvlib.id("combo"), provider);
        event.addListener(provider::invalidate);
    }

    private static final class Provider implements ICapabilityProvider {
        private final LazyOptional<ComboState> state = LazyOptional.of(ComboState::new);

        @Override
        public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> capability, @Nullable Direction side) {
            return capability == CAPABILITY ? state.cast() : LazyOptional.empty();
        }

        void invalidate() {
            state.invalidate();
        }
    }
}
