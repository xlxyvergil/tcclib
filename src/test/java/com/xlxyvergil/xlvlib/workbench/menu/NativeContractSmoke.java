package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.client.modding.ModdingPageLayout;
import com.xlxyvergil.xlvlib.client.workbench.NativePanels;
import com.xlxyvergil.xlvlib.modding.*;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvlib.weapon.api.*;
import com.xlxyvergil.xlvlib.workbench.menu.NativeHostAdapter.*;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinActionContext.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import java.util.*;

/** Uses the production resolver, clock, journal and page registry, not a second implementation. */
public final class NativeContractSmoke {
    private static final ResourceLocation ID = ResourceLocation.tryParse("sample:page");
    private static final ResourceLocation NORMAL = ResourceLocation.tryParse("xlvlib:normal");
    private static final List<Integer> ORDER = List.of(8,10,11,9,0,1,2,3,4,5,6,7);
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
    private static void reject(Runnable action) {
        try { action.run(); throw new AssertionError(); }
        catch (IllegalArgumentException | IllegalStateException expected) { }
    }
    public static void main(String[] args) {
        var adapter = new Sample();
        var slots = new ArrayList<NativePage.SlotSpec>();
        for (int i = 0; i < 12; i++) slots.add(new NativePage.SlotSpec(i,
                i < 8 ? NORMAL : ResourceLocation.tryParse("sample:group" + Math.min(i, 10)),
                i < 8 ? i : i == 11 ? 1 : 0, i < 10, "sample.slot"));
        var page = new NativePage(ID, "sample.page", 64, slots, adapter);
        int previous = WeaponModSlots.totalSlots();
        check(TeshinPages.nativePages().isEmpty());
        reject(() -> TeshinPages.registerNative(new NativePage(ID, "sample", 64, slots.subList(1, 12), adapter)));
        TeshinPages.registerNative(page);
        reject(() -> TeshinPages.register(ID, "dup", 65, (p,c) -> {}));
        reject(() -> TeshinPages.register(ResourceLocation.tryParse("sample:b"), "dup", 64, (p,c) -> {}));
        reject(() -> TeshinPages.register(TeshinPages.BUILTIN.get(0), "dup", 65, (p,c) -> {}));
        TeshinPages.freeze(null);
        reject(() -> TeshinPages.registerNative(page));
        reject(() -> NativePanels.grid(ID, 4, List.of(0, 0)));
        var grid = NativePanels.grid(ID, 4, ORDER);
        NativePanels.register(ID, List.of(grid));
        var frame = WeaponModPanelFrame.withModInventoryX(341, 240, 89, 156, 214);
        var resolved = WeaponModPanelModules.resolvePages(frame, page, NativePanels.modules(ID)).page(0);
        var box = resolved.moduleBox(grid.id());
        boolean[] allowed = new boolean[12]; Arrays.fill(allowed, 0, 10, true);
        var layout = ModdingPageLayout.grid(4, ORDER, allowed);
        check(resolved.weaponX() + 9 == frame.inventoryCenterX() && box.y() == frame.moduleTop());
        for (int v = 0; v < 12; v++) {
            int i = ORDER.get(v);
            check(resolved.isSlotInViewport(i) && resolved.ownerOf(i) == grid);
            check(resolved.slotX(i) == box.x() + layout.slotX(i) && resolved.slotY(i) == box.y() + layout.slotY(i));
            check(layout.slotY(i) > layout.statusY() + 10 && resolved.slotY(i) + 18 <= frame.contentBottom());
            check(layout.iconAt(layout.iconX(i), layout.iconY(i)) == (i < 10 ? i : -1));
            check(layout.iconAt(layout.slotX(i), layout.slotY(i)) == -1);
            if (v >= 4) check(layout.slotY(i) >= layout.slotY(ORDER.get(v - 4)) + 18);
        }
        check(WeaponModSlots.totalSlots() == previous && WeaponModPanelModules.registered().isEmpty());
        check(ModdingSlots.groupCount() == 3 && !ModdingSlots.isCountedRole(ModdingSlots.ROLE_ARCANE));
        clock(); journal();
        System.out.println("NativeContractSmoke PASS registry, layout, ABA, rollback");
        net.minecraft.SharedConstants.tryDetectVersion();
        try {
            net.minecraft.server.Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError standalone) {
            // Forge 47.4.0 invokes NetworkHooks.init AFTER GameData.vanillaSnapshot. Plain JavaExec lacks
            // ModLauncher's injected event constructors. No network is used here; require that exact failure.
            Throwable cause = standalone;
            while (cause.getCause() != null) cause = cause.getCause();
            if (!(cause instanceof NoSuchMethodException)
                    || !"net.minecraftforge.network.NetworkEvent.<init>()".equals(cause.getMessage())) throw standalone;
            System.out.println("JavaExec: vanilla registries initialized, no Forge network transformer");
        }
        transactions(page, adapter);
        System.out.println("NativeContractSmoke PASS production ItemStack transactions");
    }
    private static void clock() {
        var server = new TeshinClock(7, false);
        var client = new TeshinClock(7, true);
        check(client.begin() == null && client.sync(server.snapshot(), null));
        var a = client.begin(); check(client.begin() == null && server.claim(a));
        server.advance(ID); check(client.sync(server.snapshot(), a));
        var b = client.begin(); check(server.claim(b)); server.advance(a.pageId());
        check(client.sync(server.snapshot(), b) && !client.sync(server.snapshot(), a));
        check(!server.claim(a) && !server.claim(new TeshinActionContext(7, a.session(), a.pageId(), a.revision(), 3)));
        check(!new TeshinClock(7, false).claim(a));
        for (int i = 0; i < 4; i++) {
            server.advance(TeshinPages.BUILTIN.get(i));
            check(TeshinPages.tab(server.page()) == i);
        }
    }
    private static void journal() {
        var journal = new NativeLedger<String>(String::equals, s -> s);
        String[] cells = {"host", "card", "tagged material", "cursor"};
        var original = cells.clone();
        for (int n = 0; n < cells.length; n++) {
            int i = n;
            journal.bind(() -> cells[i], value -> { cells[i] = value; if (value.equals("failure")) throw new IllegalStateException(); });
        }
        var plan = journal.new Plan();
        plan.after.set(0, "modified"); plan.after.set(2, "failure");
        check(!plan.publish(() -> true, () -> true) && Arrays.equals(original, cells));
        plan.after.set(2, "");
        check(!plan.publish(() -> true, () -> false) && Arrays.equals(original, cells));
        check(plan.publish(() -> true, () -> true));
        check(!plan.publish(() -> true, () -> true));
        int[] returns = {0}; journal.close(() -> returns[0]++); journal.close(() -> returns[0]++);
        check(returns[0] == 1);
    }
    private static final class Sample implements NativeHostAdapter {
        int epoch;
        int failAfter;
        public Object generation() { return epoch; }
        public boolean accepts(ItemStack host) { return host.is(Items.BOOK); }
        public HostView inspect(ItemStack host) {
            if (failAfter > 0 && --failAfter == 0) throw new IllegalStateException("injected readback failure");
            var views = new ArrayList<SlotView>();
            var tag = host.getOrCreateTag();
            var installed = tag.getBoolean("card") ? new ItemStack(Items.STICK) : ItemStack.EMPTY;
            var polarity = ModdingPolarity.byNetworkId(tag.getInt("polarity"));
            views.add(new SlotView(installed, false, polarity, installed.isEmpty() ? ModdingCapacity.SlotQuote.EMPTY
                    : ModdingCapacity.quote(4, ModdingPolarity.MADURAI, polarity, true), 0));
            for (int i = 1; i < 12; i++) views.add(new SlotView(ItemStack.EMPTY, false, ModdingPolarity.NONE,
                    ModdingCapacity.SlotQuote.EMPTY, 0));
            boolean done = host.hasTag() && host.getTag().getBoolean("done");
            return new HostView(Status.OK, views, 0, done ? 60 : 30, done);
        }
        public Proposal stage(ItemStack host, Edit edit) {
            var tag = host.getOrCreateTag();
            if (edit instanceof Replace r) {
                if (r.ordinal() != 0 || (!r.card().isEmpty() && !r.card().is(Items.STICK)))
                    return new Proposal(Status.INVALID_CARD, ItemStack.EMPTY, -1);
                tag.putBoolean("card", !r.card().isEmpty());
            } else if (edit instanceof Polarize p) {
                tag.putInt("polarity", p.polarity().networkId());
                boolean unload = tag.getBoolean("card");
                tag.putBoolean("card", false);
                return new Proposal(Status.OK, host, unload ? p.ordinal() : -1);
            } else tag.putBoolean("done", true);
            return new Proposal(Status.OK, host, -1);
        }
    }
    private static void transactions(NativePage page, Sample adapter) {
        var items = new ArrayList<>(Collections.nCopies(36, ItemStack.EMPTY));
        items.set(0, new ItemStack(Items.BOOK));
        ItemStack[] cursor = { ItemStack.EMPTY };
        var session = new NativeSession(page, 53, () -> cursor[0], x -> cursor[0] = x, items, () -> true);
        check(session.exchange(new Exchange(null, 0, Operation.SHIFT, Endpoint.INVENTORY, 0, -1)));
        check(items.get(0).isEmpty());
        check(session.paid(Items.PAPER, null, 0, null, items::add).name().equals("NO_CATALYST"));
        items.set(1, new ItemStack(Items.PAPER, 2));
        items.get(1).getOrCreateTag().putInt("serial", 23);
        ItemStack original = items.get(1).copy();
        adapter.failAfter = 3; // before, draft, then actual host read after material/host writes
        check(session.paid(Items.PAPER, null, 0, null, items::add).name().equals("INVALID_STATE"));
        check(!session.stack().hasTag() && ItemStack.matches(original, items.get(1)));
        check(session.paid(Items.PAPER, null, 0, null, items::add).name().equals("OK"));
        check(session.paid(Items.PAPER, null, 0, null, items::add).name().equals("ALREADY_CATALYZED"));
        check(items.get(1).getCount() == 1);
        items.set(2, new ItemStack(Items.STICK));
        check(session.exchange(new Exchange(null, 0, Operation.HOTBAR, Endpoint.INSTALLED, 0, 2)));
        check(items.get(2).isEmpty() && session.slot(1, 1, 1).remove(1).isEmpty());
        var pickup = new Exchange(null, 0, Operation.PICK, Endpoint.INSTALLED, 0, -1);
        check(session.exchange(pickup) && cursor[0].is(Items.STICK));
        check(session.exchange(pickup) && cursor[0].isEmpty());
        check(session.paid(Items.PAPER, page.slots().get(10).group(), 0, ModdingPolarity.MADURAI, items::add)
                .name().equals("INVALID_SLOT"));
        check(session.paid(Items.PAPER, NORMAL, 0, ModdingPolarity.MADURAI, items::add).name().equals("OK"));
        check(items.get(0).is(Items.STICK) && items.get(1).isEmpty() && session.slot(1, 1, 1).getItem().isEmpty());
        check(session.paid(Items.PAPER, NORMAL, 0, ModdingPolarity.MADURAI, items::add).name().equals("NO_CHANGE"));
        check(session.exchange(new Exchange(null, 0, Operation.SHIFT, Endpoint.INVENTORY, 0, -1)));
        for (int i = 0; i < 36; i++) items.set(i, new ItemStack(Items.APPLE));
        items.set(35, new ItemStack(Items.PAPER, 2));
        check(!session.exchange(new Exchange(null, 0, Operation.SHIFT, Endpoint.INSTALLED, 0, -1)));
        var drops = new ArrayList<ItemStack>();
        check(session.paid(Items.PAPER, NORMAL, 0, ModdingPolarity.NARAMON, drops::add).name().equals("OK"));
        check(items.get(35).getCount() == 1 && drops.size() == 1 && drops.get(0).is(Items.STICK));
        adapter.epoch++; check(!session.current());
        check(!session.exchange(new Exchange(null, 0, Operation.PICK, Endpoint.HOST, 0, -1)) && cursor[0].isEmpty());
        session.finishInto(items); session.finishInto(items); check(items.size() == 37);
        check(items.get(36).is(Items.BOOK) && items.get(36).getTag().getBoolean("done"));
    }
}
