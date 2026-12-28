# TCCLib 0.5.2 战斗接口

入口包：`com.xlxyvergil.tcclib.combat`。只需要强制扣血时，无需注册规则。

## 直接削减生命

```java
DirectHealthDamage.strike(owner, target, amount);
```

在服务端主线程调用，双方必须同世界、存活且不同。调用方负责阵营、玩家、女仆等过滤，以及基础数值换算。`snapshot(double)` 可将非正值、非有限值归零，并对超出 float 范围的有限正数限幅。

`strike` 不调用 `hurt`，不触发普通命中回调、常规护甲吸收、图腾或普通受击事件；仍执行已注册的减伤和冷却，实际扣血后登记攻击者、战斗记录，必要时调用死亡流程。若实体公开生命与原版同步值不一致，只通过实体自己的 setter 尝试写入，不保证支持第三方私有血池。

## 注册规则

在模组初始化时调用一次；不要在进服、每次装备或每次受伤时重复注册。规则按 ID 字典序执行，重复 ID 会抛异常。无规则时不改变常规结算。

```java
CombatRegistry.register("example:defense", new CombatRule() {
    @Override public float mitigate(LivingEntity target, DamageSource source, float amount) {
        return amount * 0.8F; // 示例：全体减伤 20%，返回伤害值而非比例
    }
});
```

- 普通受击：先依次 `amplify`，再依次 `mitigate`。不要再通过另一个事件重复减伤。Forge 1.20.1 在 LivingHurtEvent NORMAL 计算，LivingDamageEvent NORMAL 检查冷却；NeoForge 1.21.1 在 LivingIncomingDamageEvent NORMAL 依次处理。
- 外部直接写低生命和 `strike`：只走 `mitigate` 与冷却，`source` 为 null。普通扣血与读档写入有单次标记，不重复结算。不要在减伤函数中再次修改目标生命。
- `cooldownTicks`：取各规则最大值，按目标 UUID 共享窗口。无冷却返回 0；取消或完全吸收的普通命中不会启动窗口。
- `afterDamage`：服务端 `LivingEntity.hurt` 成功返回、生命净下降且目标仍存活时通知，排除标准状态效果 tick。每段独立，不按弹丸或 tick 合并。回调仍须自行校验责任实体、投射物、药水、目标及装备。不要在回调中无条件再次调用 `hurt`。
