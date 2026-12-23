# OEI 兼容与回归检查

容器规则和双向合成示例见 [转换配方指南](CRAFTING_GUIDE.md)。

2026-12-23，基准为 projects/1.20.1-forge 下的 Java 源码。以下类名均相对于 com.zibura.better_loot_zibura。其他版本的迁移与验证进度见 [跨版本修复追踪表](VERSION_FIXES.md)。

## 故障与证据

LINDENFELD v0.7.5，One Enough Item 1.0.8，森罗乐事：兼容 1.3.2。后者的 JAR 内置 data/oei/replacements/kaledelights_builtin.json。即使 config/oei/common.json 的默认规则为空，这些数据包规则依然生效。

- 映射到空气的原料包括 bakeries:tomato、vintagedelight:cucumber、rusticdelight:coffee_beans、rusticdelight:roasted_coffee_beans。
- 普通替换示例为 kaleidoscope_cookery:tomato → farmersdelight:tomato。不要把替换后的物品当作原 ID 再生成配方。
- OEI 在 ItemStack.forgeInit 的 HEAD 改写 item 和 delegate。注册表中保留原 ID。OEI 也扩展了 ItemStack.is 的判断，因此用 getItem() 做身份比较。
- Forge 1.20.1 的 Ingredient.of 会过滤空堆。ShapelessRecipe 仍按原料列表长度检查占用格数，但 StackedContents 会删除空 Ingredient。单格配方可由此变成一格任意输入。其他版本要重新核对其 Ingredient 和配方实现。

## 迁移时逐项检查

1. **loot/util/ItemLookup**。安全解析 ID，查询注册表，排除缺失和空气。创建真实物品堆，要求非空且物品身份与原始注册对象相同。移植时按目标版本选择注册表、Holder 或物品对象的身份比较方式。不要缓存跨重载的有效性，也无需硬依赖 OEI。
2. **loot/unification/ConvertibleRecipeHandler**。先过滤和去重，少于两项跳过。校验实际原料和输出。只根据输出的 hasCraftingRemainingItem() 和 getCraftingRemainingItem() 补一个容器原料，包括同容器互转。已声明容器却返回空堆时跳过整条配方。用通过检查的堆构造原料。原料无效就放弃整条配方，不能仅删掉一个槽。原料容器由 Forge 自动返还，不能手动再发一次。保留注册异常日志。
3. **loot/unification/ItemUnificationSolver**。依序找首个有效候选，命中缓存也要复核。xxx_and_xxx_block 的方块候选全部无效时继续尝试单品。AllDataLoader 重载时清缓存。不要在初次读取 JSON 时就永久过滤候选。
4. **loot/util/InjectFinalPools**。解析引用、规范化 ID 后，在计算权重前剔除无效物品，构造 LootItem 前再检查。保留有意设置的空掉落和嵌套战利品表。其他版本还需搜索独立的 GLM、数据生成器和预览表路径。
5. **loot/function/FillSeedBundleFunction**。种子通过 resolveReference 间接验证，全部无效时不写入。检查目标版本改用组件后是否还走同一解析路径。
6. **时序**。检查 OEI 临时映射和正式缓存覆盖的时段。1.20.1 Forge 只在 CommonEvents.onServerStarted 注入转换配方。单独执行 /reload 后是否保留或重建配方仍需测试。迁移时检查重载事件、重复注册及客户端同步。

## 验证记录与待测项

12 月 23 日的实例日志显示 Better Loot 2.2.3，enableRecipes 为 true。00:06:33 读取原始数据，00:06:34.255 OEI 启用 103 项临时映射，00:06:35.683 至 00:06:37.117 有 364 条 INJECTED 记录，00:06:40.151 切换缓存。注入次数不能证明具体物品已掉落。玩家确认工作台配方恢复正常。玩家随后确认 [容器回归测试](CRAFTING_GUIDE.md#实测记录) 全部通过。注册异常日志未单独触发验证。

回归时分别测试无 OEI 和启用上述规则的实例。保持转换开关打开，确认一格圆石和其他无关物品不能换作物，正常同组物品仍可互换。验证瓶、碗、桶及同容器和跨容器互转的消耗与返还，禁用玻璃瓶时不得产生缺料配方。用可控战利品表分别测试首项失效、方块全部失效、所有候选失效、直接 ID 被禁用和种子包，确认有效候选权重、空掉落及嵌套表。冷启动和重载后各测一次。
