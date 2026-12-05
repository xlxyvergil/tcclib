package com.xlxyvergil.tcclib.registry;

import java.util.function.UnaryOperator;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Rarity;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

/**
 * 枚举扩展代理的<b>唯一</b>存放处，与 {@code META-INF/enumextensions.json} 一一对应。
 *
 * <p>为什么单独一个类：FML 在 {@code net.minecraft.world.item.Rarity} 的 {@code <clinit>} 里
 * 生成代码读取本类的静态字段，也就是说本类的初始化是<b>被 Rarity 的初始化触发</b>的。
 * 如果代理字段和 {@code RIFT = proxy.getValue()} 放在同一个类里，那个值字段会在注入完成
 * <b>之前</b>就被赋成 {@code null} 并永久缓存。把代理拆出来以后，取值类
 * {@link LibRarities} 只会在注入完成后才被初始化（它自己还会再强制触发一次 Rarity 初始化）。</p>
 *
 * <p>本类的 {@code <clinit>} 只允许做一件事：构造 {@link EnumProxy}。不要在这里读
 * {@code Rarity} 的任何常量，否则会与 Rarity 的类初始化形成环。</p>
 *
 * <p>新增档位的三步：此处加一个 public static final 字段 → {@code enumextensions.json}
 * 加一条 {@code class}/{@code field} 指向它的声明 → {@link LibRarities} 里加 id 与取值。
 * 构造参数必须与 {@code Rarity(int, String, UnaryOperator&lt;Style&gt;)} 逐位对应。</p>
 *
 * <p><b>JSON 里 {@code name} 的规则</b>（FML 4.0.43 实测，改错会在 pre-loading 阶段直接崩服）：
 * 它是被生成的枚举<b>常量字段名</b>，必须「小写后以 modid 开头」且「是合法 Java 标识符」。
 * 也就是说写 {@code tcclib_rift} 合法，写 {@code tcclib:rift} 会报
 * {@code Enum constant name ... is invalid}（冒号不是标识符字符）；
 * 而带 {@code modid:} 前缀的写法在旧版 FML 上报的是 {@code must be prefixed with the mod ID}。
 * 真正的序列化名（{@code getSerializedName()}）来自构造参数里的那个字符串，两者不要搞混。</p>
 */
public final class LibRarityProxies {

    /**
     * 裂隙（紫色）。
     *
     * <p>参数逐位对应 {@code Rarity(int id, String name, UnaryOperator<Style> styleModifier)}：</p>
     * <ul>
     *   <li>{@code -1}：占位 id，避开原版 COMMON(0)~EPIC(3)；真实 id 由 FML 在扩展时分配</li>
     *   <li>{@code "tcclib:rift"}：序列化名（{@code getSerializedName()}），这一位是构造参数、不受 FML 校验，
     *       所以允许带命名空间；受校验的是 {@code enumextensions.json} 的 {@code name}（常量字段名），
     *       规则见本类第 22-24 行「新增档位三步」的补充说明</li>
     *   <li>颜色算子：原版稀有度行的着色兜底；本库实际显示整行语言文本</li>
     * </ul>
     */
    public static final EnumProxy<Rarity> RIFT_PROXY = new EnumProxy<>(Rarity.class,
            -1,
            "tcclib:rift",
            (UnaryOperator<Style>) style -> style.withColor(ChatFormatting.LIGHT_PURPLE));

    /** 裂隙·传承（青色，旧版词条沿用）。参数含义同 {@link #RIFT_PROXY}。 */
    public static final EnumProxy<Rarity> RIFT_LEGACY_PROXY = new EnumProxy<>(Rarity.class,
            -2,
            "tcclib:rift_legacy",
            (UnaryOperator<Style>) style -> style.withColor(ChatFormatting.AQUA));

    private LibRarityProxies() {}
}
