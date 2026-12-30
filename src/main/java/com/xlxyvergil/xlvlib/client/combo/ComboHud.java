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
        String tier = s.multiplier() + "×";
        String count = "/" + s.count();
        int tierWidth = (int) Math.ceil(mc.font.width(tier) * 1.5);
        int contentWidth = tierWidth + 2 + mc.font.width(count);
        int barWidth = Math.min(g.guiWidth(), Math.max(80, contentWidth));
        int x = Math.max(0, Math.min(g.guiWidth() - barWidth,
                (int) Math.round(g.guiWidth() * 0.72 - barWidth / 2.0)));
        int y = Math.max(0, Math.min(g.guiHeight() - 18,
                (int) Math.round(g.guiHeight() * 0.914 - 9)));
        int accent = ComboClientView.highlighted() ? 0xffffef85 : 0xff50e1cf;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(1.5f, 1.5f, 1);
        g.drawString(mc.font, tier, 0, 0, accent, true);
        g.pose().popPose();
        g.drawString(mc.font, count, x + tierWidth + 2, y + 5, 0xffc6cbd0, true);

        // A base-only combo has no running timer, so no bar is drawn.
        if (s.combat() > 0 && s.durationTicks() > 0) {
            double fraction = Math.max(0.0, Math.min(1.0,
                    (double) s.remainingTicks() / s.durationTicks()));
            int fill = (int) Math.round(barWidth * fraction);
            if (fill > 0) {
                g.fill(x, y + 15, x + fill, y + 18, fraction <= 0.2 ? 0xffff6356 : accent);
            }
        }
    }
}
