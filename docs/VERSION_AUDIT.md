# 12 版本功能审计

## 对齐进度

5 个版本完成绑定解析，7 个版本仍需迁移。下表记录各端最近一次解析结果。共享 JS 修复后的三端复查和待测项见[问题清单](LOOT_ISSUES.md)，构建状态见[各版本编译与实测](#各版本编译与实测)。

1.20.1 Fabric 已从 247/284 恢复到 284/284。目录资源测试通过覆盖、无效绑定保留旧值和撤包恢复。单人加载与重载记录见下文。

### 1.20.1 Fabric 结构输入和条件回归

结构模组名单参照 1.20.1 Forge，文件按 Fabric 和游戏版本独立选取。2026-12-25 从 Modrinth 获取 22 个 Fabric 兼容发布文件，其中 Trek B0.6.2 为 Beta。核对 SHA-512 和 `fabric.mod.json` 的模组 ID。原版另取自 1.20.1 客户端。将基础战利品表及模组元数据放入 `resources/structure/1.20.1-fabric/<来源目录>/`，归属见 `resources/structure_mod_ids.json`。本地 JAR 与下载记录位于 `workspace/fabric-1201-inputs/mods/` 和同级 `sources.tsv`，不随 Git 分发。

`python -X utf8 tools/main.py --target 1.20.1-fabric` 生成成功。284 个绑定目标中 238 个找到对应原表，46 个未命中。新输出的 Java 绑定解析通过 284/284。绑定能解析不代表目标表在该版本存在。

池条件隔离测试使用 Minecraft 的条件解析和池构建代码，用计数器接收 Fabric Mixin 的加池调用。4 个有效样例均保留两池，11 个错误样例均只保留后续正常池。双端游戏内验证见下文。

### 1.20.1 Forge 群系条件

`better_loot_zibura:match_biome_registry` 接受单个字符串和非空数组，ID 和标签可混用，任一项匹配即可。保留单值字符串写法。隔离测试使用模拟群系持有者和注册表根键，已检查读写、匹配和非法输入。单个池内的条件解析失败时丢弃该池并记录目标，后续池继续处理。

双端临时世界启用 `workspace/container-tests/shared/BLZ-conditions.zip` 后，在原版平原执行 `/loot give @s loot blztest:conditions`。应得到苹果和木棍，不应得到钻石或绿宝石。测试包故意包含未知条件 `blztest:invalid`，应看到该池的错误日志。重载后复测并撤包。

Forge 存档确认得到苹果和木棍各 1 件。Fabric 首测掉落 2 件，之后因缺少条件包两次掉落 0 件。恢复该包并重载后绑定从 284 增至 285，连续两次各掉落 2 件。两端均记录了跳过非法条件池的预期错误。

## 配置解析

| 工程 | 审计基准提交 | 加载与解析 | 无异常目标 | 数量上下限 | 加权条件 | 转换预览入口 |
| --- | --- | --- | ---: | --- | --- | --- |
| 1.20.1 Fabric | 5d53661 | 资源重载，完整编译 | 284/284 | 独立继承 | 同步槽 | ALL_LOADED |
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

保留[37 条回归用例](LOOT_BINDING_FAILURES.tsv)供本地 ReloadCheck 和 LookupCheck 读取。解析成功不保证实际注入或掉落。

- **24 条木工相关绑定**。首个缺失键为 carpenter_oak 和 carpenter_jungle 各 7 条、carpenter_cherry 5 条、carpenter_dark_oak 3 条、carpenter_acacia 2 条。旧 CarpenterLootGenerator 读取 carpenterBiomes，当前原始注册表已无此键。检查 [木工模板](../resources/1constants/structure/0village/0room/village_carpenter.js) 的 output 和参数替换。
- **13 条村庄住宅绑定**。首个缺失键为 loot_village_plains_house 5 条、loot_village_desert_house 和 loot_village_taiga_house 各 3 条、loot_village_snowy_house 2 条。检查 [村庄矩阵](../resources/1constants/structure/0village/0vanilla/) 的生成键。以上按首个异常分组，修复后应重跑全部目标。
- [生成器](../tools/python_util/loot_convert.py) 的 convert_js_to_dict 保留矩阵和递归调用，由 Java 展开。当前生成结果含 24 个 matrixType 和 31 个 output 字段。部分旧 generated 快照中只有 83 个池文件且没有这两类字段，因此过去的启动结果不能证明新资源兼容。

## 模块差异与迁移边界

| 模块 | 审计结论 | 对齐要求 |
| --- | --- | --- |
| AllDataLoader / DatapackLoader | 完成对齐的工程经 ResourceManager 读取生效资源并按资源 ID 排序，带 packs 注册与战利品总开关。其余七个扫描模组文件，缺同等入口。 | 用同路径覆盖、不同文件重复键、移除数据包和错误配置分别验证。资源优先级与逻辑键冲突是两件事。 |
| 模板、矩阵、引用 | 完整实现按 LootRecursiveTemplateExpander → LootMatrixExpander → LootReferenceResolver 顺序处理。矩阵实现相同，递归模板支持别名与循环检测。旧解析器能解部分引用，没有这条完整流程。 | 迁移三个纯 Gson 类及入口。确认木工、牧羊人由新配置覆盖后再退出旧生成器，避免双重生成。 |
| LootBindingLoader | 完整实现先构建局部映射，成功后 replaceBindings。旧逻辑先 clear 再 collectBindings。| 失败时保留前一次成功绑定。单独检查物品统一表的清空时机，绑定发布成功不代表所有缓存都原子更新。 |
| InjectFinalPools | 各版本已有非正组权重和物品比例过滤。| 对齐表级权重及 SynchronizedSlotCondition，验证同次抽取只命中预期区间。 |
| 数量继承 | 两个 1.21.11 分支仍依赖 item.min 与 item.max 同时存在，单独指定 min 可能丢失。 | 测组范围 2–5、物品只写 min=4，预期 4–5。另测只写 max、缺省、非法区间。 |
| 种子包 | 完整实现在链接时展开 seed_types，七个旧分支在运行时按 seed_type_key 查表。26.3 Fabric 还识别新版 type 字段。 | 连同 FillSeedBundleFunction 的序列化和反序列化一起迁移。保留 26.3 的 type 分支，分别测 function 与 type。 |
| AllLevelModel / 物品附加数据 | Fabric 和 1.20.1 Forge 有 nbt，1.21.1 与 1.21.11 NeoForge 兼有 nbt、components，26.x NeoForge 使用 components。部分注入路径只见字段复制。 | 字段存在不能证明最终生效。用带自定义数据的实际物品验证，不要用旧版 DTO 覆盖新版组件。 |
| 物品统一与配方 | 12 个工作树均接入 ItemLookup、缓存复核和方块回退。直接配方、JSON、虚拟包和资源管理器入口不同。| 保留不同 API。验证首次启动、重载、配置开关、预览表与重复 ID。|
| 事件 / Mixin | 1.20.1 Forge 对普通表走事件，自定义表在 freeze 前注入。Fabric 使用 LootTableEvents，较新 NeoForge 还通过虚拟包提供配方。 | 不跨加载器复制冻结钩子。验证内置和用户覆盖的表各注入一次，重载后客户端同步。 |

## 实施次序与验收

1. 对照 1.20.1 Forge 与 1.21.1 NeoForge 的虚拟包行为，1.20.1 Fabric 已完成原生单人加载与重载回归。
2. **1.21.1 双端**保留现有编译器，作为回归对照。核实 NeoForge 预览开关是否仍应公开。**1.21.11 双端**补数量继承及编译链，Fabric 还需真实依赖的完整构建。
3. **26.1.2 与 26.2 双端**按加载器分别迁移。**26.3 NeoForge**对照 26.3 Fabric 的新版格式和 NeoForge 自身的虚拟包，保留 type 与组件处理。
4. 每组验收均需重新生成当前 JS，确认 37 条旧失败消失、原 247 条无回退。再检查有效池数量、条件、数量、种子包与容器。输入发生变化时重新计算目标集合，不把 284 固定为长期要求。

## 检验方法与限制

隔离目录为本地 workspace/feature-audit。调用 loot_convert.process_folder 和 apply_convert.process_apply_folder，按版本分别生成池，按目标键合并绑定。使用各工作树的 Java 解析类，完整路径依次展开模板、矩阵并逐目标调用 link。旧路径先注册原始池，运行 CarpenterLootGenerator 和 ShepherdLootGenerator，再按绑定逐层调用 resolveContent 与 resolveGroupList。每个目标记录首次异常，结果保存在各工程的 test/result.tsv。1.21.11 Fabric 的纯 Java 解析类可独立编译。

此检查没有启动游戏、合并外部数据包、实例化最终 LootPool 或抽取掉落。两个路径统计的是各自能否完成配置解析，不比较最终池内容是否相同。

## P1 转换配方重载风险

下表按当前工作树列出 12 端。统一表决定可用候选，注入入口决定何时把候选变成配方。测试包选择和实测状态见[版本表](#各版本编译与实测)。

| 版本 | 统一表读取 | 首次加载与重载时的配方入口 |
| --- | --- | --- |
| 1.20.1 Forge | 每轮资源重载开始时读取生效数据包 | 低优先级虚拟包提供无序配方 JSON，Forge 条件校验原始候选 |
| 1.21.1 NeoForge | 每轮资源重载开始时读取生效数据包 | 低优先级虚拟包提供无序配方 JSON，`neoforge:conditions` 校验原始候选 |
| 1.20.1 Fabric | `DataPackContents.reload` HEAD | 低优先级虚拟包提供无序配方 JSON，Fabric 资源条件校验原始候选 |
| 1.21.1 Fabric | `ReloadableRegistries.reload` HEAD | 低优先级虚拟包提供无序配方 JSON，Fabric 资源条件校验原始候选 |
| 1.21.11、26.1.2、26.2 Fabric | 初始化时扫描模组 | `RecipeManager.prepare` 中用 `Recipe.CODEC` 解析生成的配方，候选来自启动缓存 |
| 26.3 Fabric | `ReloadableServerRegistries.reload` HEAD | 在 `RegistryDataLoader.load` 前填充低优先级虚拟配方包 |
| 1.21.11、26.1.2、26.2、26.3 NeoForge | 初始化时扫描模组 | `AddPackFindersEvent` 注册虚拟包，由 `ConvertibleRecipePack` 用启动缓存提供配方资源 |

### Fabric 1.21.1 虚拟配方包

`DataPackContents.reload` 先调用 `ReloadableRegistries.reload`，后续才启动资源监听器。沿用后者的 HEAD 读取统一表和编译绑定，在配方扫描前填充本轮低优先级包的 `recipe/convertible/`。已移除 `RecipeManager.apply` 注入。Fabric 使用 `ResourceConditionType` 注册 `better_loot_zibura:valid_conversion`，以原始物品 ID 校验输入、产物和容器。分层 ID 见[合成指南](CRAFTING_GUIDE.md#转换配方-id)。

Java 21 主源码编译与 Fabric 结构资源生成通过。隔离测试使用本地 Yarn 类和 Fabric API，手动调用注册与重载入口。基础绑定 284 个，加入条件包后 285 个。七轮覆盖基础资源、六条测试转换、统一表切换、同 ID 金苹果覆盖、恢复、关闭配方和撤包。精简条件入口前另测四个合法条件和十二个非法条件，非法池均被跳过，后续池保留。

待 runClient 核对 Mixin 织入、实际合成与返桶。在主世界启用 `workspace/container-tests/shared/BLZ-conditions.zip`，执行 `/loot give @s loot blztest:conditions` 应只得到苹果和木棍各一个。每轮重载预期出现一次包含 `blztest:invalid` 的跳池错误。撤包后该错误应消失。

### Fabric 1.20.1 虚拟配方包

`VanillaDataPackProvider` 注册低优先级服务端包，独立于战利品开关。`DataPackContents.reload` 的 HEAD 读取本轮统一表，在发布新绑定前填充包内 `recipes/convertible/`。配方开关关闭时快照为空。已移除重载完成后的追加逻辑和 `RecipeManagerAccessor`，避免恢复脚本已删除的配方。

Fabric API 0.92.12 的资源条件在调用加载器 apply 前过滤 JSON。`fabric:load_conditions` 中的 `better_loot_zibura:valid_conversion` 使用原始 ID 校验输入、产物及容器。特殊桶原料使用专用组，返桶由 `ConversionBucketMixin` 处理。

Java 17 隔离测试使用 Fabric Loader 的 PackageAccessFixer 处理本地 Yarn 测试副本。基础 ZIP 中的 6 条转换经 AllDataLoader、资源扫描、条件判定和无序配方解析通过。同 ID 覆盖与恢复、空候选、关闭配方、错误容器、空气产物及特殊桶分组均已检查。

2026-12-25，Fabric runClient 未装 Polymorph。换回 1.20.1 基础包后，进世界和重载共 16 轮，每轮准备 6 条转换候选。日志确认返桶 Mixin 已织入，统一表和同 ID 配方覆盖包均已启用、重载并撤销。存档中有金苹果和牛奶桶。日志无法确认逐次合成及返桶数量。本机 KubeJS Fabric 是魔改版，本轮不纳入验收。独立服务器同步尚未实测。

### NeoForge 1.21.1 条件与通用测试包

与 Fabric 对齐，先读两类统一表并生成本轮配方，再发布绑定和统一表。非法条件只跳过当前池。外部条件统一使用 `customCondition`，时间槽由权重分配生成，自定义条件数组中任一解析失败即跳过整池。

Java 21 隔离环境用空模组列表启动原版注册表，手动注册配方条件。精简条件入口后通过 20 个池构建用例（4 个合法、16 个拒绝），检查后续正常池始终保留。直接读取四个通用 ZIP，通过基础六条配方、统一表切换、损坏 JSON 保留上轮候选和绑定、分层 ID 覆盖、撤销覆盖、关闭配方及撤包七轮检查。

此前单人回归早于分层 ID 和本轮条件修改。仍需在游戏内复测金苹果覆盖与恢复，以及主世界 `/loot give @s loot blztest:conditions` 仅得到苹果和木棍。隔离测试未执行实际掉落。

### Forge 1.20.1 与 NeoForge 1.21.1 同步时机

两端都在每轮读取完统一表后，为本轮资源管理器中的虚拟包生成配方。1.20.1 Forge 使用 `recipes/` 和 `conditions`，1.21.1 NeoForge 使用 `recipe/` 和 `neoforge:conditions`。统一采用[分层配方 ID](CRAFTING_GUIDE.md#转换配方-id)，允许高优先级数据包覆盖。启动和同步阶段不再补注入，以免恢复被 KubeJS 删除的配方。

NeoForge 21.1.248 通过 `NeoForgeRegistries.Keys.CONDITION_CODECS` 注册 `better_loot_zibura:valid_conversion`。隔离测试覆盖样例资源扫描、同名覆盖、撤包恢复、清空和条件字段编解码。runClient 已确认虚拟包注册和返桶 Mixin 织入。NeoForge 21.1.249 已完成 [OEI 和 KubeJS 单人兼容回归](OEI_MIGRATION.md#1211-neoforge-单人兼容回归)。

Forge 的入口选择还受 [KubeJS 接管和 OEI 映射时序](OEI_MIGRATION.md#forge-1201-配方注入时机)影响。按[重载验收](CRAFTING_GUIDE.md#转换配方重载验收)复测，未关闭的风险见[待办清单](LOOT_ISSUES.md)。

### 1.20.1 和 1.21.1 双端重载日志

正常加载时每端每轮输出两条 `[BetterLoot]` INFO。一条统计原始战利品池键数和编译后的绑定数，另一条 `Prepared … conversion candidates` 统计虚拟包生成的候选。绑定数不能用来推算实际注入的池数，候选数也可能因条件过滤、覆盖或脚本编辑而与最终配方数不同。

目录扫描和模板展开数量见 DEBUG。已移除目标抽样和逐池注入日志。排查失败时先查 WARN 和 ERROR，再用实际掉落或合成验证结果。

### 26.3 Fabric 条件与重载回归

基于 `e1658f0` 的工作树。每个服务端资源管理器独立打开低优先级的 `better_loot_zibura/conversion_recipes`。在 `ReloadableServerRegistries.reload` 入口读取统一表，检查物品、产物和容器后生成配方，绑定校验成功后发布数据。移除了包装资源管理器的 `RecipeManagerMixin`。同 ID 外部配方优先。关闭 `enableRecipes` 时发布空配方集。未验证后续监听器失败时的全局回滚。

池条件由生成器写入 `customCondition`，条件与物品函数均使用 26.3 原生 `type`。旧的 `condition` 和 `function` 写法不自动转换。非法条件记错并跳过所属池，外部配置不能覆盖内部的 `matchTime`。函数解码失败时跳过对应物品，保留其他有效物品，池中没有条目时跳过该池。组级自定义数据取 `group.nbt`。

JDK 25 隔离回归记录在本地 `workspace/feature-audit/26.3-fabric/sync/`。Gradle 离线构建使用隔离生成的 1066 个资源文件。原始键 726 个，284 个绑定均解析成功。

- 条件覆盖 4 个合法和 13 个非法样例，物品函数覆盖 2 个合法和 6 个非法样例，检查后续有效池仍可加载。
- 通过真实资源管理器检查同 ID 覆盖、撤包恢复、配方开关、绑定编译失败时保留旧绑定与物品候选和配方，切换候选及撤包后配方数 6 → 2 → 0。
- 原生配方解码通过共享容器组 6 条及 8 种特殊桶双向共 16 条。核对目标桶的空桶原料和来源桶的专用组。尚未进游戏验证 Mixin、实际掉落、容器返还和客户端同步。

## 各版本编译与实测

基准为 1.20.1 Forge 的 `13c30c0`（物品有效性与候选回退）和 `9904566`（按产物补容器）。其余 11 个工作树均已迁移这两项逻辑。分别检查 [OEI 机制](OEI_MIGRATION.md) 和 [合成规则](CRAFTING_GUIDE.md)。

| 版本 | 配方入口 | [测试资源](CRAFTING_GUIDE.md#一次启动完成合成回归) | 独立 Java 编译 | 游戏实测 |
| --- | --- | --- | --- | --- |
| 1.20.1 Fabric | 虚拟包 + Fabric 资源条件 | ZIP | 全部主源码通过，绑定 284/284 | 原生单人重载已测 |
| 1.20.1 Forge | 虚拟包 + Forge 条件 | ZIP | 主源码编译及资源扫描通过 | 旧版 0bee1cd 通过五项，新入口待复测 |
| 1.21.1 Fabric | 虚拟包 + Fabric 资源条件 | ZIP | 主源码及隔离重载通过，绑定 284/284 | 待单人实测 |
| 1.21.1 NeoForge | 虚拟包 + NeoForge 条件 | ZIP | 主源码编译及资源扫描通过 | [旧版单人回归已完成](CRAFTING_GUIDE.md#转换配方重载验收)，分层 ID 和条件待复测 |
| 1.21.11 Fabric | Recipe.CODEC | JAR | 核心接口检查通过，完整编译待验证 | 待测 |
| 1.21.11 NeoForge | 虚拟配方包 | JAR | 全部主源码通过 | 待测 |
| 26.1.2 Fabric | Recipe.CODEC | JAR | 全部主源码通过 | 待测 |
| 26.1.2 NeoForge | 虚拟配方包 | JAR | 全部主源码通过 | 待测 |
| 26.2 Fabric | Recipe.CODEC | JAR | 全部主源码通过 | 待测 |
| 26.2 NeoForge | 虚拟配方包 | JAR | 全部主源码通过 | 待测 |
| 26.3 Fabric | 虚拟配方包 | ZIP | Gradle 构建、条件、函数、配方解码与隔离重载通过 | 待测 |
| 26.3 NeoForge | 虚拟配方包 | JAR | 全部主源码通过 | 待测 |

### 验证范围

表中独立编译列记录原物品校验和容器迁移的验证范围。两端虚拟包验证范围见上文。1.21.11 Fabric 借用同版 NeoForge 映射类。各端需分别确认 `ConversionBucketMixin` 织入和返还结果。重载通过不代表特殊桶已通过。

- 使用本地游戏、加载器和依赖 JAR，以 JDK 17、21、25 执行 `javac -proc:none`。未执行完整 Gradle 构建、Mixin 注解处理、重映射或发布打包。独立编译记录位于本地 `workspace/version-check/<版本>/`。
- 1.21.11 Fabric 的项目声明原为 Yarn，源码使用 Mojang 命名。已切换到官方映射，修正 Java 21、游戏版本、战利品类型和收纳袋接口。现有缓存只有 Yarn 版 Fabric API。仅用 1.21.11 NeoForge 映射的游戏类检查配方、Mixin 和物品检测等 6 个源文件。发布前须用该 Fabric 工程的真实依赖重新执行 `compileJava` 和启动测试。
- 26.1.2 Fabric 已修正原有的 26.2 游戏版本限制。1.21.11、26.1.2、26.2 Fabric 已补上 `enableRecipes` 开关判断。
- 隔离测试使用模拟的物品查找结果，检查全部 12 个解析器的方块优先、首项无效、缓存失效后回退、全部无效。另将 9 个 JSON 工厂的标识符替换为字符串，核对无容器、桶、瓶、碗的原料格式及输出 ID。全部通过。此测试未启动注册表或游戏。
- 各版本仍需实测战利品、种子包、替换规则和重载行为。1.21.11 的原版剩余物接口以空堆表示无容器，单凭空堆无法区分无容器与被第三方清空，需特别验证。

### 下次公共修复

先确认问题位于共享 JS、Python 生成器还是加载器代码。记录基准提交及复现条件，按入口类型检查各版本。每个版本分别记录迁移、构建、实测和遗留问题。新增版本时复核资源读取路径、原料编码、容器接口和配方注入时机。
