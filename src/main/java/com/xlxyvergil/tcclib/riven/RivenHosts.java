package com.xlxyvergil.tcclib.riven;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/** Installed content hosts used for client-side reveal examples, never server selection. */
public final class RivenHosts {

    public record Host(ResourceLocation itemId, int priority, Set<RivenType> supportedTypes) {
        public Host {
            supportedTypes = Set.copyOf(supportedTypes);
        }
    }

    private static final List<Host> HOSTS = new CopyOnWriteArrayList<>();

    private RivenHosts() {
    }

    public static void register(ResourceLocation itemId, int priority) {
        register(itemId, priority, Set.copyOf(EnumSet.allOf(RivenType.class)));
    }

    /** Register a content host and the types it can show in the client example list. */
    public static void register(ResourceLocation itemId, int priority, Set<RivenType> supportedTypes) {
        for (Host host : HOSTS) {
            if (host.itemId().equals(itemId)) {
                return;
            }
        }
        HOSTS.add(new Host(itemId, priority, supportedTypes == null ? Set.of() : supportedTypes));
        List<Host> sorted = new ArrayList<>(HOSTS);
        sorted.sort(Comparator.comparingInt(Host::priority).reversed()
                .thenComparing(h -> h.itemId().toString()));
        HOSTS.clear();
        HOSTS.addAll(sorted);
    }

    public static List<Host> examples() {
        return List.copyOf(HOSTS);
    }
}
