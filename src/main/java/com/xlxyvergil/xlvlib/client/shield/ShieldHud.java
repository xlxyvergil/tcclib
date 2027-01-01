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
    /** 原版快捷栏宽度，左右边界以屏幕中心对齐。 */
    private static final int HOTBAR_WIDTH = 182;
    /** 护盾条贴图宽度。 */
    private static final int SHIELD_BAR_WIDTH = 82;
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
        int hotbarLeft = (graphics.guiWidth() - HOTBAR_WIDTH) / 2;
        int left = hotbarLeft;
        int leftHeight = mc.gui instanceof ForgeGui forgeGui ? forgeGui.leftHeight : 39;
        int top = Math.min(graphics.guiHeight() - leftHeight, graphics.guiHeight() - 50);
        if (mc.player.getArmorValue() <= 0) top += 4;
        if (top < 4 || graphics.guiWidth() < 182) return;

        boolean gating = view.gate();
        ResourceLocation frame = gating ? SHIELD_FRAME_GATING : SHIELD_FRAME;
        ResourceLocation fill = gating ? SHIELD_ICONS_GATING : SHIELD_ICONS;
        graphics.pose().pushPose();
        graphics.pose().setIdentity();
        graphics.blit(frame, left, top, 0, 0, SHIELD_BAR_WIDTH, 6, SHIELD_BAR_WIDTH, 6);
        int fillWidth = (int) Math.round(SHIELD_BAR_WIDTH * Math.max(0.0, Math.min(1.0, view.current() / view.maximum())));
        if (fillWidth > 0) graphics.blit(fill, left, top, 0, 0, fillWidth, 6, SHIELD_BAR_WIDTH, 6);

        String label = String.format(Locale.ROOT, "%.0f/%.0f", view.current(), view.maximum());
        graphics.pose().scale(0.8F, 0.8F, 1.0F);
        float textX = (left + (SHIELD_BAR_WIDTH - mc.font.width(label)) / 2.0F) / 0.8F;
        float textY = (top + 3.0F) / 0.8F - mc.font.lineHeight / 2.0F;
        graphics.drawString(mc.font, label, textX, textY, 0xFFFFFF, true);
        graphics.pose().popPose();
    }
}
