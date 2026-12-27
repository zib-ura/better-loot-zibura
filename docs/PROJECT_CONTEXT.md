# Better Loot Zibura 开发入口

当前 Git 结构见 [开发与 Git 工作流](../Better-Loot-Zibura-Git-Workflow.md)。根目录跟踪 BLZ 的 workspace 分支，管理共享资源，projects 下 12 个版本各自独立克隆同一 BLZ 仓库中的同名版本分支。开发前分别检查目标仓库的 HEAD、暂存区及未提交内容。

| 工作 | 参考 |
| --- | --- |
| 设计战利品、编写 JS | [战利品指南](JS_LOOT_GUIDE.md) |
| 按模组 ID 更新结构资源、配置双下载源、恢复备份 | [结构模组更新指南](STRUCTURE_UPDATE.md) |
| 检查配方、容器和测试包 | [合成指南](CRAFTING_GUIDE.md) |
| 处理被替换或失效的物品 | [OEI 兼容检查](OEI_MIGRATION.md) |
| 迁移版本、核对编译与实测 | [版本审计](VERSION_AUDIT.md) |
| 排查已知问题、安排回归 | [待办清单](LOOT_ISSUES.md) |

## 从战利品表定位源码

项目将原版和模组物品按结构、职业与环境分配到战利品表。工作区有两条需要配合的路径。Python 先对命中的原始表生成覆盖包，Java 再把配置中的内容加入目标表。排查空箱或重复掉落时，两条路径都要看。

1. 在 `resources/2apply` 搜索目标 ID，找到绑定键。例如 `minecraft:chests/abandoned_mineshaft` 对应 `loot_abandoned_mineshaft`。转换器按静态文本提取绑定，避免动态拼接。
2. 在 `resources/1constants/structure` 搜索绑定键，依次跟到内容、池、组和物品。共享定义查 `common_item`、`item` 和 `common_data.js`。物品候选查 `crate_and_bag.js`。
3. 村庄配置从 `structure/0village` 查模板和矩阵。运行时先展开递归模板，再展开矩阵，最后链接引用。模板检查父层参数、输出唯一性和元组形状，矩阵检查行列及生成键。
4. 清表、修改器和配方移除规则由 `tableandglm.py` 单独处理。排查覆盖冲突时同时检查原表和生成包优先级。

## 生成与验证

- 先运行 `python -B tools/main.py --list`，再在隔离副本中用 `--target` 生成目标版本。生成器会清理旧输出和匹配的 Fabric ZIP，手工修改应落在源文件。
- `loot_convert.process_folder` 遇到单文件异常会打印 `[FAILED]` 后继续。检查日志、输出数量、路径小写化和绑定内容。
- 对照目标分支的 Java 加载入口，验证缺模组回退、数据包覆盖和重载。按[构建指南](../Better-Loot-Zibura-Gradle-Guide.md)使用对应 Wrapper。独立编译、完整构建和进游戏测试分开记录。
