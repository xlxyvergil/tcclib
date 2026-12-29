package com.xlxyvergil.xlvlib.client.combo;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.combo.ComboClientView;
import com.xlxyvergil.xlvlib.combo.ComboSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Xlvlib.MODID, value = Dist.CLIENT)
public final class ComboHud {
    private static String lastWorld = "";
    private ComboHud() {}

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { ComboClientView.clear(); lastWorld = ""; }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        String world = mc.level.dimension().location().toString();
        if (!world.equals(lastWorld)) { ComboClientView.clearUnlessWorld(world); lastWorld = world; }
        if (mc.options.hideGui) return;
        ComboSnapshot s = com.xlxyvergil.xlvlib.combo.ComboApi.snapshot(mc.player);
        if (s.count() == 0) return;
        GuiGraphics g = event.getGuiGraphics();
        int x = g.guiWidth() - 72, bottom = g.guiHeight() - 25;
        String tier = s.multiplier() + "×";
        int accent = ComboClientView.highlighted() ? 0xffffef85 : 0xff50e1cf;
        g.fill(x + 7, bottom - 56, x + 64, bottom - 21, 0x990d1720);
        int fill = (int) Math.round(16 * s.progress());
        g.pose().pushPose();
        g.pose().translate(x + 11, bottom - 52, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(mc.font, tier, 0, 0, ComboClientView.highlighted() ? 0xffffff : 0x8593a3, true);
        if (fill > 0) {
            g.enableScissor(0, 8 - fill / 2, 26, 9);
            g.drawString(mc.font, tier, 0, 0, accent, false);
            g.disableScissor();
        }
        g.pose().popPose();
        g.drawString(mc.font, Integer.toString(s.count()), x + 11, bottom - 32, 0xffffff, true);
        if (s.combat() > 0 && s.durationTicks() > 0) {
            int width = (int) Math.min(48, 48.0 * s.remainingTicks() / s.durationTicks());
            g.fill(x + 11, bottom - 18, x + 59, bottom - 15, 0x99000000);
            g.fill(x + 11, bottom - 18, x + 11 + width, bottom - 15, s.remainingTicks() * 5 <= s.durationTicks() ? 0xffff6356 : accent);
            String seconds = String.format(java.util.Locale.ROOT, "%.1fs", s.remainingTicks() / 20.0);
            g.drawString(mc.font, seconds, x + 11, bottom - 11, 0xffffff, true);
        }
    }
}
