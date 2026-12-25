# OEI 兼容与回归检查

容器规则和双向合成示例见 [转换配方指南](CRAFTING_GUIDE.md)。

2026-12-23，基准为 projects/1.20.1-forge 下的 Java 源码。以下类名均相对于 com.zibura.better_loot_zibura。其他版本的迁移与验证进度见 [各版本编译与实测](VERSION_AUDIT.md#各版本编译与实测)。

## 故障与证据

LINDENFELD v0.7.5，One Enough Item 1.0.8，森罗乐事：兼容 1.3.2。后者的 JAR 内置 data/oei/replacements/kaledelights_builtin.json。即使 config/oei/common.json 的默认规则为空，这些数据包规则依然生效。

- 映射到空气的原料包括 bakeries:tomato、vintagedelight:cucumber、rusticdelight:coffee_beans、rusticdelight:roasted_coffee_beans。
- 普通替换示例为 kaleidoscope_cookery:tomato → farmersdelight:tomato。不要把替换后的物品当作原 ID 再生成配方。
- OEI 在 ItemStack.forgeInit 的 HEAD 改写 item 和 delegate。注册表中保留原 ID。OEI 也扩展了 ItemStack.is 的判断，因此用 getItem() 做身份比较。
- Forge 1.20.1 的 Ingredient.of 会过滤空堆。ShapelessRecipe 仍按原料列表长度检查占用格数，但 StackedContents 会删除空 Ingredient。单格配方可由此变成一格任意输入。其他版本要重新核对其 Ingredient 和配方实现。

## Forge 1.20.1 配方注入时机

LINDENFELD 使用 OEI 1.0.8 和 KubeJS 2001.6.5-build.26。核对本地 JAR 字节码及启动日志后，发现两项约束。

- OEI 1.0.8 在 TagLoader.load 的 HEAD 处理 `tags/items`，本轮映射非空且没有临时映射时调用 beginReloadOverride。配方监听器传入回调的条件是 `recipe`，JsonReloadMixinHelper 调用该回调的条件却为 `recipes`，两者无法同时成立。日志中 14:09:05.858 启用 103 项临时映射，14:09:08.723 至 14:09:10.871 处理 KubeJS 配方，14:09:11.339 关闭临时映射。不要据此假设所有并发准备任务开始时都已有本轮映射。
- KubeJS 在 RecipeManager.apply 的 HEAD 注入。RecipesEventJS.instance 存在时调用 post 后取消原方法，普通 TAIL 钩子可能被跳过。不要把它作为该整合包唯一的注入入口。1.20.1 Forge 和 1.21.1 NeoForge 均已改用[虚拟配方包](VERSION_AUDIT.md#p1-转换配方重载风险)。其他版本分别核对。

### 虚拟配方包（1.20.1 Forge，已接入，待实测）

目标是让 KubeJS 能删除或编辑转换配方。旧版启动和同步事件晚于配方脚本，已移除。Forge 47.4.10 的隔离测试用 MultiPackResourceManager 和 scanDirectory 验证了内存资源、同路径高优先级覆盖、撤包恢复和下一轮内容切换。测试只扫描 JSON，没有运行配方反序列化或模组事件。

1. 注册低优先级资源包，让用户数据包可覆盖。按本轮资源管理器隔离候选快照，在 AllDataLoader 读完统一表后生成 JSON 快照，供 recipes 扫描。
2. 标签和配方的准备阶段可能并行。扫描配方文件时不要按旧映射永久排除候选。等到应用阶段再校验本轮物品身份。
3. 在普通无序配方顶层 conditions 内直接保存字符串 `source`、`target` 和可选 `container`。无需额外维护配方 ID 到候选的 Map。Forge RecipeManager.apply 和 KubeJS Forge 2001.6.5-build.26 的 RecipeForgeHelper.checkConditions 都调用 CraftingHelper.processConditions。自定义条件用 ItemLookup 验证全部原始 ID。
4. 实机验证条件触发时映射已生效、KubeJS 删除和修改能保留、同路径覆盖有效、特殊桶余物正确、撤销 OEI 规则后候选恢复。禁止在脚本执行后重新补入已删除的配方。其他加载器须另查条件接口。

## 1.21.1 NeoForge 单人兼容回归

2026-12-25，NeoForge 21.1.249、KubeJS 2101.7.2-build.377、OEI 1.0.10。测试脚本删除苹果加空桶的配方，修改牛奶桶反向产物。KubeJS 日志记录删除 1 条、修改 1 条、失败 0 条。移除脚本后配方总数从 2980 回到 2981。

测试包位于 `workspace/container-tests/1.21.1/oei/`。已有容器基础包时可单独加 `BLZ-oei-group-1.21.1.zip` 提供候选组。需要合并版和完整领料函数时，在临时世界启用 `BLZ-compat-1.21.1.zip`，再启用 `BLZ-oei-1.21.1.zip`。测试组为试炼钥匙、鹦鹉螺壳、燧石。前两者分别映射为空气和红砖。BLZ 每轮准备 40 个候选，启用规则后总配方数为 2975，连续两次重载保持不变，禁用规则后恢复至 2981。六条差值符合三种候选仅剩一种有效的预期。候选数和总配方数取自该实例，迁移时比较差值。

避免把回响碎片映射为空气。旧测试触发有序配方原料同步异常 `Empty ItemStack not allowed`，原版追溯指针使用该原料，堆栈未标明具体配方 ID。改用试炼钥匙后未复现。OEI 另有缓存临时文件缺失报错，本次仅验证运行时重载。

## 迁移时逐项检查

1. **loot/util/ItemLookup**。安全解析 ID，查询注册表，排除缺失和空气。创建真实物品堆，要求非空且物品身份与原始注册对象相同。移植时按目标版本选择注册表、Holder 或物品对象的身份比较方式。不要缓存跨重载的有效性，也无需硬依赖 OEI。
2. **ConvertibleRecipeHandler / ConvertibleRecipePack**。过滤和去重后至少需要两个候选。原料、产物或必要容器失效时跳过整个方向，避免只删掉一个槽。原生余物优先，特殊桶只在 BLZ 配方内补偿，详见[容器规则](CRAFTING_GUIDE.md#容器如何计算)。
3. **loot/unification/ItemUnificationSolver**。依序找首个有效候选，命中缓存也要复核。xxx_and_xxx_block 的方块候选全部无效时继续尝试单品。AllDataLoader 重载时清缓存。不要在初次读取 JSON 时就永久过滤候选。
4. **loot/util/InjectFinalPools**。解析引用、规范化 ID 后，在计算权重前剔除无效物品，构造 LootItem 前再检查。保留有意设置的空掉落和嵌套战利品表。其他版本还需搜索独立的 GLM、数据生成器和预览表路径。
5. **loot/function/FillSeedBundleFunction**。种子通过 resolveReference 间接验证，全部无效时不写入。检查目标版本改用组件后是否还走同一解析路径。
6. **时序**。分别在启动和重载后确认实际物品身份。1.20.1 Forge 在配方条件执行时检查原始 ID 和产物所需容器。确认临时映射切换到正式缓存后，已失效的原料仍不能参与转换。

## 验证记录与待测项

LINDENFELD 日志显示，注入发生在 OEI 临时映射启用后、正式缓存切换前。实测时应分别验证两阶段。注入日志不能证明实际掉落。合成结果见[实测记录](CRAFTING_GUIDE.md#实测记录)。

回归时分别测试无 OEI 和启用上述规则的实例。保持转换开关打开，确认一格圆石和其他无关物品不能换作物，正常同组物品仍可互换。验证瓶、碗、桶及同容器和跨容器互转的消耗与返还，禁用玻璃瓶时不得产生缺料配方。用可控战利品表分别测试首项失效、方块全部失效、所有候选失效、直接 ID 被禁用和种子包，确认有效候选权重、空掉落及嵌套表。冷启动和重载后各测一次。

### 条件字段隔离测试

使用 OEI 1.0.8 的 JsonReloadMixinHelper 和 OEIReplacementStrategy，手动开启 recipes 的 REPLACE 规则，逐字段测试普通替换和映射到空气。两种情况下，字符串 source、target、container、source_id 均保留原值。item、id、result、嵌套 item 和字符串数组元素会进入替换逻辑，严格检查可丢弃整条配方。正式 ingredients 和 result 同样可能触发丢弃，条件无法恢复已经被删除的 JSON。LINDENFELD 的 Default_Rules_data 为空，实验中的显式规则用于验证字段边界。
