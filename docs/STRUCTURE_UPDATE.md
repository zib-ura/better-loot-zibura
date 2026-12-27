# 结构模组更新指南

使用 [更新结构模组.cmd](../更新结构模组.cmd) 按模组 ID 更新 `resources/structure/<游戏版本>-<加载器>/`。需要联网，且 Windows 的 `python` 命令须指向 Python 3.11 或更高版本。无需安装第三方库或准备本地 JAR。

## 日常更新

1. 双击项目根目录中的「更新结构模组.cmd」，输入目标版本编号，例如选择 `26.3-fabric` 对应的编号。
2. 检查屏幕列出的 ID。直接回车更新已有模组并补下载配置中缺少的模组，或输入 `ctov, mvs, t_and_t` 只处理指定模组。这里填写模组内部 ID，可以包含从未下载过的模组。
3. 等待工具联网查询并解包。核对来源、旧目录、新目录和跳过提示。**确认前已经下载数据**，此时资源目录仍保持原样。
4. 输入 `Y` 并回车，安装所有通过检查的项目。直接回车可取消整批更新。部分模组失败时，确认只会安装成功的项目。

**更新会整体替换选中的模组目录。** 手工改过的文件会随旧目录移入备份。不要同时运行多个更新窗口。工具只更新源资源与清单，不会自动生成战利品表或构建模组。

### 一次更新多个版本

版本菜单可输入单个编号、多个编号（如 `1,2,4` 或 `1 2 4`），也可输入 `A` 全选。重复目标只处理一次。模组 ID 只需输入一次，适用于全部选中目标。直接回车时，每个版本分别合并自己的已有 ID、通用列表和专属列表。

工具依次预演，最后列出各目标可更新的数量。输入一次 `Y` 即可统一安装。所有待安装文件会在确认前暂存，请预留足够磁盘空间。同批次各版本的备份使用相同时间戳，包含相同的更新前全局清单。只恢复部分版本时，仅合并对应的清单条目。

以下命令分别预演两个版本的 MVS 和全部版本的默认列表。也可重复使用 `--target`。

```powershell
python tools/update_structure.py --target 1.20.1-fabric,1.20.1-forge --ids mvs --dry-run
python tools/update_structure.py --target all --dry-run
```

### 命令行预演

在项目根目录打开 PowerShell，先试一个模组。

```powershell
python tools/update_structure.py --target 26.3-fabric --ids ctov --dry-run
```

预演会实际查询、下载、校验并临时解包，结束时清理临时目录。去掉 `--dry-run` 后仍需输入 `Y` 确认。也可直接运行 `python tools/update_structure.py ctov mvs --target 1.20.1-forge`。显式传入 ID 时只处理这些 ID。

### 自动补下载未安装的模组

编辑 [structure_requests.json](../tools/structure_requests.json)，在已有数组中填入想下载的模组 ID。例如以下片段让所有目标都尝试下载 `mvs`，并给 Forge 1.20.1 额外添加 `ctov`。

```json
{
  "*": ["mvs"],
  "1.20.1-forge": ["ctov"]
}
```

每次处理所有选中的目标。交互时在 ID 提示处直接回车，或使用 `--target` 且不传 ID，工具会合并已有 ID、通用列表和目标列表并去重。未成功的项目会在下次全量更新时重试。从列表移除 ID 不会删除已下载的模组，已登记的模组仍会更新。

如果新 ID 与 Modrinth 项目名不同，请先按下文配置来源映射。使用 CurseForge 需要配置数字项目 ID。

## 配置下载源

Modrinth 的公开下载无需密钥。启用 CurseForge 时，在 Windows 搜索「编辑账户的环境变量」，在用户变量中新建 `CURSEFORGE_API_KEY`，值填入 [CurseForge 开发者平台](https://console.curseforge.com/) 的 API Key 原文，不加引号。保存后重新打开终端或启动工具。通过 IDE 启动时也要重启 IDE。

以下命令只显示当前 PowerShell 是否读到密钥，不输出内容。

```powershell
-not [string]::IsNullOrWhiteSpace($env:CURSEFORGE_API_KEY)
```

返回 `True` 表示变量存在，实际权限需通过预演验证。请勿把密钥写入 JSON、启动脚本或问题截图。环境变量并未加密。

工具只选择匹配游戏版本和加载器的正式版。同一平台的多个候选项目按配置顺序取首个有匹配文件的项目。两个平台都返回结果时，优先尝试发布时间较晚的文件。下载、校验或解包失败时会尝试另一个可用来源。包内声明的 ID 必须与请求的单个 ID 一致。

## 新增模组或修正来源

以 `ctov` 为例，三个文件各有不同用途。

| 文件 | 内容与用途 |
| --- | --- |
| [structure_mod_ids.json](../resources/structure_mod_ids.json) | 按目标记录模组 ID 和本地目录。工具还会读取清单未列出的模组目录中的原始元数据。 |
| [structure_sources.json](../tools/structure_sources.json) | Modrinth 项目映射，如 `"ctov": "ct-overhaul-village"`。未配置时尝试直接用模组 ID 查询。 |
| [curseforge_sources.json](../tools/curseforge_sources.json) | CurseForge 项目页的数字 Project ID，如 `"ctov": 623908`。不要填文件 ID、网址或密钥。缺省或 `null` 表示跳过该源。 |

新增时先在两个来源文件中补充映射，再运行工具并手动输入新 ID。确认安装后，工具自动将新项写入对应目标的清单。只添加映射不会让新模组自动加入所有版本。

不同加载器对应不同项目时，可参考 `repurposed_structures` 的配置。当前 `mr_katters_structures` 的 CurseForge 映射为 `null`，仅使用 Modrinth。

## 保留内容与备份恢复

下载包在内存中读取。保留 `data/`、`META-INF/`、`fabric.mod.json`、`quilt.mod.json`、`mcmod.info`、`pack.mcmeta` 等原始文件，以及符合筛选条件的许可证、作者说明和图标。排除 JAR、ZIP 和 class 文件。完整筛选规则见 [update_structure.py](../tools/update_structure.py) 中的 `keep()`。

安装前，工具把全局清单和本批被替换的旧目录备份到 `workspace/structure_backups/<目标>/<时间戳>/`。安装发生异常时会尝试自动回滚。手动恢复时请先关闭更新工具。

1. 根据终端记录找到本次更新的备份目录，核对目标和时间。在资源目录之外另存当前清单和本批新目录。
2. 将本批新目录移出目标目录，包括本次新增且没有旧备份的模组。把备份中的旧模组目录复制回该目标，避免混入新版残留文件。
3. 如果之后没有其他更新，将备份中的 `structure_mod_ids.json` 复制回 `resources/`。**清单覆盖所有版本**。如果之后又更新过其他模组，仅恢复本批涉及的条目并移除本批新增项，保留后续变更。

## 常见问题

| 提示 | 处理方法 |
| --- | --- |
| 未设置 CURSEFORGE_API_KEY | 重新打开终端并运行上方检查命令。没有密钥时仍可使用 Modrinth。 |
| CurseForge 返回 403 | 旧版的项目搜索接口曾返回 403。确认使用新版脚本和数字项目 ID，再用 `ctov` 单项预演。若文件接口仍返回 403，检查密钥状态和访问权限。 |
| 无可下载的匹配正式版 | 核对游戏版本、加载器、来源映射和平台发布类型。只有测试版时工具会跳过。 |
| 包内 ID 不符或目标目录已被占用 | 核对两个来源是否指向同一模组，检查本地目录与清单是否对应。先保留原目录，修正映射后重新预演。 |
| 已是最新版 | 清单中的文件哈希和元数据版本与候选包匹配。工具不会逐个检查本地数据文件是否被修改。 |
