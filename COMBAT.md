# XLVLib 0.5.1 战斗接口

入口包：`com.xlxyvergil.xlvlib.combat`。只需要强制扣血时，无需注册规则。

## 直接削减生命

```java
DirectHealthDamage.strike(owner, target, amount);
```

在服务端主线程调用，双方必须同世界、存活且不同。调用方负责阵营、玩家、女仆等过滤，以及基础数值换算。`snapshot(double)` 可将非正值、非有限值归零，并对超出 float 范围的有限正数限幅。

`strike` 不调用 `hurt`，不触发普通命中回调、常规护甲吸收、图腾或普通受击事件；仍执行已注册的减伤和冷却，实际扣血后登记攻击者、战斗记录，必要时调用死亡流程。若实体公开生命与原版同步值不一致，只通过实体自己的 setter 尝试写入，不保证支持第三方私有血池。

## 注册规则

在模组初始化时调用一次；不要在进服、每次装备或每次受伤时重复注册。规则按 ID 字典序执行，重复 ID 会抛异常。无规则时不会添加规则减伤，但护盾与独立门控仍生效。

```java
CombatRegistry.register("example:defense", new CombatRule() {
    @Override public float mitigate(LivingEntity target, DamageSource source, float amount) {
        return amount * 0.8F; // 示例：全体减伤 20%，返回伤害值而非比例
    }
});
```

- 普通受击：NeoForge 在原版格挡、无敌帧、护甲及魔法减伤后，于 `LivingDamageEvent.Pre` 的 LOWEST 阶段依次执行一次 `amplify`、`mitigate`、旧冷却与本库护盾，然后对剩余伤害结算本库吸血/溢疗，最后进入原版吸收与生命结算。前置事件归零或本库护盾全吸收不会触发吸血/溢疗；其基数为护甲及魔法减伤后、原版吸收前的剩余伤害与目标生命的较小值，并非最终生命损失。规则的 `amplify` / `mitigate` 同时作用于护盾：护盾直接扣除规则处理后的伤害，不再有独立的护盾减伤属性。全吸收时设置伤害为零，Pre 不可取消且 Post 仍派发，护甲耐久等前置副作用可能已经发生。不要再通过另一个事件重复减伤；其他同优先级 Pre 监听器的相对顺序可能影响结果。
- `LivingIncomingDamageEvent` 仍在格挡和帧裁剪之前派发，不再包含本库 normal/护盾调整；本库 StackEffectHandler、OwnerEffectHandler、BowImpact、ComboCombat 等现有监听器及第三方监听器仍在原时机执行，可能对后来被格挡、帧拒绝或护盾吸收的命中产生副作用。弓箭 Post 监听器在零伤 Post 时仍可能执行命中后效果；外部模组覆盖 `actuallyHurt`、嵌套伤害及 Mixin 交互需另行验证。
- 外部直接写低生命、同步生命写入和 `strike`：只走 `mitigate` 与旧冷却，`source` 为 null，不扣护盾；在扣血放通处先检查 `ShieldEngine.blocksHealthDamage`，实际护盾大于 0 或门控期间阻止生命下降且不扣盾，无盾无门控才放行。普通扣血与读档写入有单次标记，不重复结算；管理写 `HealthWriteScope.setHealthManaged(entity, value)` 与存档标记写绕过该门控。外部未标记的直接写血无法区分管理行为和伤害。不要在减伤函数中再次修改目标生命。
- `cooldownTicks`：取各规则最大值，按目标 UUID 共享窗口。无冷却返回 0；取消或完全吸收的普通命中不会启动窗口。
- `afterDamage`：服务端 `LivingEntity.hurt` 成功返回、生命净下降且目标仍存活时通知，排除标准状态效果 tick。每段独立，不按弹丸或 tick 合并。回调仍须自行校验责任实体、投射物、药水、目标及装备。不要在回调中无条件再次调用 `hurt`。
