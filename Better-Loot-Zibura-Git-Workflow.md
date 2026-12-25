# Better Loot Zibura 开发与 Git 工作流

## 1. 仓库结构

项目统一使用 [Better Loot Zibura](https://github.com/zib-ura/better-loot-zibura)。根目录和 12 个 Java 版本各有独立的 .git 目录，均连接同一个 GitHub 仓库。

- 根目录跟踪默认分支 `workspace`，管理 resources、tools 和文档。旧资源仓库保留作历史备份。
- 每个 Java 版本目录只跟踪同名版本分支，独立提交与推送。
- 根仓库忽略 `projects/` 和 `workspace/`。本地 `workspace/` 用于草稿和备份，即使在同名分支上也不会自动提交。

## 2. 版本目录与分支

目录 projects/<游戏版本>-<加载器> 的目录名、本地分支名和 origin 上的分支名一致。

| 游戏版本 | Forge | NeoForge | Fabric |
|---|---|---|---|
| 1.20.1 | 1.20.1-forge | — | 1.20.1-fabric |
| 1.21.1 | — | 1.21.1-neoforge | 1.21.1-fabric |
| 1.21.11 | — | 1.21.11-neoforge | 1.21.11-fabric |
| 26.1.2 | — | 26.1.2-neoforge | 26.1.2-fabric |
| 26.2 | — | 26.2-neoforge | 26.2-fabric |
| 26.3 | — | 26.3-neoforge | 26.3-fabric |

## 3. 提交边界

在根目录提交共享资源、生成器和文档。在对应版本目录提交 Java、Gradle 和版本专用资源。跨版本修改分别检查并提交。每个本地仓库只获取对应版本，其他版本的提交需要单独获取才能移植。

### 提交描述

- 用一行英文写清这次实际改了什么，按改动性质选用 `fix:`、`feat:`、`docs:` 等前缀。必要时简述目的，不另写正文。
- 同一改动分别提交到多个版本分支时，统一使用完全相同的描述。若某个版本的实际改动范围不同，按该版本的暂存内容调整措辞。

例如，1.20.1 Forge 和 1.21.1 NeoForge 都改用虚拟数据包加载转换配方，并精简了重载日志，两端共用以下描述。

```text
fix: load conversion recipes through virtual datapacks for KubeJS compatibility and reduce reload logging
```

## 4. IntelliJ IDEA

打开项目根目录。在版本控制的目录映射中保留根目录和 12 个版本目录，共 13 个 Git 根。不要将 projects 父目录、实验副本或备份目录添加为 Git 根。

提交前按仓库检查已暂存文件，尤其注意同一个文件可能还有未暂存修改。推送前核对目标仓库、分支和待推送提交。查看单个版本的历史时，在日志的路径筛选器中只选对应目录。

## 5. 共享资源生成

``` text
resources/        # 权威源数据
    ↓
tools/main.py     # 生成器
    ├─ generated/<target>/
    └─ datapacks/
```

`generated/` 与 `datapacks/` 是生成结果，不进入 Workspace Git。

典型 Gradle 集成：

``` gradle
def betterLootRoot = file('../..')
def betterLootTarget = projectDir.name

sourceSets.main.resources {
    srcDir('src/generated/resources')
    srcDir("../../generated/${betterLootTarget}")
}

tasks.register('generateBetterLootResources', Exec) {
    workingDir = betterLootRoot
    commandLine = [
        'python',
        '-X',
        'utf8',
        'tools/main.py',
        '--target',
        betterLootTarget
    ]
}

tasks.named('processResources') {
    dependsOn(tasks.named('generateBetterLootResources'))
}
```

## 6. 修改共享资源后的流程

1.  修改 `resources/` 或 `tools/`。
2.  检查生成结果和受影响版本。
3.  在根 Workspace 提交：

``` powershell
git status
git add .
git commit -m "..."
git push
```

4.  按需要构建相关 版本项目。

共享资源变化本身不要求在每个 Mod branch 制造额外 commit。

## 7. 修改 Mod 代码后的流程

以 `26.2-fabric` 为例：

``` powershell
git -C ".\projects\26.2-fabric" status
```

开发、构建/测试，然后：

``` powershell
git -C ".\projects\26.2-fabric" add .
git -C ".\projects\26.2-fabric" commit -m "fix: ..."
git -C ".\projects\26.2-fabric" push
```

也可以直接在对应 IDEA 项目中使用"提交并推送"。

## 8. 新增版本

已有远程分支时，在根目录执行下面的 PowerShell 命令。将示例版本名替换为新增分支，目标目录应当尚不存在。

```powershell
$name = '1.21.1-neoforge'
git clone --single-branch --branch $name https://github.com/zib-ura/better-loot-zibura "projects/$name"
```

全新版本需要先确定继承哪个版本的历史，或从独立初始提交开始。远程分支建立后再按上面的方法配置本地副本。将新目录加入 IDEA 的 Git 映射，检查构建目标及共享资源路径。

## 9. 健康检查

```powershell
git status -sb
Get-ChildItem projects -Directory | Where-Object { Test-Path "$_/.git" -PathType Container } | ForEach-Object {
    git -C $_.FullName status -sb
    git -C $_.FullName config --get remote.origin.fetch
}
```

领先或落后数量依据本地远程跟踪记录。需要最新数据时在相应仓库执行 git fetch origin。

## 10. 忽略范围与历史备份

不要强制将 projects/、workspace/、generated/、datapacks/、Better Loot Builds/ 或 resources/structure/ 纳入根仓库。resources/1constants/structure/ 是正式源码。

原共享仓库已归档。旧版工作树恢复脚本会恢复迁移时的本地分支和索引，无法撤销 GitHub 改名。回退前另存后续改动，回退后按下表重新关联上游。

| 迁移前名称 | 当前远程分支 |
|---|---|
| 1.20.1 | origin/1.20.1-forge |
| 1.21.1 | origin/1.21.1-neoforge |
| 26.3_neoforge | origin/26.3-neoforge |

## 11. 早期共享工作树迁移基线（历史记录）

``` text
1.20.1-fabric       0d5dd3d
1.20.1-forge        24306cb
1.21.1-fabric       ac69a01
1.21.1-neoforge     ec75f76
1.21.11-neoforge    8539b62
26.1.2-neoforge     435ebbe
26.2-fabric         e26ab61
26.2-neoforge       5db6f5d
26.3-neoforge       c1bff24

Workspace main      e0bd810
```

这些 hash 只是迁移完成时的基线。后续开发后无需人工维护为"当前
HEAD"，实际 Git 状态始终以 Git 自身为准。
