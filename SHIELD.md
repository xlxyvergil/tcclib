# 通用护盾

护盾在服务端判定，使用原版 Minecraft 伤害单位，独立于生命和原版吸收。容量默认为 0（无盾）。不包含过载、毒素绕盾或其他阵营专属规则。

属性：`xlvlib:shield_capacity`（默认 0）、`shield_regen_multiplier`（1）、`shield_regen_delay`（1 秒）、`shield_break_extra_delay`（3 秒）。属性只在实际受击、恢复、读取时作为实时数值使用，不监听属性 Dirty 事件。护盾不再有单独的伤害减免属性：`CombatRule` 的 `amplify` / `mitigate` 会先作用于伤害，护盾直接承受规则处理后的伤害值。恢复速率为每秒 `(15 + 0.05 × 容量) × 恢复倍率`。普通命中刷新恢复等待，真实破盾后额外等待；回盾不结束门控。

NeoForge 普通伤害先经原版格挡、无敌帧裁剪及护甲和魔法减伤，在 `LivingDamageEvent.Pre` 的 LOWEST 阶段依次经 combat 规则和本库护盾，再进入原版吸收与生命结算。前置监听器将伤害归零时不扣盾；同优先级监听器的相对顺序仍可能影响结果。盾正时吸收整击；破盾时护盾归零。默认门控按当前 `xlvlib:shield_capacity` 最大护盾值计算，沿用原分段公式（0.33–2.5 秒，即 7–50 tick，封顶 50 tick），不再依赖恢复峰值；`ShieldMath.gateTicks(最大护盾容量)` 的边界与旧公式一致，`ShieldState.peak`、`ShieldMachine` 峰值更新及 `ShieldStorage` 的 `peak` 持久化已移除。`CombatRule` 的冷却命中判定先于护盾，冷却中仍按原规则不扣盾；`awaitingEquipment` 首 tick 路径保留原有不裁剪已存护盾值的处理，仅在按最大容量计算门控与恢复时间时使用当前属性。手动设置、容量缩减均不触发破盾。护甲耐久等前置副作用可能已经发生；护盾全吸收将 Pre 伤害置零而不取消事件，Post 仍会派发，第三方及弓箭 Post 监听器仍可能产生副作用，无法事务回滚。

破盾门控的恢复期规则：每次护盾从 >0 被打到 0 都把 `lastEmptyTick` 记为当前游戏时间（无论本次是否获得门控）；护盾本来就是 0 时继续受击不算新空盾，不更新时间点。首次破盾或旧存档没有上次空盾记录时允许门控；否则按破盾瞬间的实时属性计算理论回满时间：`S = shield_capacity` 最大值、`M = shield_regen_multiplier`、`D = shield_regen_delay`、`E = shield_break_extra_delay`，`regenPerSecond = (15 + 0.05 × S) × M`，`recoverySeconds = D + E + S / regenPerSecond`，`recoveryTicks = ceil(20 × recoverySeconds)`。仅当 `now - lastEmptyTick >= recoveryTicks` 才允许门控，否则视为恢复期内、不给予门控。`S <= 0` 或 `M <= 0` 时无法自然回满，除首次外不再允许门控；计算对非有限值、除零和溢出做保护，`recoveryTicks` 封顶 48 小时（3,456,000 tick）。

破盾溢出伤害：本次允许门控时，破盾一击的溢出伤害由门控挡住，最终生命伤害为 0（Warframe gate 语义）。恢复期内不允许门控时，护盾只吸收破盾前剩余护盾值，剩余伤害 `本次伤害 − 破盾前护盾值` 继续交给生命结算；恰好打空（伤害等于护盾）剩余为 0，护盾本来为 0 且无门控时返回全部伤害，门控生效期间受击全部挡住。`ShieldEngine.normalHit` 的返回值正确反映该剩余伤害给 Forge/NeoForge 伤害事件，不再对任意破盾都返回 0。

```java
ShieldSnapshot snapshot = ShieldApi.snapshot(entity);
ShieldApi.setCurrent(entity, 20.0); // 管理设置
ShieldApi.add(entity, 5.0);         // 显式回复
ShieldApi.setGateTicks(entity, 27); // 替换门控剩余时间为 now+27 tick（0–50）
ShieldApi.setGateSeconds(entity, 1.35); // 便捷：ceil(20 × 秒)，同样 clamp 到 50 tick
```

接口位于 `com.xlxyvergil.xlvlib.shield`，实体访问及修改须在服务端主线程；非有限数值拒绝。容量上升不会免费补盾。`ShieldApi.setGateTicks(LivingEntity, int ticks)` 将当前实体的门控剩余时间替换为 `now + ticks`（不是叠加），`ticks <= 0` 清除门控，上限为 `ShieldApi.MAX_GATE_TICKS` / `ShieldMath.MAX_GATE_TICKS`（50 tick）；`setGateSeconds(LivingEntity, double seconds)` 以 `ceil(20 × seconds)` 换算并同样 clamp（Catalyzing Shields 的 27 tick 可用 `setGateTicks(entity, 27)` 或 `setGateSeconds(entity, 1.35)`）。二者不修改护盾 current/capacity，不触发伤害或递归伤害事件，会持久化并通知监听器/同步：可见状态变化时发送 `GATE_SET`，之后到期按新时间发送 `GATE_END`。`setGateTicks` 可在任意 `ShieldListener` 回调（含 `BREAK`）内调用，不会抛 Recursive/IllegalStateException 或递归通知；回调返回后引擎会以有限轮次把最终门控状态补发给监听器与 HUD，避免死循环。仍不得在回调中调用 `setCurrent`/`add` 或造成伤害。

`ShieldListener` 提供 HIT、BREAK、BREAK_NO_GATE、REGEN、CAPACITY、MANUAL、GATE_SET、GATE_END 和不可变前后快照。`BREAK` 仅表示本次破盾实际获得门控；恢复期内未获得门控的破盾发 `BREAK_NO_GATE`，外部调用者据此区分，避免把门控错误补回来。`GATE_SET` 表示通过 API 修改了门控剩余时间（含清除）。示例：

```java
ShieldApi.addListener((entity, reason, before, after) -> {
    if (reason == ShieldListener.Reason.BREAK) {
        // 本次破盾实际获得了门控，可按需替换时长（例如 Catalyzing Shields）
        ShieldApi.setGateTicks(entity, 27);
    } else if (reason == ShieldListener.Reason.BREAK_NO_GATE) {
        // 恢复期内破盾，未获得门控：不要补门控，溢出伤害会继续进入生命结算
    }
});
```

本人 HUD 在快捷栏左侧、生命/护甲条上方显示 current / max，使用 `textures/gui/shield_*.png` 材质，门控期间切换金色/红色贴图；创造、旁观、F1、调试界面、无盾或未收到同步时隐藏。服务端只向本人发送小快照，恢复显示变动合并；其他模组 UI 仍可能重叠。客户端显示不用于服务端战斗判定。

实体持久数据保存当前盾、耗尽标记、上次受击与上次空盾的相对时间、门控剩余时间和相对时钟；`peak` 不再写入，旧 NBT 中的 `peak` 字段直接忽略，缺失 `hasEmpty` / `emptyAge` 的旧数据按首次破盾处理。`xlvlib_shield` 版本仍为 1，字段为 `current`、`depleted`、`hasHit`、`hitAge`、`hasEmpty`、`emptyAge`、`gateRemaining`；年龄以相对 tick 保存并封顶 48 小时（3,456,000 tick），不直接保存跨存档不稳定的绝对时间。活跃恢复/等待实体经服务器 Tick 刷新，离开世界时按事件世界时间保存，不通过 `saveWithoutId` Mixin 刷新。死亡重生清空，非死亡迁移尝试保留状态。第三方未标记的生命 setter 无法区分伤害和管理写，管理写请使用 `HealthWriteScope.setHealthManaged`；任意第三方直接改写、后置副作用不保证事务回滚。
