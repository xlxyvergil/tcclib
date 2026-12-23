package com.xlxyvergil.tcclib.weapon;

import com.google.gson.JsonObject;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.Locale;

/**
 * 一个已注册的武器改装槽组：扩展（或 TCCLib 自带的普通槽）用它声明「还有哪些槽位、画在哪里、长什么样」。
 *
 * <p>核心库只知道自己注册的 {@code tcclib:normal}；任意扩展可通过 {@link WeaponModSlots#register}
 * 追加自己的槽组，无需修改本库。槽组 id 带命名空间；NBT 里按 {@code group + index} 保存，
 * 不使用全局数字下标。</p>
 *
 * <p>布局坐标相对普通槽网格左上角：{@code x = offsetX + (index % columns) * 18}，
 * {@code y = offsetY + (index / columns) * 22}。颜色用于界面槽位绘制（ARGB）；
 * 可选的 {@link Builder#texture(ResourceLocation)} 指定铺在槽框内部的方形底图（如内容模组自带的
 * 16×16/256×256 图标纹理），未指定时保持纯色底。</p>
 */
public final class WeaponModSlotGroup {

    public static final int SLOT_SIZE = 18;
    public static final int SLOT_PITCH_X = 18;
    public static final int SLOT_PITCH_Y = 22;

    private final ResourceLocation id;
    private final int count;
    private final int columns;
    private final int offsetX;
    private final int offsetY;
    private final int order;
    private final int borderColor;
    private final int fillColor;
    private final int hoverBorderColor;
    private final int hoverFillColor;
    @Nullable
    private final ResourceLocation texture;
    private final String nameKey;
    private final String descriptionKey;

    private WeaponModSlotGroup(Builder b) {
        this.id = b.id;
        this.count = b.count;
        this.columns = b.columns;
        this.offsetX = b.offsetX;
        this.offsetY = b.offsetY;
        this.order = b.order;
        this.borderColor = b.borderColor;
        this.fillColor = b.fillColor;
        this.hoverBorderColor = b.hoverBorderColor;
        this.hoverFillColor = b.hoverFillColor;
        this.texture = b.texture;
        this.nameKey = b.nameKey;
        this.descriptionKey = b.descriptionKey;
    }

    public static Builder builder(ResourceLocation id, int count) {
        return new Builder(id, count);
    }

    public ResourceLocation id() {
        return this.id;
    }

    public int count() {
        return this.count;
    }

    public int columns() {
        return this.columns;
    }

    public int offsetX() {
        return this.offsetX;
    }

    public int offsetY() {
        return this.offsetY;
    }

    /** 排序权（小在前，同权按 id 字典序）。 */
    public int order() {
        return this.order;
    }

    public int borderColor() {
        return this.borderColor;
    }

    public int fillColor() {
        return this.fillColor;
    }

    public int hoverBorderColor() {
        return this.hoverBorderColor;
    }

    public int hoverFillColor() {
        return this.hoverFillColor;
    }

    /**
     * 槽框内部可选底图的完整纹理路径（如 {@code modid:textures/slot/example.png}）；
     * {@code null} 表示仅用 {@link #fillColor()}。底图按原图完整区域缩放到槽内 18×18 内区绘制，
     * 外框与悬停边框仍由颜色字段控制。
     */
    @Nullable
    public ResourceLocation texture() {
        return this.texture;
    }

    /** 空槽 tooltip 第一行（槽名）的语言键或文字键。 */
    public String nameKey() {
        return this.nameKey;
    }

    /** 空槽 tooltip 第二行（说明）的语言键。 */
    public String descriptionKey() {
        return this.descriptionKey;
    }

    /** 定义全等（id、数量、布局、视觉、文案全部字段一致）；用于重复注册的幂等判定。 */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof WeaponModSlotGroup that)) {
            return false;
        }
        return this.count == that.count
                && this.columns == that.columns
                && this.offsetX == that.offsetX
                && this.offsetY == that.offsetY
                && this.order == that.order
                && this.borderColor == that.borderColor
                && this.fillColor == that.fillColor
                && this.hoverBorderColor == that.hoverBorderColor
                && this.hoverFillColor == that.hoverFillColor
                && this.nameKey.equals(that.nameKey)
                && this.descriptionKey.equals(that.descriptionKey)
                && Objects.equals(this.id, that.id)
                && Objects.equals(this.texture, that.texture);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id, this.count, this.columns, this.offsetX, this.offsetY, this.order,
                this.borderColor, this.fillColor, this.hoverBorderColor, this.hoverFillColor,
                this.texture, this.nameKey, this.descriptionKey);
    }

    /**
     * 两份定义逐字段差异摘要（用于重复 id 冲突诊断）；完全一致时返回空串。
     * 格式如 {@code count(已注册=8, 本次=7), borderColor(已注册=#FFB08D45, 本次=#FF000000)}。
     */
    public static String describeDifferences(WeaponModSlotGroup registered, WeaponModSlotGroup incoming) {
        StringBuilder out = new StringBuilder();
        appendDiff(out, "count", registered.count, incoming.count);
        appendDiff(out, "columns", registered.columns, incoming.columns);
        appendDiff(out, "offsetX", registered.offsetX, incoming.offsetX);
        appendDiff(out, "offsetY", registered.offsetY, incoming.offsetY);
        appendDiff(out, "order", registered.order, incoming.order);
        appendDiff(out, "borderColor", colorHex(registered.borderColor), colorHex(incoming.borderColor));
        appendDiff(out, "fillColor", colorHex(registered.fillColor), colorHex(incoming.fillColor));
        appendDiff(out, "hoverBorderColor", colorHex(registered.hoverBorderColor), colorHex(incoming.hoverBorderColor));
        appendDiff(out, "hoverFillColor", colorHex(registered.hoverFillColor), colorHex(incoming.hoverFillColor));
        appendDiff(out, "texture", String.valueOf(registered.texture), String.valueOf(incoming.texture));
        appendDiff(out, "nameKey", registered.nameKey, incoming.nameKey);
        appendDiff(out, "descriptionKey", registered.descriptionKey, incoming.descriptionKey);
        return out.toString();
    }

    private static void appendDiff(StringBuilder out, String field, Object registered, Object incoming) {
        if (Objects.equals(registered, incoming)) {
            return;
        }
        if (out.length() > 0) {
            out.append(", ");
        }
        out.append(field).append("(已注册=").append(registered).append(", 本次=").append(incoming).append(')');
    }

    /** 组内第 {@code index} 格相对普通槽网格原点的 X 偏移。 */
    public int xOf(int index) {
        return this.offsetX + (index % this.columns) * SLOT_PITCH_X;
    }

    /** 组内第 {@code index} 格相对普通槽网格原点的 Y 偏移。 */
    public int yOf(int index) {
        return this.offsetY + (index / this.columns) * SLOT_PITCH_Y;
    }

    /** 序列化为数据包/网络同步共用的标准 JSON 对象（颜色为 {@code #AARRGGBB}）。 */
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("count", this.count);
        json.addProperty("columns", this.columns);
        json.addProperty("offsetX", this.offsetX);
        json.addProperty("offsetY", this.offsetY);
        json.addProperty("order", this.order);
        json.addProperty("borderColor", colorHex(this.borderColor));
        json.addProperty("fillColor", colorHex(this.fillColor));
        json.addProperty("hoverBorderColor", colorHex(this.hoverBorderColor));
        json.addProperty("hoverFillColor", colorHex(this.hoverFillColor));
        if (this.texture != null) {
            json.addProperty("texture", this.texture.toString());
        }
        json.addProperty("nameKey", this.nameKey);
        json.addProperty("descriptionKey", this.descriptionKey);
        return json;
    }

    private static String colorHex(int argb) {
        return String.format(Locale.ROOT, "#%08X", argb);
    }

    public static final class Builder {
        private final ResourceLocation id;
        private final int count;
        private int columns = 1;
        private int offsetX;
        private int offsetY;
        private int order = 1000;
        private int borderColor = 0xFFB08D45;
        private int fillColor = 0xFFF1E9D6;
        private int hoverBorderColor = 0xFFB8860B;
        private int hoverFillColor = 0xFFEAE0C4;
        @Nullable
        private ResourceLocation texture;
        private String nameKey = "";
        private String descriptionKey = "";

        private Builder(ResourceLocation id, int count) {
            this.id = Objects.requireNonNull(id, "id");
            if (count <= 0) {
                throw new IllegalArgumentException("slot group count must be positive");
            }
            this.count = count;
        }

        public Builder columns(int columns) {
            if (columns <= 0) {
                throw new IllegalArgumentException("columns must be positive");
            }
            this.columns = columns;
            return this;
        }

        public Builder offset(int x, int y) {
            this.offsetX = x;
            this.offsetY = y;
            return this;
        }

        public Builder order(int order) {
            this.order = order;
            return this;
        }

        public Builder colors(int border, int fill, int hoverBorder, int hoverFill) {
            this.borderColor = border;
            this.fillColor = fill;
            this.hoverBorderColor = hoverBorder;
            this.hoverFillColor = hoverFill;
            return this;
        }

        /**
         * 给槽框内部设置底图（资源路径应含 {@code textures/...png} 全路径，与 {@code GuiGraphics.blit} 一致）。
         * 底图不透明时会覆盖纯色内区；未设置或为 {@code null} 时继续画纯色。对同一组全部槽生效。
         */
        public Builder texture(@Nullable ResourceLocation texture) {
            this.texture = texture;
            return this;
        }

        public Builder tooltip(String nameKey, String descriptionKey) {
            this.nameKey = nameKey;
            this.descriptionKey = descriptionKey;
            return this;
        }

        public WeaponModSlotGroup build() {
            return new WeaponModSlotGroup(this);
        }
    }
}
