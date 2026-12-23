# 12 版本功能审计

2026-12-23，范围为本地工作树，包含尚未提交的迁移代码。下方矩阵保留对齐前的基线，HEAD 只标识审计起点。编译、容器和 OEI 测试记录见 [修复追踪表](VERSION_FIXES.md)。

## 对齐进度

后续发现和建议统一维护在 [战利品问题清单](LOOT_ISSUES.md)，包括绑定成功后仍会漏掉的条目和永久回退。

见 [1.20.1 Fabric 逐文件复核与三端对照](FABRIC_1_20_1_REVIEW.md)。绑定通过后仍需检查池内容和运行时注入。

**1.20.1 Fabric 已从 247/284 恢复到 284/284。** 当前共 5 个版本解析通过，7 个版本仍需对齐。原始失败清单保留为回归用例。

- 直接复制 1.20.1 Forge 的 LootRecursiveTemplateExpander、LootMatrixExpander 和 LootReferenceResolver，逐字节核对一致。AllDataLoader 与 LootBindingLoader 参考 1.21.1 Fabric，按 1.20.1 的资源管理器和 Loot API v2 适配。
- 清单补齐 CommonEvents 入口。DataPackContents.reload 开始时读取生效资源，LootTableEvents.MODIFY 构建目标池，ALL_LOADED 补充转换预览。配方只在 RecipeManager.apply 尾部注入。内置 packs 和绑定注入共用 enableLootAdditionsAndPacks 开关。
- 移除旧木工和牧羊人生成器、LootEvaluationContext 与 7 个只有注释的文件。保留 Fabric 专用的配方和预览访问器。同步非正表权重过滤、同步槽、种子列表和群系列表读取。
- 独立 JDK 17 编译了 23 个主源码文件。使用游戏的 LifecycledResourceManagerImpl 和 DirectoryResourcePack 读取按正式生成流程小写化的资源，经 AllDataLoader 加载，检查了 284 个目标、5,611 个组实例及原 37 个失败目标。高优先级资源覆盖、无效引用保留原绑定与物品表、移除覆盖后恢复均通过。测试入口在本地 workspace/feature-audit/1.20.1-fabric/ReloadCheck.java。
- 尚未运行 Fabric Loader 和 Mixin。实机应检查普通表、用户覆盖表、同步槽、种子包、预览表、配方开关及 /reload 后是否重复注入。

## 先解决配置解析

用当前共享 JS 为六个游戏版本分别生成资源。每个版本得到 84 份池文件、726 个原始键、11 份绑定文件和 284 个不同目标。四个工程能链接全部目标。其余八个工程在相同的 37 个目标上遇到缺失引用，约占 13%。其中 7 个目标在 minecraft 命名空间，30 个来自其他命名空间。见 [目标、配置键、首个缺失引用及来源文件](LOOT_BINDING_FAILURES.tsv)。

这次统计的是解析异常。实际世界里哪些表存在、是否已经部分注入、原表是否被覆盖以及最终能开出什么物品，都需要另测。通过解析也不能排除某些条目被静默忽略。

| 工程 | HEAD | 加载与解析 | 无异常目标 | 数量上下限 | 加权条件 | 转换预览入口 |
| --- | --- | --- | ---: | --- | --- | --- |
| 1.20.1 Fabric | ceeb79e | 模组扫描，旧解析，预建池 | 247/284 | 独立继承 | 原版时间 | 服务器启动 |
| 1.20.1 Forge | 9904566 | 资源重载，完整编译 | 284/284 | 独立继承 | 同步槽 | 生成器已注释 |
| 1.21.1 Fabric | 1b98e8f | 资源重载，完整编译 | 284/284 | 独立继承 | 同步槽 | MODIFY 注册 |
| 1.21.1 NeoForge | 8830319 | 资源重载，完整编译 | 284/284 | 独立继承 | 同步槽 | 生成器已注释 |
| 1.21.11 Fabric | 601e0f8 | 模组扫描，旧解析 | 247/284 | 旧算法 | 同步槽 | 未见 init 调用 |
| 1.21.11 NeoForge | 8539b62 | 模组扫描，旧解析 | 247/284 | 旧算法 | 同步槽 | 服务器注入 |
| 26.1.2 Fabric | e8836d7 | 模组扫描，旧解析 | 247/284 | 独立继承 | 同步槽 | 未见 init 调用 |
| 26.1.2 NeoForge | 37717af | 模组扫描，MixedDataResolver | 247/284 | 独立继承 | 同步槽 | 服务器注入 |
| 26.2 Fabric | eb57a23 | 模组扫描，旧解析 | 247/284 | 独立继承 | 同步槽 | 未见 init 调用 |
| 26.2 NeoForge | 3113d04 | 模组扫描，MixedDataResolver | 247/284 | 独立继承 | 同步槽 | 服务器注入 |
| 26.3 Fabric | a618802 | 资源重载，完整编译 | 284/284 | 独立继承 | 同步槽 | MODIFY 注册 |
| 26.3 NeoForge | 0ad72f6 | 模组扫描，旧解析 | 247/284 | 独立继承 | 同步槽 | 服务器注入 |

“完整编译”指运行时配置编译步骤，与 Gradle 构建状态无关。“旧解析”使用 LootEvaluationContext。转换预览指 convertible 战利品表，和工作台转换配方分开检查。存在入口不保证预览目标实际注册成功。

### 37 条失败的来源

- **24 条木工相关绑定**。首个缺失键为 carpenter_oak 和 carpenter_jungle 各 7 条、carpenter_cherry 5 条、carpenter_dark_oak 3 条、carpenter_acacia 2 条。旧 CarpenterLootGenerator 读取 carpenterBiomes，当前原始注册表已无此键。检查 [木工模板](../resources/1constants/structure/0village/0room/village_carpenter.js) 的 output 和参数替换。
- **13 条村庄住宅绑定**。首个缺失键为 loot_village_plains_house 5 条、loot_village_desert_house 和 loot_village_taiga_house 各 3 条、loot_village_snowy_house 2 条。检查 [村庄矩阵](../resources/1constants/structure/0village/0vanilla/) 的生成键。以上按首个异常分组，修复后应重跑全部目标。
- [生成器](../tools/python_util/loot_convert.py) 的 convert_js_to_dict 保留矩阵和递归调用，由 Java 展开。当前生成结果含 24 个 matrixType 和 31 个 output 字段。部分旧 generated 快照中只有 83 个池文件且没有这两类字段，因此过去的启动结果不能证明新资源兼容。

## 模块差异与迁移边界

| 模块 | 审计结论 | 对齐要求 |
| --- | --- | --- |
| AllDataLoader / DatapackLoader | 四个完整工程经 ResourceManager 读取生效资源并按资源 ID 排序，带 packs 注册与战利品总开关。另八个扫描模组文件，缺同等入口。 | 用同路径覆盖、不同文件重复键、移除数据包和错误配置分别验证。资源优先级与逻辑键冲突是两件事。 |
| 模板、矩阵、引用 | 四个工程均按 LootRecursiveTemplateExpander → LootMatrixExpander → LootReferenceResolver 顺序处理。矩阵实现相同，递归模板支持别名与循环检测。旧解析器能解部分引用，没有这条完整流程。 | 迁移三个纯 Gson 类及入口。确认木工、牧羊人由新配置覆盖后再退出旧生成器，避免双重生成。 |
| LootBindingLoader | 四个工程先构建局部映射，成功后 replaceBindings。旧逻辑先 clear 再 collectBindings。1.20.1 Fabric 还会 commitAllBindings 并缓存 PENDING_POOLS。 | 失败时保留前一次成功绑定。单独检查物品统一表的清空时机，绑定发布成功不代表所有缓存都原子更新。 |
| InjectFinalPools | 各版本已有非正组权重和物品比例过滤。1.20.1 Fabric 的表级权重直接累计，缺其他版本的非正值跳过；matchTime 使用原版 TimeCheck。 | 对齐表级权重及 SynchronizedSlotCondition，验证同次抽取只命中预期区间。 |
| 数量继承 | 两个 1.21.11 分支仍依赖 item.min 与 item.max 同时存在，单独指定 min 可能丢失。 | 测组范围 2–5、物品只写 min=4，预期 4–5。另测只写 max、缺省、非法区间。 |
| 种子包 | 四个工程在链接时展开 seed_types，八个旧分支在运行时按 seed_type_key 查表。26.3 Fabric 还识别新版 type 字段。 | 连同 FillSeedBundleFunction 的序列化和反序列化一起迁移。保留 26.3 的 type 分支，分别测 function 与 type。 |
| AllLevelModel / 物品附加数据 | Fabric 和 1.20.1 Forge 有 nbt，1.21.1 与 1.21.11 NeoForge 兼有 nbt、components，26.x NeoForge 使用 components。部分注入路径只见字段复制。 | 字段存在不能证明最终生效。用带自定义数据的实际物品验证，不要用旧版 DTO 覆盖新版组件。 |
| 物品统一与配方 | 12 个工作树均接入 ItemLookup、缓存复核和方块回退。直接配方、JSON、虚拟包和资源管理器入口不同。1.20.1 Fabric 在 RecipeManager.apply 尾部及服务器启动各调用一次。 | 保留不同 API。验证首次启动、重载、配置开关、预览表与重复 ID。1.20.1 Fabric 的双入口需测幂等性，不据此判定重复产物。 |
| 事件 / Mixin | 1.20.1 Forge 对普通表走事件，自定义表在 freeze 前注入。Fabric 使用 LootTableEvents，较新 NeoForge 还通过虚拟包提供配方。 | 不跨加载器复制冻结钩子。验证内置和用户覆盖的表各注入一次，重载后客户端同步。 |

## 实施次序与验收

1. 先做 **1.20.1 Fabric**。以同版本 Forge 的业务规则为基准，参考 [1.21.1 Fabric 的加载器](../projects/1.21.1-fabric/src/main/java/com/zibura/better_loot_zibura/loot/util/AllDataLoader.java) 接入资源生命周期。保留 Loot API v2、NBT 和预览能力。先恢复 284/284，再检查世界数据包覆盖及非正权重。
2. **1.21.1 双端**保留现有编译器，作为回归对照。核实 NeoForge 预览开关是否仍应公开。**1.21.11 双端**补数量继承及编译链，Fabric 还需真实依赖的完整构建。
3. **26.1.2 与 26.2 双端**按加载器分别迁移。**26.3 NeoForge**对照 26.3 Fabric 的新版格式和 NeoForge 自身的虚拟包，保留 type 与组件处理。
4. 每组验收均需重新生成当前 JS，确认 37 条旧失败消失、原 247 条无回退。再检查有效池数量、条件、数量、种子包与容器。输入发生变化时重新计算目标集合，不把 284 固定为长期要求。

## 检验方法与限制

隔离目录为本地 workspace/feature-audit。调用 loot_convert.process_folder 和 apply_convert.process_apply_folder，按版本分别生成池，按目标键合并绑定。使用各工作树的 Java 解析类，完整路径依次展开模板、矩阵并逐目标调用 link。旧路径先注册原始池，运行 CarpenterLootGenerator 和 ShepherdLootGenerator，再按绑定逐层调用 resolveContent 与 resolveGroupList。每个目标记录首次异常，结果保存在各工程的 test/result.tsv。1.21.11 Fabric 的纯 Java 解析类可独立编译。

此检查没有启动游戏、合并外部数据包、实例化最终 LootPool 或抽取掉落。两个路径统计的是各自能否完成配置解析，不比较最终池内容是否相同。原有暂存内容和未提交修改均保留。
