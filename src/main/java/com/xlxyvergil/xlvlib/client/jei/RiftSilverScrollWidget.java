package com.xlxyvergil.xlvlib.client.jei;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.math.Axis;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.gui.widgets.ISlottedRecipeWidget;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.Optional;

/**
 * 裂罅碎银页面的可滚动内容区，布局与交互参考 AdvancedLootInfo 的战利品表页面：
 * 标题行（悬停显示物品 id）、随机池连接器（7×18 小标签，悬停说明获得方式）、
 * 18×18 槽位网格（每行 8 个，超出换行）、右侧滚动条（滚轮 / 点击 / 拖动）。
 *
 * <p>槽位本身由 JEI 的 {@link IRecipeSlotDrawable} 绘制，本类只负责内容区裁剪、
 * 滚动平移、标题/连接器绘制和把这些槽位按滚动量放进内容坐标。</p>
 */
final class RiftSilverScrollWidget implements IRecipeWidget, IJeiInputHandler, ISlottedRecipeWidget {

    private static final int SLOT_SIZE = 18;
    private static final int CONNECTOR_WIDTH = 7;
    private static final int CONTENT_Y = 10;
    private static final int TITLE_HEIGHT = 8;
    private static final int SCROLLBAR_WIDTH = 8;
    private static final int SCROLLBAR_OFFSET = SCROLLBAR_WIDTH + 1;
    private static final int MIN_MARKER_HEIGHT = 14;
    private static final int SCROLL_RATE = 8;
    private static final int CULLING_MARGIN = 32;

    private static final int COLOR_TEXT = 0;
    private static final int COLOR_CONNECTOR_BG = 0xFFC6C6C6;
    private static final int COLOR_CONNECTOR_BORDER = 0xFF373737;
    private static final int COLOR_CONNECTOR_TEXT = 0xFF404040;
    private static final int COLOR_SCROLLBAR_TRACK = 0xFF8B8B8B;
    private static final int COLOR_SCROLLBAR_MARKER = 0xFFC6C6C6;

    private static final String KEY_RANDOM = "jei.xlvlib.rift_silver.random";
    private static final String KEY_NOTE = "jei.xlvlib.rift_silver.note";

    /** 页面里的一条条目：JEI 槽位 + 内容坐标 + 数据。 */
    record Slot(IRecipeSlotDrawable drawable, int x, int y, RiftSilverPageRecipe.Entry entry) { }

    private final int width;
    private final int height;
    private final int contentHeight;
    private final Component title;
    private final Component titleTooltip;
    private final List<Slot> slots;

    /** 纵向滚动量（0 = 顶部，1 = 底部），与 AdvancedLootInfo 的滚动条模型一致。 */
    private float scrollOffsetY = 0.0F;
    private double dragOriginY = -1;

    RiftSilverScrollWidget(int width, int height, int contentHeight,
                           Component title, Component titleTooltip, List<Slot> slots) {
        this.width = width;
        this.height = height;
        this.contentHeight = contentHeight;
        this.title = title;
        this.titleTooltip = titleTooltip;
        this.slots = List.copyOf(slots);
    }

    @NotNull
    @Override
    public ScreenPosition getPosition() {
        return new ScreenPosition(0, 0);
    }

    @NotNull
    @Override
    public ScreenRectangle getArea() {
        return new ScreenRectangle(0, 0, width, height);
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void drawWidget(GuiGraphics guiGraphics, double mouseX, double mouseY) {
        float scrollY = scrollAmountY();
        ScreenRectangle scissor = toScreenRect(guiGraphics, 0, 0, viewportWidth(), height);
        guiGraphics.enableScissor(scissor.left(), scissor.top(), scissor.right(), scissor.bottom());

        var pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(0.0F, -scrollY, 0.0F);
        try {
            Font font = Minecraft.getInstance().font;
            guiGraphics.drawString(font, title, 0, 0, COLOR_TEXT, false);
            drawConnector(guiGraphics, 0, CONTENT_Y);
            for (Slot slot : slots) {
                if (isOutsideViewport(slot.y(), scrollY)) {
                    continue;
                }
                pose.pushPose();
                // 与 AdvancedLootInfo 相同：槽位背景本身按 (-1, -1) 偏移绘制，内容里 +1 对齐到 18 像素网格。
                pose.translate(slot.x() + 1, slot.y() + 1, 0);
                slot.drawable().draw(guiGraphics);
                pose.popPose();
            }
        } finally {
            pose.popPose();
            guiGraphics.disableScissor();
        }
        drawScrollbar(guiGraphics);
    }

    /** 7×18 的随机池连接器：灰色小标签 + 竖排 "RND"，与 AdvancedLootInfo 的组连接器外观相近。 */
    private static void drawConnector(GuiGraphics guiGraphics, int x, int y) {
        guiGraphics.fill(x, y, x + CONNECTOR_WIDTH, y + SLOT_SIZE, COLOR_CONNECTOR_BG);
        guiGraphics.fill(x, y, x + CONNECTOR_WIDTH, y + 1, COLOR_CONNECTOR_BORDER);
        guiGraphics.fill(x, y + SLOT_SIZE - 1, x + CONNECTOR_WIDTH, y + SLOT_SIZE, COLOR_CONNECTOR_BORDER);
        guiGraphics.fill(x, y, x + 1, y + SLOT_SIZE, COLOR_CONNECTOR_BORDER);
        guiGraphics.fill(x + CONNECTOR_WIDTH - 1, y, x + CONNECTOR_WIDTH, y + SLOT_SIZE, COLOR_CONNECTOR_BORDER);

        var pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(x + 0.5F, y + SLOT_SIZE - 1.0F, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(-90.0F));
        pose.scale(0.8F, 0.8F, 1.0F);
        guiGraphics.drawString(Minecraft.getInstance().font, "RND", 0, 0, COLOR_CONNECTOR_TEXT, false);
        pose.popPose();
    }

    private void drawScrollbar(GuiGraphics guiGraphics) {
        int barX = width - SCROLLBAR_WIDTH;
        guiGraphics.fill(barX, 0, width, height, COLOR_SCROLLBAR_TRACK);
        guiGraphics.fill(barX, 0, barX + 1, height, COLOR_CONNECTOR_BORDER);
        guiGraphics.fill(width - 1, 0, width, height, COLOR_CONNECTOR_BORDER);
        guiGraphics.fill(barX, 0, width, 1, COLOR_CONNECTOR_BORDER);
        guiGraphics.fill(barX, height - 1, width, height, COLOR_CONNECTOR_BORDER);

        int markerY = markerY();
        int markerHeight = markerHeight();
        guiGraphics.fill(barX + 1, markerY, width - 1, markerY + markerHeight, COLOR_SCROLLBAR_MARKER);
        guiGraphics.fill(barX + 1, markerY, width - 1, markerY + 1, COLOR_CONNECTOR_BORDER);
        guiGraphics.fill(barX + 1, markerY + markerHeight - 1, width - 1, markerY + markerHeight, COLOR_CONNECTOR_BORDER);
    }

    // ------------------------------------------------------------------ 滚动几何

    private int viewportWidth() {
        return width - SCROLLBAR_OFFSET;
    }

    private int hiddenAmountY() {
        return Math.max(contentHeight - height, 0);
    }

    private float scrollAmountY() {
        return hiddenAmountY() * scrollOffsetY;
    }

    private int trackHeight() {
        return height - 2;
    }

    private int markerHeight() {
        int totalSpace = trackHeight();
        if (totalSpace <= 0) {
            return 0;
        }
        int marker = Math.round(totalSpace * Math.min(1.0F, height / (float) Math.max(contentHeight, height)));
        return Math.max(Math.min(marker, totalSpace), Math.min(MIN_MARKER_HEIGHT, totalSpace));
    }

    private int markerY() {
        int totalSpace = trackHeight();
        return 1 + Math.round((totalSpace - markerHeight()) * scrollOffsetY);
    }

    private void moveMarkerTo(double markerTopY) {
        int maxY = height - markerHeight();
        if (maxY <= 0) {
            scrollOffsetY = 0.0F;
            return;
        }
        scrollOffsetY = Mth.clamp((float) (markerTopY / (float) maxY), 0.0F, 1.0F);
    }

    private boolean isMouseOverContent(double mouseX, double mouseY) {
        if (dragOriginY >= 0 && Minecraft.getInstance().mouseHandler.isLeftPressed()) {
            return false;
        }
        return mouseX >= 0 && mouseX < viewportWidth() && mouseY >= 0 && mouseY < height;
    }

    private boolean isOutsideViewport(int slotY, float scrollY) {
        return slotY + SLOT_SIZE + CULLING_MARGIN < scrollY
                || slotY - CULLING_MARGIN > scrollY + height;
    }

    /** 把当前 pose 下的局部矩形换算成屏幕坐标（GuiGraphics#enableScissor 不应用 pose）。 */
    private static ScreenRectangle toScreenRect(GuiGraphics guiGraphics, int x, int y, int w, int h) {
        Matrix4f pose = guiGraphics.pose().last().pose();
        Vector3f topLeft = pose.transformPosition(new Vector3f((float) x, (float) y, 1.0F));
        Vector3f bottomRight = pose.transformPosition(new Vector3f((float) (x + w), (float) (y + h), 1.0F));
        int sx = Math.round(topLeft.x);
        int sy = Math.round(topLeft.y);
        return new ScreenRectangle(sx, sy, Math.round(bottomRight.x) - sx, Math.round(bottomRight.y) - sy);
    }

    // ------------------------------------------------------------------ 槽位 / 提示 / 输入

    @NotNull
    @Override
    public Optional<RecipeSlotUnderMouse> getSlotUnderMouse(double mouseX, double mouseY) {
        if (!isMouseOverContent(mouseX, mouseY)) {
            return Optional.empty();
        }
        float scrollY = scrollAmountY();
        for (Slot slot : slots) {
            if (slot.drawable().isMouseOver(mouseX, mouseY + scrollY)) {
                // 与 AdvancedLootInfo 相同：槽位在内容坐标上整体 +1 绘制，偏移里补回这 1 像素与滚动量。
                return Optional.of(new RecipeSlotUnderMouse(slot.drawable(), 1, (int) (1.0F - scrollY)));
            }
        }
        return Optional.empty();
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
        if (!isMouseOverContent(mouseX, mouseY)) {
            return;
        }
        double contentY = mouseY + scrollAmountY();
        if (mouseX >= 0 && mouseX < Minecraft.getInstance().font.width(title)
                && contentY >= 0 && contentY < TITLE_HEIGHT) {
            tooltip.add(titleTooltip);
            return;
        }
        if (mouseX >= 0 && mouseX < CONNECTOR_WIDTH
                && contentY >= CONTENT_Y && contentY < CONTENT_Y + SLOT_SIZE) {
            tooltip.add(Component.translatable(KEY_RANDOM).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable(KEY_NOTE).withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean handleInput(double mouseX, double mouseY, IJeiUserInput input) {
        if (input.getKey().getValue() != InputConstants.MOUSE_BUTTON_LEFT || hiddenAmountY() <= 0) {
            return false;
        }
        if (mouseX < width - SCROLLBAR_WIDTH || mouseX >= width || mouseY < 0 || mouseY >= height) {
            return false;
        }
        if (input.isSimulate()) {
            return true;
        }
        int markerY = markerY();
        int markerHeight = markerHeight();
        if (mouseY >= markerY && mouseY < markerY + markerHeight) {
            dragOriginY = mouseY - markerY;
        } else {
            moveMarkerTo(mouseY - markerHeight / 2.0);
            dragOriginY = mouseY - markerY();
        }
        return true;
    }

    @Override
    public boolean handleMouseScrolled(double mouseX, double mouseY, double scrollDeltaX, double scrollDeltaY) {
        return onMouseScrolled(mouseX, mouseY, scrollDeltaY);
    }

    @Override
    public boolean handleMouseDragged(double mouseX, double mouseY, InputConstants.Key mouseKey, double dragX, double dragY) {
        if (mouseKey.getValue() != InputConstants.MOUSE_BUTTON_LEFT || dragOriginY < 0 || hiddenAmountY() <= 0) {
            return false;
        }
        moveMarkerTo(mouseY - dragOriginY);
        return true;
    }

    private boolean onMouseScrolled(double mouseX, double mouseY, double scrollDeltaY) {
        if (mouseX < 0 || mouseX >= width || mouseY < 0 || mouseY >= height) {
            return false;
        }
        int hidden = hiddenAmountY();
        if (hidden <= 0) {
            return false;
        }
        scrollOffsetY = Mth.clamp(scrollOffsetY - (float) (scrollDeltaY * SCROLL_RATE / hidden), 0.0F, 1.0F);
        return true;
    }
}
