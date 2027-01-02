package com.xlxyvergil.xlvlib.modding;

import javax.annotation.Nullable;

/**
 * 改装件 / 改装槽的极性（公共契约，两端通用，无客户端 import）。
 *
 * <p>枚举声明顺序即网络数值，只增不改：{@code none=0, madurai=1, vazarin=2, naramon=3, zenurik=4,
 * unairu=5, umbra=6}。JSON / NBT 使用稳定小写 id（{@link #id()}）；网络设置极性时只允许 1..6，
 * {@link #NONE} 只能表示「空」，永远不能作为设置目标。</p>
 */
public enum ModdingPolarity {

    NONE(0, "none"),
    MADURAI(1, "madurai"),
    VAZARIN(2, "vazarin"),
    NARAMON(3, "naramon"),
    ZENURIK(4, "zenurik"),
    UNAIRU(5, "unairu"),
    UMBRA(6, "umbra");

    /** 翻译键前缀：完整键为 {@code xlvlib.polarity.<id>}。 */
    public static final String TRANSLATION_KEY_PREFIX = "xlvlib.polarity.";

    /** 六种可选有效极性的数量（不含 {@link #NONE}）。 */
    public static final int SELECTABLE_COUNT = 6;

    private static final ModdingPolarity[] VALUES = values();

    private final int networkId;
    private final String id;
    private final String translationKey;

    ModdingPolarity(int networkId, String id) {
        this.networkId = networkId;
        this.id = id;
        this.translationKey = TRANSLATION_KEY_PREFIX + id;
    }

    /** 网络数值（0..6，只增不改）。 */
    public int networkId() {
        return this.networkId;
    }

    /** 稳定小写 id（用于 JSON / NBT 字符串）。 */
    public String id() {
        return this.id;
    }

    /** 翻译键 {@code xlvlib.polarity.<id>}。 */
    public String translationKey() {
        return this.translationKey;
    }

    /** 是否为「空 / 无极性」。 */
    public boolean isNone() {
        return this == NONE;
    }

    /** 是否为六种可设置的有效极性之一（{@code none} 返回 false，不能作为设置目标）。 */
    public boolean isSelectable() {
        return this != NONE;
    }

    /** 按网络数值反查；未知值（越界 / 负数）返回 {@code null}，绝不抛异常。 */
    @Nullable
    public static ModdingPolarity byNetworkId(int networkId) {
        for (ModdingPolarity polarity : VALUES) {
            if (polarity.networkId == networkId) {
                return polarity;
            }
        }
        return null;
    }

    /** 按稳定小写 id 精确反查；{@code null} / 未知 / 大小写不符返回 {@code null}。 */
    @Nullable
    public static ModdingPolarity byId(@Nullable String id) {
        if (id == null) {
            return null;
        }
        for (ModdingPolarity polarity : VALUES) {
            if (polarity.id.equals(id)) {
                return polarity;
            }
        }
        return null;
    }

    /** 解析网络「设置极性」目标值：只接受 1..6，其余（含 0=none）返回 {@code null}。 */
    @Nullable
    public static ModdingPolarity selectableByNetworkId(int networkId) {
        ModdingPolarity polarity = byNetworkId(networkId);
        return polarity != null && polarity.isSelectable() ? polarity : null;
    }
}
