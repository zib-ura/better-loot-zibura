# 双平台发布

在仓库根目录用 Python 3.10+ 运行。真实上传需要 requests。先完成 structure 更新和 Gradle 构建，发布命令不会重新构建。工具查找 Better Loot Builds 及对应工程 build/libs 下的 better_loot_zibura-模组版本-游戏版本-加载器.jar，同名不同内容会中止。

```powershell
python tools/main.py publish --list
python tools/main.py publish --mc 26.2 26.3
python tools/main.py publish --mc 26.3 --loader fabric --platform modrinth --type beta
python tools/main.py publish --all
```

也可直接使用 python tools/publish.py 加相同参数。默认预览全部匹配加载器、两个平台及 release 渠道。--type 可选 release、beta、alpha。确认后在同一命令末尾加 --send 才会提交。

## 发布前

- 在 release/changelog/default.md 写本次通用更新日志。需要替换时新建同目录 26.3.md 等文件，整篇替换对应游戏版本的日志，两个加载器共用。空文件会阻止提交。每次发布前检查旧覆盖文件。
- 在 release/config.json 填入两个平台的项目 ID 字符串。按实际兼容性填写 [Modrinth environment](https://docs.modrinth.com/api/operations/createversion/) 和 [CurseForge sides](https://support.curseforge.com/support/solutions/articles/9000197321)，后者填 ["Client"]、["Server"] 或 ["Client","Server"]。所有工程共用运行环境。Fabric 默认要求 Fabric API。
- 通过本机环境变量 MODRINTH_TOKEN、CURSEFORGE_TOKEN 提供所选平台令牌，不写入配置文件。Modrinth 需要 VERSION_CREATE。
- 本机 workspace/publish-history.jsonl 按平台、项目和文件名跳过已成功提交的包。失败时停止，重跑前先核对远端，尤其是超时或中断后。本机记录不包含网页或其他电脑上传的版本。
