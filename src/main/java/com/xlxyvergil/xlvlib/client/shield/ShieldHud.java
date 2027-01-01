package com.xlxyvergil.xlvlib.client.shield;

import com.xlxyvergil.xlvlib.Xlvlib;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Xlvlib.MODID, value = Dist.CLIENT)
public final class ShieldHud {
    private static final ResourceLocation SHIELD_ICONS = Xlvlib.id("textures/gui/shield_bar.png");
    private static final ResourceLocation SHIELD_FRAME = Xlvlib.id("textures/gui/shield_frame.png");
    private static final ResourceLocation SHIELD_ICONS_GATING = Xlvlib.id("textures/gui/shield_bar_gating.png");
    private static final ResourceLocation SHIELD_FRAME_GATING = Xlvlib.id("textures/gui/shield_frame_gating.png");
    private static String lastWorld = "";
    private ShieldHud() { }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ShieldClientState.clear();
        lastWorld = "";
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ShieldClientState.View view = ShieldClientState.get();
        String world = mc.level.dimension().location().toString();
        if (!world.equals(lastWorld)) {
            lastWorld = world;
            if (view != null && !world.equals(view.dimension())) { ShieldClientState.clear(); view = null; }
        }
        if (mc.options.hideGui || mc.options.renderDebug || mc.player.isCreative() || mc.player.isSpectator()) return;
        if (view == null || view.maximum() <= 0 || view.entityId() != mc.player.getId()
                || !view.dimension().equals(mc.level.dimension().location().toString())) return;

        GuiGraphics graphics = event.getGuiGraphics();
        int left = graphics.guiWidth() / 2 - 91;
        int leftHeight = mc.gui instanceof ForgeGui forgeGui ? forgeGui.leftHeight : 39;
        int top = Math.min(graphics.guiHeight() - leftHeight, graphics.guiHeight() - 50);
        if (mc.player.getArmorValue() <= 0) top += 4;
        if (top < 4 || graphics.guiWidth() < 182) return;

        boolean gating = view.gate();
        ResourceLocation frame = gating ? SHIELD_FRAME_GATING : SHIELD_FRAME;
        ResourceLocation fill = gating ? SHIELD_ICONS_GATING : SHIELD_ICONS;
        graphics.blit(frame, left, top, 0, 0, 82, 6, 82, 6);
        int fillWidth = (int) Math.round(82.0 * Math.max(0.0, Math.min(1.0, view.current() / view.maximum())));
        if (fillWidth > 0) graphics.blit(fill, left, top, 0, 0, fillWidth, 6, 82, 6);

        String label = String.format(Locale.ROOT, "%.0f/%.0f", view.current(), view.maximum());
        graphics.pose().pushPose();
        graphics.pose().scale(0.8F, 0.8F, 1.0F);
        float textX = (left + (82 - mc.font.width(label)) / 2.0F) / 0.8F;
        float textY = (top + 3.0F) / 0.8F - mc.font.lineHeight / 2.0F;
        graphics.drawString(mc.font, label, textX, textY, 0xFFFFFF, true);
        graphics.pose().popPose();
    }
}
