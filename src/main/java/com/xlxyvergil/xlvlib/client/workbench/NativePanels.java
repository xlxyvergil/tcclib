package com.xlxyvergil.xlvlib.client.workbench;

import com.xlxyvergil.xlvlib.client.modding.ModdingPanelModule;
import com.xlxyvergil.xlvlib.weapon.api.*;
import com.xlxyvergil.xlvlib.workbench.menu.*;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** Client setup only, after common registration. Never publishes to the global weapon registry. */
public final class NativePanels {
    private NativePanels() {}
    private static final Map<ResourceLocation, List<ClientWeaponModPanelModule>> LOCAL = new HashMap<>();

    public static void register(ResourceLocation pageId, List<ClientWeaponModPanelModule> modules) {
        NativePage page = Objects.requireNonNull(TeshinPages.nativePage(pageId));
        Set<Integer> order = new HashSet<>();
        Set<ResourceLocation> ids = new HashSet<>(), groups = new HashSet<>();
        for (var m : modules) {
            if (m.order() <= 0 || !order.add(m.order()) || !ids.add(Objects.requireNonNull(m.id())))
                throw new IllegalArgumentException("Duplicate module/order: " + m.id());
            for (var group : m.claimedGroups()) if (!groups.add(group)) throw new IllegalArgumentException(group.toString());
        }
        if (!groups.equals(page.slots().stream().map(NativePage.SlotSpec::group).collect(java.util.stream.Collectors.toSet())))
            throw new IllegalArgumentException("Incomplete page groups: " + pageId);
        if (LOCAL.putIfAbsent(pageId, modules.stream().sorted(Comparator.comparingInt(WeaponModPanelModule::order)).toList()) != null)
            throw new IllegalStateException("Duplicate native panel: " + pageId);
    }
    public static List<ClientWeaponModPanelModule> modules(ResourceLocation id) { return LOCAL.getOrDefault(id, List.of()); }
    public static ClientWeaponModPanelModule grid(ResourceLocation pageId, int columns, List<Integer> order) {
        return new ModdingPanelModule(Objects.requireNonNull(TeshinPages.nativePage(pageId)), columns, order);
    }
    static WeaponModPanelPages resolve(int tab, WeaponModPanelFrame frame) {
        NativePage page = TeshinPages.nativePage(TeshinPages.pageId(tab));
        return page == null ? WeaponModPanelModules.resolvePages(frame)
                : WeaponModPanelModules.resolvePages(frame, page, modules(page.id()));
    }
}
