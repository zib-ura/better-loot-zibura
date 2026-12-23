# 1.20.1 Fabric 逐文件复核

后续补查见 [问题清单](LOOT_ISSUES.md)。下文补组方案为隔离实验，复用已有组的行为差异和异名组合的最新建议以清单为准。

以 1.20.1 Forge 核对同版本业务行为，以 1.21.1 Fabric 核对同加载器的接入方式。以下使用本地工作树。三端都通过的行为也可能有问题。

## 三端共有的掉落缺口

用各端的 Java 展开器和 LootBindingLoader.parseGroups 处理共享资源。1.20.1 两端展开后的 JSON 完全一致。1.21.1 Fabric 仅 shipwreck_map、underwater_ruin_big、underwater_ruin_small 有地图标记 red_x 的命名空间差异。

| 每端结果 | 目标 | 池 | 解析出的组 | 组内物品条目 | 无物品的池 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 原始数据 | 284 | 2718 | 5611 | 68987 | 19 |
| 隔离副本补组 | 284 | 2718 | 5448 | 69169 | 0 |

相对 resources/1constants/structure 的两处位置直接把物品数组放到组数组的位置。解析器允许组缺少 items，导致每个物品变成一个空组。以下是物品筛选前的计数，箱子里的其他池仍可工作。

* minecraft/woodland_mansion.js 第 458 行的 common_cooking_equipment 影响原版、16 个 Repurposed Structures 和 1 个 Trek 目标，共 18 × 7 条。
* mod/t_and_t/pillager_outpost_food.js 第 73 行的 village_plains_dish 影响 kaisyn:outpost/common/food，共 56 条。

隔离试验给每个数组补一层含 groupName、groupWeight 为 1 和 items 的组，保留原抽取次数及森林条件。三端各只有上述 19 个目标变化。182 个空组变成 19 个有效组。正式 JS 未改，应用前需确认组权重和抽取意图。

### 物品统一引用

当前共享资源查不到下列 16 个 lootjs 键。1.20.1 Fabric 加载生成的统一表后，逐个调用 resolveReference 均返回 null。三端只自动拆分 X_and_X_block，同名规则无法覆盖异名组合。外部数据包可能补键。

~~~
bread_and_bread_crate       cheese_slice_and_cheese_block
cocoa_beans                 cocoa_beans_and_cocoa_beans_block
cooked_rice                 copper_ingot_and_copper_block
durian                      durian_flesh_and_durian_block
grapevine                   hamimelon_slice_and_hamimelon_block
iron_ingot_and_iron_block   kelp_and_dried_kelp_block
raw_squid_tentacles         sweet_berries
sweet_berry_pips            wheat_and_hay_block
~~~

组内共 197 次引用，正权重组中有 179 次，涉及 61 个目标。另有 38 个种子袋函数中的 27 个引用 grapevine 或 sweet_berry_pips。应核对 cocoabeans、sweetberry_pips 等已有键及异名组合的候选优先级。不能由引用次数推断实际掉落率。

## 接入顺序与逐文件结论

核对了 1.20.1 的游戏和 Fabric API v2 字节码。初始化后，资源包发现先于 DataPackContents.reload。入口同步编译绑定，然后游戏启动异步重载。战利品和配方各自依赖已编译数据，应避免依赖两个监听器之间的完成顺序。

| Java 文件 | 实际作用与成熟端差异 |
| --- | --- |
| better_loot_zibura | 初始化配置。fabric.mod.json 现将 CommonEvents 列为第二入口，原先事件入口漏挂。 |
| BetterLootConfig | 沿用 1.21.1 Fabric 的开关。启动读取，未提供热切换。 |
| CommonEvents | 注册两种条件和种子袋函数。使用 v2 MODIFY 与 ALL_LOADED，对应新版 Fabric 的事件接入。 |
| VanillaResourcePackProviderMixin | 按新版 Fabric 在发现资源包时加入内置目录。 |
| DatapackLoader | 检查 minecraft 或对应模组已加载及 pack.mcmeta，目录包强制启用且置顶。需实机核对同路径覆盖。 |
| DataPackContentsMixin | reload HEAD 读取本轮资源，对应新版 ReloadableRegistriesMixin。Forge 的事件和冻结点不可直接照搬。 |
| AllDataLoader | 临时表编译成功后发布。实测覆盖、非法引用保留旧值、撤包恢复通过。整个游戏重载失败时仍有风险，见下文。 |
| LootMatrixExpander | 矩阵展开，与 Forge 文件逐字节相同，参与三端快照测试。 |
| LootRecursiveTemplateExpander | 递归模板展开，与 Forge 文件逐字节相同，原先失败的 37 个目标已全部恢复。 |
| LootReferenceResolver | 引用解析，与 Forge 文件逐字节相同。允许物品对象混入组列表。 |
| LootBindingLoader | MODIFY 按目标查编译结果并解析组。三端目标相同，缺 items 的组仍会通过。 |
| AllLevelModel | 承载组与物品字段。当前 9 个 enchantChance 都为 0，未验证非零值生效，未见相应概率处理。 |
| InjectFinalPools | 直接向事件 builder 注入，移除旧的待处理列表，补齐组 NBT。与 Forge 一样，条件解析异常可能留下无条件池，函数异常可能丢失修饰。 |
| MatchBiomeRegistryCondition | 支持单值、数组和标签。当前 491 处都是单元素数组，Forge 单值读取不能证明多元素可用。 |
| SynchronizedSlotCondition | 用世界累计时间和 floorMod 对齐 Forge getGameTime，替换旧时间条件。仍需跨周期验证。 |
| FillSeedBundleFunction | 消费展开的 seed_types，额外抽取概率与两参考端一致为 0.5。缺键会缩小候选范围。 |
| ItemLookup | 配方与掉落使用有效物品检查，防止 OEI 的空气占位参与转换。实机通过记录仅来自 Forge。 |
| ItemUnificationSolver | 重建时清缓存，命中时复查有效性。更高优先级候选恢复后需重建才会重新排序。 |
| LootManagerAccessor | 核对 keyToValue、typeToIds 两字段，供预览表同步更新。 |
| ConvertibleLootTableGenerator | v2 ALL_LOADED 在战利品表重建后运行，独立开关，保留已有 ID。新版 Fabric 也有预览，Forge 对应入口未启用。 |
| RecipeManagerMixin | apply TAIL 单次注入，去掉启动时重复调用。Forge 在 ServerStartedEvent，新版 Fabric 在 JSON 解析前合并。 |
| RecipeManagerAccessor | 核对 recipes、recipesById 两个索引，生成后同步替换。 |
| ConvertibleRecipeHandler | 按产物补容器。两索引直接写入，同 ID 可能覆盖数据包配方，新版 Fabric 会避开已有 ID。 |

## 应优先验证的边界

1. 预放同 ID 自定义配方，检查首次加载和重载后两个索引是否均保留原配方。应在写入任一索引前统一判重。
2. 先成功加载 A，再加载能通过绑定编译但会使后续监听器失败的 B。核对旧游戏数据是否混用 B 的统一表。当前 HEAD 提前发布，多个 Map 的 clear 和 putAll 也无法保证整体原子性。
3. 关闭 enableLootAdditionsAndPacks，单独提供非法绑定。发现包和 MODIFY 受开关控制，入口编译仍可能报错。另测非法条件是否导致无条件掉落。

验证范围为 JDK 17 javac -proc:none 编译 23 个源文件、目录资源管理器测试、三端展开及组解析、字节码核对。测试输入按打包流程将资源路径转成小写。没有执行 Gradle 重映射、Mixin 实际织入、整合包启动、客户端同步或随机抽取。隔离测试使用 workspace/feature-audit 临时文件，未纳入发布包。
