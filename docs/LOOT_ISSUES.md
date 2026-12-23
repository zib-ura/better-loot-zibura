# 战利品修复清单

共享 JS 已修改，Java 未改。勾选代表源码与生成数据已核对，游戏内验证另列。修复前明细留作回归基线。

三端隔离复查使用重新生成的池、统一表和原有绑定。各端 284 个目标保持不变，2718 个池中结构空池从 19 降至 0，5469 个组、69404 个物品条目。478 个统一键覆盖所有普通引用和 1120 次种子引用。只剩暂缓的大麦组合 50 次缺少方块键。以上统计在模组物品筛选前取得。

- [ ] 实机验证新增熟饭转换和碗、葡萄藤种子袋、厨具空抽和耐久、森林池范围，以及外部包旧键兼容性。

## P1 · 统一键与引用

编辑 [crate_and_bag.js](../resources/1constants/crate_and_bag.js)。优先沿用原版 ID，独立单词用下划线，压缩物用基础键加 `_block`。下方改名清单省略 `lootjs:` 前缀。改统一键时保留候选物品的实际注册 ID 和转换分类。

**甜浆果系列已修改。以下改名一起应用，保留实际物品 ID 和转换分类。**

- [x] 合并 `berry` 和 `sweetberry` 为 `sweet_berries`，只保留一份 `minecraft:sweet_berries` 定义。
- [x] 将 `sweetberry_pips` 改为 `sweet_berry_pips`。保留普通掉落和种子袋中已拆词的引用。
- [x] 将 `berry_block` 改为 `sweet_berries_block`，保留 `cratedelight:berry_crate`。同步将 [针叶林村庄第 112 行](../resources/1constants/structure/0village/0vanilla/village_taiga_house.js#L112) 的 `berry_and_berry_block` 改为 `sweet_berries_and_sweet_berries_block`，权重保持 10。
- [x] 将 `sweetberry_jam` 改为 `sweet_berry_jam`，同步更新 village_taiga_house.js 第 207、519 行，保留果酱候选顺序。
- [ ] 验证组合引用在 Crate Delight 的浆果箱有效时选箱，未安装或箱子失效时回退到 `minecraft:sweet_berries`。单件条目保持权重 15。

**其他统一键和兼容性检查**

- [x] 将 `cocoabeans`、`cocoabeans_block` 改为 `cocoa_beans`、`cocoa_beans_block`。保留 `cocoa_beans_and_cocoa_beans_block`，验证装袋物品缺失时回退到可可豆。
- [ ] 扫描旧键的直接引用、生成 ID 和外部包依赖。旧名需要兼容时仅在读取时映射，避免生成重复配方和预览。每次改名同步检查单件键、方块键和组合引用。
- [x] 按下表替换[沉船补给](../resources/1constants/structure/minecraft/shipwreck_supply.js)和[要塞补给](../resources/1constants/structure/minecraft/stronghold_supply.js)的五个组合引用，分别验证有无压缩物两种情况。

| 旧引用 | 新引用 |
| --- | --- |
| wheat_and_hay_block | wheat_and_wheat_block |
| cheese_slice_and_cheese_block | cheese_slice_and_cheese_slice_block |
| iron_ingot_and_iron_block | iron_ingot_and_iron_ingot_block |
| copper_ingot_and_copper_block | copper_ingot_and_copper_ingot_block |
| bread_and_bread_crate | bread_and_bread_block |

### 组合键与重复权重

沿用 Java 的 `X_and_X_block` 规则，先取压缩物，缺失时回退到单件。参照西瓜的 `melon_slice_block`，同时更新 [food_supply.js](../resources/1constants/item/food_supply.js) 和统一表。

- [x] 哈密瓜将 `hamimelon_block` 改为 `hamimelon_slice_block`，组合改为 `hamimelon_slice_and_hamimelon_slice_block`。
- [x] 榴莲将 `durian_block` 改为 `durian_flesh_block`，组合改为 `durian_flesh_and_durian_flesh_block`。原 `durian` 整果引用直接指向新方块键，保留果肉键 `durian_flesh`。
- [x] 海带保留 kelp 和不可转换的 dried_kelp_block，新增 dried_kelp 对应 minecraft:dried_kelp。food_supply.js 和 village_ocean_house.js 各保留 kelp 单件，新增 dried_kelp 单件，原组合替换为 dried_kelp_and_dried_kelp_block。保持三种物品均可抽取，不创建 kelp_block。新增干海带单件权重暂取 10。
- **暂缓** 大麦保留现有单件和组合，不补键、不合并权重。
- [x] 沉船只出南瓜。移除 pumpkin_and_pumpkin_block，将 pumpkin 的权重从 20 合并为 25。

### 鱿鱼、熟饭与葡萄藤（已修改）

- [x] 将 `lootjs:calamari` 统一改为 `lootjs:raw_calamari`。同步更新 crate_and_bag.js 第 249 行、village_fisher.js 第 70 行（权重 10）和 kattersstructures/ocean/random.js 第 19 行（权重 25）。保留 `lootjs:cooked_calamari`、全部实际物品 ID 和候选顺序。
- [x] 删除 village_fisher.js 第 61 行失效的 `lootjs:raw_squid_tentacles` 引用。保留 `crabbersdelight:raw_squid_tentacles` 作为生鱿鱼候选。验证渔夫副产品组仅有一条生鱿鱼，权重 10，不新增熟食。
- [x] 取消 crate_and_bag.js 第 368 行 cooked_rice 的注释，恢复 kaleidoscope_cookery:cooked_rice 和 farmersdelight:cooked_rice。验证单装、共存、双向转换和碗的消耗及返还。
- [x] 补充 grapevine 统一键，候选为 kaleidoscope_tavern:grapevine。验证 6 次普通引用和 24 次种子袋引用。

## P1 · 修复两个空池来源

- [x] 林地府邸改用 `village_cooking_equipment_more`，验收空抽比例及耐久。若要求每次都抽厨具，改用只含原厨具的组。
- [x] 前哨站森林池扩大食物范围，按同文件第 21 行改用 village_plains_food，保留 #minecraft:is_forest 条件和 1 次抽取。

## 运行时修复与验证

- [ ] **P1** 注入错误条件和函数，检查日志和实际池。条件失败建议跳过受影响的池。对应风险为 条件解析异常可能使池失去限制，函数异常可能丢失修饰。
- [ ] **P1** 参考 1.21.1 Fabric，写入前先判重。验证启动、重载及客户端同步。对应风险为 1.20.1 Fabric 在 RecipeManager.apply 尾部写两份索引，可能覆盖同 ID 配方。
- [ ] **P1** 用绑定编译成功、后续监听器失败的包测试回滚。考虑整份快照发布，保留上一轮有效状态。对应风险为 1.20.1 Fabric 在 DataPackContents.reload HEAD 提前发布，多个表分步清空和更新。
- [ ] **P2** 关闭后加载坏绑定，同时检查独立预览与配方开关。对应风险为 关闭 enableLootAdditionsAndPacks 后仍可能编译非法绑定。
- [ ] **P2** 先保留有效原 ID，仅在失效时尝试替代。测单装、同装和都未装。对应风险为 三端 youkaishomecoming 与 youkaisfeasts 同装时可能互相改写有效 ID。
- [ ] **P2** 测覆盖、撤包、重载及优先级恢复。对应风险为 缓存命中仍有效时，高优先级候选恢复可能要等重建。
- [ ] **P2** 当前 491 处均为单元素列表，9 个概率字段均为 0。构造多元素及非零样例，核对实际消费。对应风险为 Forge 多元素生物群系列表、非零 enchantChance 缺乏验证。

## 回归验收

- [ ] 先明确空抽、菜肴范围、压缩物和转换分类。生成阶段建议校验组结构、完整引用、组合两端、种子列表和重复候选，输出源文件、行号及目标。区分缺定义与模组未装导致的正常回退。
- [ ] 从当前 JS 重新生成，按打包流程小写化路径。复跑三端展开和组解析，比较目标差异、组权重、条件及有效条目。检查 37 个旧失败和原 247 个目标。数据变化后更新基线。
- [ ] 在隔离环境验证真实注入、重载失败、条件、数量、种子袋、容器及预览。先稳定参考端，再按版本审计顺序推广。临时文件在 workspace/feature-audit，迁移时以可重新生成的资源和已记录结果为准。
- [ ] 对比修复前后逐目标明细，逐项解释剩余缺失与回退。确认没有新空池、重复配方或意外增减的权重。

## 修复前基线与证据

本轮以 1.20.1 Forge 核对业务，以 1.21.1 Fabric 核对加载器，对照 1.20.1 Fabric 工作树。以下共享 JS、统一键和运行时风险均待处理。此次只记录，未应用补丁。优先级为建议，涉及掉落内容或概率的选择仍需确认。

### 版本进度

* [12 版本审计](VERSION_AUDIT.md) 保留迁移前基线。当前 5 端通过绑定解析，7 端待对齐。[37 条旧失败](LOOT_BINDING_FAILURES.tsv) 留作回归。1.20.1 Fabric 从 247 恢复到 284 个目标，23 个 Java 文件独立编译通过。配置覆盖、绑定编译失败保留旧值、撤包恢复已用目录资源管理器验证。
* [逐文件复核](FABRIC_1_20_1_REVIEW.md) 记录入口、Mixin、条件、种子袋、预览、配方及生命周期。两端 1.20.1 展开快照一致，1.21.1 Fabric 仅 3 个地图标记有命名空间差异。未验证 Gradle 重映射、实际织入、整合包启动及最终抽取。
* [跨版本追踪](VERSION_FIXES.md) 记录 OEI 和容器迁移。Forge 基准提交为 `13c30c0`、`9904566`，其余 11 个工作树已移植这两项。只有 1.20.1 Forge 用户确认 10 项合成实测通过。保留 [ItemLookup 有效性检查](OEI_MIGRATION.md)，防止被替换为空气的物品生成任意原料配方。按[产物补容器规则](CRAFTING_GUIDE.md)验证双向消耗与返还。

### 空池实验

路径相对 [structure](../resources/1constants/structure/)。当前组解析允许缺失 items，物品数组被逐项读成空组。三端都能通过 284 个绑定，但 2718 个池中有 19 个池在物品筛选前就没有内容。

| 位置 | 现状 | 下一步与行为变化 |
| --- | --- | --- |
| [woodland_mansion.js 第 458 行](../resources/1constants/structure/minecraft/woodland_mansion.js#L458) | common_cooking_equipment，18 个目标各 7 条 | 优先考虑 [village_cooking_equipment_more](../resources/1constants/structure/0village/0room/village_essential_equipment.js#L13)。厨具和空组各权重 50，数量 1，damage 为 0.8–0.9。接受空抽才采用。 |
| [pillager_outpost_food.js 第 73 行](../resources/1constants/structure/mod/t_and_t/pillager_outpost_food.js#L73) | kaisyn:outpost/common/food 的 village_plains_dish 是 56 条物品数组 | 保留森林条件和抽取 1 次。只出菜肴就把 village_plains_dish 放入组的 items。若接受多类食品，可沿用第 21 行 village_plains_food。 |

[旧补丁](loot-empty-pools.patch) 仅验证两处各包一层组。三端各有 19 个目标变化，空池 19 → 0，组 5611 → 5448，物品条目 68987 → 69169。复用现有组会改变统计，不能沿用这次试验作为验收结果。

### 引用统计

来源为 [crate_and_bag.js](../resources/1constants/crate_and_bag.js)、[food_supply.js](../resources/1constants/item/food_supply.js) 和各结构文件。以下省略 lootjs 前缀。当前解析器只拆 X_and_X_block，优先 X_block，失败后尝试 X。其他名称按完整键查找。三端 InjectFinalPools 对无法解析的普通条目执行 continue，种子袋只保留有效候选。外部包可能补键。

[逐目标明细](LOOT_REFERENCE_FINDINGS.tsv) 来自 1.20.1 Fabric 当前共享资源快照，按引用、目标、问题类型、组权重是否为正聚合。missing 共 197 次，其中正权重组 179 次，涉及 61 个目标。seed 另有 27 次，涉及 38 个种子袋函数中的 27 个。fallback 另有 64 次。数字为配置出现次数，不代表实机掉落概率。

| 修复前缺失引用 | 普通条目次数 |
| --- | ---: |
| lootjs:durian_flesh_and_durian_block | 35 |
| lootjs:hamimelon_slice_and_hamimelon_block | 35 |
| lootjs:kelp_and_dried_kelp_block | 35 |
| lootjs:sweet_berry_pips | 24 |
| lootjs:sweet_berries | 21 |
| lootjs:cooked_rice | 11 |
| lootjs:durian | 10 |
| lootjs:raw_squid_tentacles | 9 |
| lootjs:grapevine | 6 |
| lootjs:cocoa_beans | 3 |
| lootjs:cocoa_beans_and_cocoa_beans_block | 3 |
| lootjs:bread_and_bread_crate | 1 |
| lootjs:cheese_slice_and_cheese_block | 1 |
| lootjs:copper_ingot_and_copper_block | 1 |
| lootjs:iron_ingot_and_iron_block | 1 |
| lootjs:wheat_and_hay_block | 1 |

106 种符合正则的组合中，cocoa_beans 两端都缺，已计入上表。另有以下四种仅有单件定义。当前共享表下，若单件有效，同组两项都选到单件。若单件也无效，两项都跳过。

| 基础键 | 次数 | 同组原始权重 | 建议 |
| --- | ---: | --- | --- |
| barley | 50 | 10 + 10 | 查是否存在有效压缩物。没有时确认应保留的总权重 |
| pumpkin | 1 | 20 + 5 | 南瓜本身是方块。确认沉船需要南瓜还是南瓜片箱，避免误用 pumpkin_slice_block |
| durian_flesh | 7 | 10 + 10 | 对照丛林村庄现有写法，补齐整果键 |
| kelp | 6 | 15 + 10 | 对照海洋村庄现有写法，按上述分类处理 |

其他结果：476 个生成键无重名、无空候选、单列表内部无重复。物品条目未见缺 ID 且缺引用、非正权重或显式数量上下限倒置。13 组缺 groupName，有 default 兜底。未据此推断模组物品一定存在。
