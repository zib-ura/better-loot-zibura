# Better Loot Zibura 开发上下文

继续本轮工作先看 [问题清单、方案与验收顺序](LOOT_ISSUES.md) 和 [逐目标引用明细](LOOT_REFERENCE_FINDINGS.tsv)。共享 JS 已修正并完成三端静态复查，旧空池补丁和引用明细仅作修复前对照。

对齐战利品加载逻辑前先看 [12 版本功能审计与进度](VERSION_AUDIT.md) 和 [37 条绑定回归用例](LOOT_BINDING_FAILURES.tsv)。1.20.1 Fabric 已恢复 284/284。不要用旧 generated 目录的测试结果代替当前共享 JS。

处理公共问题时，先核对 [跨版本修复追踪表](VERSION_FIXES.md)。按版本记录代码、编译和实机结果，保留各分支原有改动。

修改同类物品互转时，先看 [转换配方指南](CRAFTING_GUIDE.md)，其中列出了容器消耗、返还和双向测试方法。

跨版本迁移物品检测、转换配方和战利品时，先看 [OEI 兼容与回归检查](OEI_MIGRATION.md)。基准为 1.20.1 Forge 的本地源码，注意带上新增的 ItemLookup.java。

当前 Git 结构见 [开发与 Git 工作流](../Better-Loot-Zibura-Git-Workflow.md)。根目录跟踪 BLZ 的 workspace 分支，管理共享资源，projects 下 12 个版本各自独立克隆同一 BLZ 仓库中的同名版本分支。开发前分别检查目标仓库的 HEAD、暂存区及未提交内容。下方接管记录中的工作树、提交和文件状态仅代表当时情况。

2026-12-15 接管记录。当前重点为 resources 下的 JS。根仓库 HEAD 为 13bf5cd，projects 是独立 Git 工作树，实际基准包含本地未提交内容。每次开发前复查相关工作树，后续以用户确认的最新代码为准。

## 从玩法定位到文件

项目将原版和模组物品按结构、职业与环境分配到战利品表。工作区有两条需要配合的路径。Python 先对命中的原始表生成覆盖包，Java 再把配置中的内容加入目标表。排查空箱或重复掉落时，两条路径都要看。

1. 从 resources/2apply 找目标 ID。minecraft.js 用 Object.assign 将 minecraft:chests/abandoned_mineshaft 指向 loot_abandoned_mineshaft。注释中的 ancient_city 等没有通过这一行启用。apply_convert.py 去注释并用正则提取引号内的目标和右侧标识符，跳过 0emptyobject.js 与 zzz_register_loot_table.js。避免用表达式动态拼接绑定。
2. 到 resources/1constants/structure/minecraft/abandoned_mineshaft.js 逆向查表。loot_abandoned_mineshaft 以权重 1 引用 abandoned_mineshaft_content，内容中矿石池调用 1 至 2 次。矿石池 common_ore 组的 groupWeight 为 80，min/max 为 2 和 3。组内 raw_iron 的 ratio 为 40，raw_iron_and_raw_iron_block 为 10。不同层的权重不能直接当作最终掉率。音乐唱片池另带 match_biome_registry 条件。
3. 跨表共享内容先查 common_item、item 和 common_data.js。crate_and_bag.js 中 lootjs: 开头的逻辑名可对应多个模组候选，例如 bell_pepper_seeds。crateandbag.py 单独写 convertible 与 inconvertible，JSON 含 replace 和 values。修改候选顺序前要核对 ItemUnificationSolver、转换配方和预览表。
4. 村庄配置集中在 structure/0village。common_data.js 定义颜色、群系和木材参数。village_carpenter.js、village_house_trades.js、village_shepherd.js 使用 template。修改参数后应检查各群系展开结果。
5. 四类住宅共 24 个矩阵。groupToPool 组合组，poolToContent 按行列指定池调用范围，contentToTable 为原型赋权并输出表名。平原住宅五行依次为小农耕作、小农生活、规模耕作、规模农家生活、非农家庭，权重为 3、2、2、1、2。另有 carpenter_oak 与 village_plains_bakery_content 各 1。null 跳过列，[0,1] 允许零次。增删行时一起检查 rows、weights、rolls、占位符与 extra。
6. 0tableToClear.js、modifiersToRemove.js、recipesToRemove.js 由 tableandglm.py 单独处理。此次日志报告清理 87 条表、127 条修改器、替换 2 条配方。替换配方用基岩到基岩占位。不要仅修改新增池而遗漏原有来源。

## 构建与运行边界

- 0_utils 有 12 个脚本，包含 LootJS 版本适配、种子袋、注册和转换工具。zzz_register_loot_table.js 含 kubeloader 分支。当前 tools/main.py 的常量转换输入是 1constants，未见该流程执行 0_utils。独立脚本部署是否仍维护待确认。
- 1constants 有 88 个 JS。loot_convert.py 通过 tokenize_js、JSObjectParser、过滤和模板校验读取受限语法。普通 JS 运行时可执行不保证转换器支持。四个特殊文件另走上面的处理路径。版本适配包括 filtered、藏宝图和 26.3 条件格式。version_profile.py 控制目录和包格式。
- 2apply 同时参与结构筛选。loot_table_processor.py 查找 structure/<target> 下的 data，转换目标池时保留 rolls 等属性，将条目折为按原总权重计算的 empty。mod_pack_resolver.py 结合 structure_mod_ids.json 与来源目录分包。static_data 复制时重命名 kubejs。未确认 immersiveenchanting 目录全部资源的实际消费者。
- generated/<target>/data/better_loot_zibura/better_loot_zibura 下有 loot_pools、loot_bindings、item_unifications。覆盖内容在同一 target 的 packs，Fabric 另产分模组 ZIP。1.21.1 Fabric 的 VanillaResourcePackProviderMixin 还会调用 DatapackLoader 注册内置包，应检查是否同时安装了外置副本。
- 以 1.21.1 Fabric 为例，ReloadableRegistriesMixin 接入重载，AllDataLoader 重建物品统一映射，合并池注册表，再依次执行 LootRecursiveTemplateExpander、LootMatrixExpander 和 LootReferenceResolver，最后替换绑定。CommonEvents 通过 LootTableEvents.MODIFY 调用 LootBindingLoader.applyBinding，InjectFinalPools 构建池、条件与函数。BetterLootConfig 分别控制配方、战利品表、追加和包。其他版本需逐个核实。

## 验证与风险

在临时目录重定向生成输出，直接调用 main.process_target，读取当前工作区原始输入。1.21.1-fabric 退出码 0，生成 32 个外置 ZIP，1123 个 JSON 均通过 Python JSON 解析。其中 84 个池文件、11 个绑定文件、476 个统一映射文件。726 个池文件顶层键无跨文件重名，284 个目标无重复，69 个配置名中 65 个直接命中，另外四个由沙漠、平原、雪地、针叶林住宅的 contentToTable.output 声明。只验证名称，未验证 Java 展开、嵌套引用、实际掉率或游戏内行为。

- 确认有 6 次结构输出覆盖。trade_rebalance 下的废弃矿井、沙漠神殿、丛林神庙、掠夺者前哨站覆盖基础来源，Explorify 的 dark_forest_settlement 和 supply_cache 也有冲突。最终内容是否有差异及预期优先级待核实。
- loot_convert.process_folder 捕获单文件异常后打印 [FAILED] 并继续。需检查日志和产物数量。此次未见该标记。生成器会先删除目标旧输出及匹配的 Fabric ZIP，禁止把手工修改仅保留在输出目录。
- 1.20.1-fabric 缺少 structure 输入，另 11 个目录存在但完整性未逐一验证。仅下表标记“有”的四套工程发现独立的矩阵、递归模板和引用解析三类。其余工程对共享 JS 的兼容性待测，不据此判定故障。
- 根仓库 resources/1constants/common_item 下 0singleItem、exposure、food_supply、music_disc、smithing_template 五个 JS 状态为 AD。不要从索引自动恢复。临时解压 1constants.zip 后按相对路径比较，86 个 JS 中 72 个相同、14 个不同。main1211.zip 和 main263.zip 内分别 23、24 个文件与对应目录同路径文件一致。均未覆盖工作区。
- Windows PowerShell，Python 3.12.4，默认 Java 26.0.2，本机另见 D:/JAVA DOWNLOADED 下的 JAVA17、21、25、26。部分 gradle.properties 固定本机路径。1.21.1 Fabric 副本运行 gradlew.bat build --offline --no-daemon 时 Wrapper 无法创建 C:/.gradle 下的锁目录，联网重试未获授权。所有 Java 编译、运行和游戏测试均未确认。未逐行审阅全部 Java、JS、第三方结构数据和二进制依赖。

## 后续约定

先确认目标版本、玩法预期和共享配置影响范围。保留现有接口、依赖和玩法。按目标执行 python -B tools/main.py --list，再在隔离副本用 --target 指定目标，检查日志、绑定、矩阵维度、缺模组回退、覆盖包及重载。最后用对应 Wrapper 构建，记录改动文件、测试、遗留风险与建议。本轮只新增本文档。待确认优先版本、旧脚本是否独立发布及冲突来源优先级。

## 工程快照

Fabric Loader 均为 0.19.5，表中 Fabric 栏为 API 和 Loom。ForgeGradle 为 [6.0,6.2)，NeoForge 后为 ModDevGradle。版本取自工程声明，未解析实际依赖树。

|目标|HEAD|状态条目|模组版本|Java|Gradle|依赖与插件|三类齐全|
|---|---|---:|---|---|---|---|---|
|1.20.1-fabric|bf5b1f9|0|2.0.2|17|9.5.1|0.92.12+1.20.1 1.17-SNAPSHOT |未见|
|1.20.1-forge|a4e3f31|0|2.2.3|17|8.8|47.4.10 |有|
|1.21.1-fabric|bd4664d|4|2.2.3|21|9.5.1|0.116.17+1.21.1 1.17-SNAPSHOT |有|
|1.21.1-neoforge|588d314|2|2.2.3|21|9.2.1|21.1.248 2.0.144|有|
|1.21.11-fabric|601e0f8|1|1.0.0|21|9.7.1|0.141.6+1.21.11 1.18-SNAPSHOT |未见|
|1.21.11-neoforge|8539b62|8|2.0.4|21|9.2.1|21.11.45 2.0.148|未见|
|26.1.2-fabric|9d23425|1|1.0.0|25|9.7.1|0.155.3+26.1.2 1.18-SNAPSHOT |未见|
|26.1.2-neoforge|435ebbe|2|2.0.4|25|9.2.1|26.1.2.112 2.0.148|未见|
|26.2-fabric|e26ab61|1|2.0.4|25|9.5.1|0.160.0+26.2 1.17-SNAPSHOT |未见|
|26.2-neoforge|5db6f5d|2|2.0.4|25|9.2.1|26.2.0.88 2.0.148|未见|
|26.3-fabric|1e2c10e|3|2.2.3|25|9.7.1|0.162.0+26.3 1.18-SNAPSHOT |有|
|26.3-neoforge|d906b2f|0|2.0.4|25|9.2.1|26.3.0.20-beta 2.0.147|未见|

## JS 绑定反查表

按生成结果列出配置、引用目标数和定义来源。路径相对 resources/1constants。

|配置|目标数|定义文件|
|---|---:|---|
|loot_woodland_mansion|18|structure/minecraft/woodland_mansion.js|
|loot_pillager_outpost|14|structure/minecraft/pillager_outpost.js|
|loot_simple_dungeon|12|structure/minecraft/simple_dungeon.js|
|loot_village_toolsmith|11|structure/0village/0vanilla/village_toolsmith.js|
|loot_village_weaponsmith|11|structure/0village/0vanilla/village_weaponsmith.js|
|loot_abandoned_mineshaft|11|structure/minecraft/abandoned_mineshaft.js|
|loot_village_armorer|10|structure/0village/0vanilla/village_armorer.js|
|loot_village_fletcher|10|structure/0village/0vanilla/village_fletcher.js|
|loot_village_cartographer|9|structure/0village/0vanilla/village_cartographer.js|
|loot_village_fisher|9|structure/0village/0vanilla/village_fisher.js|
|loot_village_tannery|9|structure/0village/0vanilla/village_tannery.js|
|loot_village_shepherd|9|structure/0village/0vanilla/village_shepherd.js|
|loot_village_mason|9|structure/0village/0vanilla/village_mason.js|
|loot_village_temple|8|structure/0village/0vanilla/village_temple.js|
|loot_village_jungle_house|7|structure/0village/1mod/village_jungle_house.js|
|loot_village_swamp_house|7|structure/0village/1mod/village_swamp_house.js|
|loot_village_butcher|7|structure/0village/0vanilla/village_butcher.js|
|loot_desert_pyramid|7|structure/minecraft/desert_pyramid.js|
|loot_village_ocean_house|6|structure/0village/1mod/village_ocean_house.js|
|loot_village_badlands_house|5|structure/0village/1mod/village_badlands_house.js|
|loot_village_plains_house|5|structure/0village/0vanilla/village_plains_house.js|
|loot_village_cherry_house|5|structure/0village/1mod/village_cherry_house.js|
|loot_village_treasure|5|structure/0village/0room/village_treasure.js|
|loot_buried_treasure|5|structure/minecraft/buried_treasure.js|
|loot_igloo|5|structure/minecraft/igloo.js|
|loot_trial_chambers_supply_chest|5|structure/minecraft/trial_chambers/corridor_barrel.js|
|loot_village_mushroom_house|4|structure/0village/1mod/village_mushroom_house.js|
|loot_village_dark_forest_house|3|structure/0village/1mod/village_dark_forest_house.js|
|loot_village_library|3|structure/0village/0room/village_library.js|
|loot_village_desert_house|3|structure/0village/0vanilla/village_desert_house.js|
|loot_village_taiga_house|3|structure/0village/0vanilla/village_taiga_house.js|
|loot_jungle_temple|3|structure/minecraft/jungle_temple.js|
|loot_village_beach_house|2|structure/0village/1mod/village_beach_house.js|
|loot_village_farm|2|structure/0village/0room/village_farm.js|
|loot_food_supply|2|item/food_supply.js|
|loot_lighthouse|2|structure/mod/lighthouse.js|
|loot_village_underground_house|2|structure/0village/1mod/village_underground_house.js|
|loot_village_savanna_house|2|structure/0village/0vanilla/village_savanna_house.js|
|loot_village_snowy_house|2|structure/0village/0vanilla/village_snowy_house.js|
|loot_trial_chambers_common_spawners|2|structure/minecraft/trial_chambers/spawners_key.js|
|loot_trial_chambers_ominous_spawners|2|structure/minecraft/trial_chambers/spawners_key.js|
|loot_ctov_village_bakery|1|structure/mod/ctov/ctov.js|
|loot_ctov_village_mountain|1|structure/mod/ctov/ctov_mountain.js|
|loot_ctov_village_smith|1|structure/mod/ctov/ctov.js|
|loot_kattersstructures_ocean_random|1|structure/mod/kattersstructures/ocean/random.js|
|loot_kattersstructures_underground_random|1|structure/mod/kattersstructures/underground/random.js|
|loot_end_city_treasure|1|structure/minecraft/end_city_treasure.js|
|loot_nether_bridge|1|structure/minecraft/nether_bridge.js|
|loot_ruined_portal|1|structure/minecraft/ruined_portal.js|
|loot_shipwreck_map|1|structure/minecraft/shipwreck_map.js|
|loot_shipwreck_supply|1|structure/minecraft/shipwreck_supply.js|
|loot_shipwreck_treasure|1|structure/minecraft/shipwreck_treasure.js|
|loot_stronghold_corridor|1|structure/minecraft/stronghold_corridor.js|
|loot_stronghold_supply|1|structure/minecraft/stronghold_supply.js|
|loot_stronghold_library|1|structure/minecraft/stronghold_library.js|
|loot_underwater_ruin_big|1|structure/minecraft/underwater_ruin.js|
|loot_underwater_ruin_small|1|structure/minecraft/underwater_ruin.js|
|loot_trial_chambers_reward_common|1|structure/minecraft/trial_chambers/reward_common.js|
|loot_trial_chambers_reward_ominous|1|structure/minecraft/trial_chambers/reward_ominous.js|
|loot_trial_chambers_pot|1|structure/minecraft/trial_chambers/corridor_pot.js|
|loot_abandoned_camp_barrel|1|structure/minecraft/abandoned_camp.js|
|loot_abandoned_camp_common_chest|1|structure/minecraft/abandoned_camp.js|
|loot_abandoned_camp_secret_chest|1|structure/minecraft/abandoned_camp.js|
|loot_roadweaver_maid_house|1|structure/mod/roadweaver/maid_house.js|
|loot_trek_village_library_secret|1|structure/mod/trek/village/village_library_secret.js|
|loot_trek_common_mushroom_house|1|structure/mod/trek/overworld/common/mushroom_house.js|
|loot_t_And_T_village_smith|1|structure/mod/t_and_t/smith.js|
|loot_t_and_t_pillager_outpost_food_supply|1|structure/mod/t_and_t/pillager_outpost_food.js|
|loot_pillager_outpost_armory|1|structure/mod/t_and_t/pillager_outpost_armory.js|

## 2026-12-15 模板与矩阵专项验证

只读源码，临时 Java 程序使用 JDK 21、Gson 2.10.1 和同一份 1.21.1 Fabric 生成数据。对上述四个具有三类实现的工程分别执行 expand → expand → link。各自运行退出码均为 0，注册键数 726 → 861 → 935，链接 284 条绑定。javac 关闭 Gson JAR 时报告 AccessDeniedException，改用解压目录编译也未成功。运行使用各自实际生成的 class。未覆盖其他版本自己的生成数据、资源包优先级、游戏注册表、掉落抽样和完整构建。

- LootRecursiveTemplateExpander 只主动展开直接含 template 与 output 同一调用对象的顶层数组。每层可绑定一个字符串数组参数，参数名引用可带父层变量。先绑定再解析动态模板名。普通数组内无 output 时拼接元素，有 output 时注册并返回键。位置元组首位有 output 时只能返回一个键。替换字符串值，不改对象键。禁止循环和重复输出。
- LootMatrixExpander 扫描 _matrix 结尾的对象。三种类型各自从同一输入读配置，通过生成的名称相互连接。groupToPool 拷贝列对象并写 groupWeight。poolToContent 支持 columns 加 rolls 或完整 contents，可附条件对象。contentToTable 生成内容权重对并追加 extra。删除矩阵定义后再交给 LootReferenceResolver.link 从绑定入口递归解析。
- 实测平原家具生成红黄蓝白床和橡木家具。平原住宅五类家庭外另有木匠和面包房，总权重 12。新增模板先核对父参数、输出唯一性、元组形状，再检查矩阵行列及绑定链接。
