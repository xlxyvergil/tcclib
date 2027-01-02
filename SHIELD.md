# 通用护盾

护盾在服务端判定，使用原版 Minecraft 伤害单位，独立于生命和原版吸收。容量默认为 0（无盾）。不包含过载、毒素绕盾或其他阵营专属规则。

属性：`xlvlib:shield_capacity`（默认 0）、`shield_regen_multiplier`（1）、`shield_regen_delay`（1 秒）、`shield_break_extra_delay`（3 秒）。属性只在实际受击、恢复、读取时作为实时数值使用，不监听属性 Dirty 事件。护盾不再有单独的伤害减免属性：`CombatRule` 的 `amplify` / `mitigate` 会先作用于伤害，护盾直接承受规则处理后的伤害值。恢复速率为每秒 `(15 + 0.05 × 容量) × 恢复倍率`。普通命中刷新恢复等待，真实破盾后额外等待；回盾不结束门控。

护盾通过伤害事件在扣血前承受经过 combat 规则处理的伤害，不通过 Mixin 截取 `actuallyHurt` 或扣盾：Forge 使用 `LivingDamageEvent`（此时原版格挡、无敌帧、护甲、魔法减伤及金心吸收已完成）；NeoForge 使用 `LivingDamageEvent.Pre`（此时原版格挡、无敌帧、护甲、魔法减伤已完成，金心尚未扣除）。盾正时吸收整击；破盾时截断本击全部生命溢出，按上次门控后实际恢复峰值触发 7–50 tick 门控。手动设置、容量缩减均不触发破盾。扣血入口（正常写入、同步生命写入及 `DirectHealthDamage`）只做最终放行判断：存在实际护盾或门控无敌时阻止生命下降，否则放行；这些入口不扣盾。前置伤害取消不扣盾；护盾吸收后本次伤害归零，金心已消耗的资源不会恢复，第三方后置事件无法回滚盾伤。

```java
ShieldSnapshot snapshot = ShieldApi.snapshot(entity);
ShieldApi.setCurrent(entity, 20.0); // 管理设置，不增加恢复峰值
ShieldApi.add(entity, 5.0);         // 显式回复，增加的盾计入峰值
```

接口位于 `com.xlxyvergil.xlvlib.shield`，实体访问及修改须在服务端主线程；非有限数值拒绝。容量上升不会免费补盾。`setCurrent` 不计恢复峰值，因此仅由管理设置产生的盾即使被击破也可能没有门控；使用正向 `add` 表示回复。`ShieldListener` 提供 HIT、BREAK、REGEN、CAPACITY、MANUAL、GATE_END 和不可变前后快照，不得在监听回调中递归修改护盾。

本人 HUD 在快捷栏左侧、生命/护甲条上方显示 current / max，使用 `textures/gui/shield_*.png` 材质，门控期间切换金色/红色贴图；创造、旁观、F1、调试界面、无盾或未收到同步时隐藏。服务端只向本人发送小快照，恢复显示变动合并；其他模组 UI 仍可能重叠。客户端显示不用于服务端战斗判定。

实体持久数据保存当前盾、恢复峰值、耗尽标记和相对时钟；活跃恢复/等待实体经服务器 Tick 刷新，离开世界时按事件世界时间保存，不通过 `saveWithoutId` Mixin 刷新。死亡重生清空，非死亡迁移尝试保留状态。第三方未标记的生命 setter 无法区分伤害和管理写，管理写请使用 `HealthWriteScope.setHealthManaged`；任意第三方直接改写、后置副作用不保证事务回滚。
