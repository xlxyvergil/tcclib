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
        float tierScale = 1.95f;
        float countScale = 1.3f;
        int tierWidth = (int) Math.ceil(mc.font.width(tier) * tierScale);
        int countWidth = (int) Math.ceil(mc.font.width(count) * countScale);
        int contentWidth = tierWidth + 2 + countWidth;
        int barWidth = Math.min(g.guiWidth(), contentWidth);
        int tierHeight = (int) Math.ceil(mc.font.lineHeight * tierScale);
        int countHeight = (int) Math.ceil(mc.font.lineHeight * countScale);
        int totalHeight = tierHeight + 5;
        int x = Math.max(0, Math.min(g.guiWidth() - barWidth,
                (int) Math.round(g.guiWidth() * 0.72 - barWidth / 2.0)));
        int y = Math.max(0, Math.min(g.guiHeight() - totalHeight,
                (int) Math.round(g.guiHeight() * 0.914 - totalHeight / 2.0)));
        int color = 0xffc6cbd0;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(tierScale, tierScale, 1);
        g.drawString(mc.font, tier, 0, 0, color, true);
        g.pose().popPose();
        int countY = y + Math.max(0, (tierHeight - countHeight) / 2);
        g.pose().pushPose();
        g.pose().translate(x + tierWidth + 2, countY, 0);
        g.pose().scale(countScale, countScale, 1);
        g.drawString(mc.font, count, 0, 0, color, true);
        g.pose().popPose();

        // A base-only combo has no running timer, so no bar is drawn.
        if (s.combat() > 0 && s.durationTicks() > 0) {
            double fraction = Math.max(0.0, Math.min(1.0,
                    (double) s.remainingTicks() / s.durationTicks()));
            int fill = (int) Math.round(barWidth * fraction);
            if (fill > 0) {
                int barY = y + tierHeight + 2;
                g.fill(x, barY, x + fill, barY + 3, 0xff50e1cf);
            }
        }
    }
}
