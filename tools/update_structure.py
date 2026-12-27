"""Batch import structure mods. Run with Python 3.11+."""
import json
import shutil
import argparse
import hashlib
import io
import os
import re
from functools import lru_cache
from urllib.request import Request, urlopen, build_opener, HTTPRedirectHandler
from urllib.parse import quote, urlsplit, urlencode
import tempfile
from datetime import datetime
from pathlib import Path, PureWindowsPath
from zipfile import ZipFile

from python_util.structure_mod_ids import read_mod_ids

ROOT = Path(__file__).resolve().parents[1]
META = {"fabric.mod.json", "META-INF/mods.toml", "META-INF/neoforge.mods.toml", "mcmod.info"}


META.update({"quilt.mod.json", "pack.mcmeta", "pack.png", "mod.info", "mods.toml",
             "neoforge.mods.toml", "fabric.mod.json5", "version.json"})


def keep(name):
    lower = name.lower()
    if lower.endswith((".jar", ".class", ".zip")):
        return False
    if name.startswith("data/") or lower in META or lower.startswith("meta-inf/"):
        return True
    return "/" not in name and (lower.startswith(("license", "licence", "notice", "credits", "authors", "readme", "changelog", "icon.", "logo."))
                                or lower.endswith((".properties", ".mixins.json")))


def unpack(source, stage, loader):
    count = size = 0
    with ZipFile(source) as archive:
        for item in archive.infolist():
            name = item.filename
            if item.is_dir() or not keep(name):
                continue
            parts = name.split("/")
            if any(p in ("", ".", "..") or p.endswith((" ", ".")) or
                   any(c in p for c in '\\:*?"<>|') or PureWindowsPath(p).is_reserved()
                   for p in parts):
                raise ValueError(f"非法路径 {name}")
            size += item.file_size
            if size > 2**30:
                raise ValueError("单包解压超过 1 GiB")
            dest = stage.joinpath(*parts)
            dest.parent.mkdir(parents=True, exist_ok=True)
            with archive.open(item) as src, dest.open("xb") as out:
                shutil.copyfileobj(src, out)
            count += int(name.startswith("data/"))
    if not count:
        raise ValueError("根目录没有 data 文件")
    info = read_mod_ids(stage, loader)
    if not info["mod_ids"]:
        raise ValueError("无法识别模组 ID")
    if loader == "fabric" and info["metadata"] != "fabric.mod.json" or (
        loader != "fabric" and info["metadata"] == "fabric.mod.json"
    ) or (loader == "forge" and info["metadata"] == "META-INF/neoforge.mods.toml"):
        raise ValueError("加载器不匹配")
    return info, count


def install(plan, manifest, records, backups, temp):
    pending = temp / manifest.name
    pending.write_text(json.dumps(records, ensure_ascii=False, indent=2) + "\n", encoding="utf8")
    for backup in backups.values():
        backup.mkdir(parents=True)
        shutil.copy2(manifest, backup)
    moved, added = [], []
    try:
        for stage, old, new in plan:
            if old:
                saved = backups[new.parent.name] / old.name
                old.rename(saved)
                moved.append((old, saved))
            stage.rename(new)
            added.append((stage, new))
        pending.replace(manifest)
    except BaseException:
        for stage, new in reversed(added):
            new.rename(stage)
        for old, saved in reversed(moved):
            saved.rename(old)
        raise



def fetch(url, limit):
    request = Request(url, headers={"User-Agent": "Zibura/BetterLoot-StructureUpdater/1.0"})
    with urlopen(request, timeout=45) as response:
        content = response.read(limit + 1)
    if len(content) > limit:
        raise ValueError("下载超过大小限制")
    return content


@lru_cache(None)
def versions(project):
    return json.loads(fetch("https://api.modrinth.com/v2/project/" + quote(project, safe="") + "/version", 32 << 20))


def latest(source, version, loader):
    if isinstance(source, dict):
        source = source[loader]
    for project in source if isinstance(source, list) else [source]:
        for release in sorted(versions(project), key=lambda v: v["date_published"], reverse=True):
            if version not in release["game_versions"] or loader not in release["loaders"]:
                continue
            if release["version_type"] != "release":
                continue
            for file in release["files"]:
                if file["primary"] and file["filename"].lower().endswith(".jar"):
                    return dict(file, provider="Modrinth", published=release["date_published"])
    raise ValueError("没有匹配版本和加载器的正式版")


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def curse_api(endpoint, **params):
    url = "https://api.curseforge.com/v1/" + endpoint + "?" + urlencode(params)
    req = Request(url, headers={"x-api-key": os.environ["CURSEFORGE_API_KEY"], "Accept": "application/json"})
    with build_opener(NoRedirect).open(req, timeout=30) as response:
        return json.load(response)["data"]


def curse_latest(source, version, loader):
    if isinstance(source, dict):
        source = source[loader]
    for project in source if isinstance(source, list) else [source]:
        if not str(project).isdigit():
            raise ValueError("请在 curseforge_sources.json 填写数字项目 ID")
        project_id = int(project)
        files = curse_api(f"mods/{project_id}/files", gameVersion=version,
                          modLoaderType={"forge": 1, "fabric": 4, "neoforge": 6}[loader], pageSize=50)
        for f in sorted(files, key=lambda item: item["fileDate"], reverse=True):
            if (f["releaseType"] != 1 or not f.get("isAvailable") or not f.get("downloadUrl")
                    or not f["fileName"].lower().endswith(".jar") or version not in f["gameVersions"]
                    or loader not in [v.lower() for v in f["gameVersions"]]):
                continue
            for h in f["hashes"]:
                if h["algo"] == 1:
                    return dict(filename=f["fileName"], url=f["downloadUrl"], hashes={"sha1": h["value"].lower()},
                                provider="CurseForge", published=f["fileDate"])
    raise ValueError("无可下载的匹配正式版，请核对 CurseForge 项目 ID")


def candidates(sources, modid, version, loader):
    files = []
    for provider, lookup in [("Modrinth", latest), ("CurseForge", curse_latest)]:
        if provider not in sources:
            continue
        if provider == "CurseForge" and not sources[provider].get(modid):
            print("  未配置 CurseForge 数字项目 ID，仅查询 Modrinth")
            continue
        try:
            file = lookup(sources[provider].get(modid, modid), version, loader)
            file["timestamp"] = datetime.fromisoformat(file["published"]).timestamp()
            files.append(file)
        except Exception as exc:
            print(f"  {provider} 查询失败，{exc}")
    return sorted(files, key=lambda f: f["timestamp"], reverse=True)


def download(file, stage, loader, modid):
    url = urlsplit(file["url"])
    host = url.hostname or ""
    allowed = (host == "cdn.modrinth.com" if file["provider"] == "Modrinth"
               else host.endswith((".forgecdn.net", ".curseforge.com")))
    if url.scheme != "https" or not allowed:
        raise ValueError("下载来源异常")
    raw = fetch(file["url"], 256 << 20)
    algo = "sha512" if file["provider"] == "Modrinth" else "sha1"
    if hashlib.new(algo, raw).hexdigest() != file["hashes"][algo]:
        raise ValueError("下载校验失败")
    info, count = unpack(io.BytesIO(raw), stage, loader)
    info["sha512"] = hashlib.sha512(raw).hexdigest()
    info["sha1"] = hashlib.sha1(raw).hexdigest()
    info["provider"] = file["provider"]
    info["published"] = file["published"]
    info["metadata_revision"] = 2
    if info["mod_ids"] != [modid]:
        raise ValueError(f"包内 ID 不符 {info['mod_ids']}")
    return info, count


def prepare(target, selected, temp, records, sources):
    version, loader = target.name.rsplit("-", 1)
    entries = records[target.name]["mods"]
    plan = []
    for index, modid in enumerate(selected):
        print(f"[{index+1}/{len(selected)}] {modid}", flush=True)
        try:
            matches = [e for e in entries if modid in e["mod_ids"]]
            if len(matches) > 1 or matches and matches[0]["mod_ids"] != [modid]:
                raise ValueError("清单 ID 冲突")
            entry = matches[0] if matches else None
            old = target / entry["mod_folder"] if entry else None
            if old:
                if old.parent != target or old.resolve().parent != target.resolve():
                    raise ValueError("清单目录异常")
                if not old.exists():
                    old = None
                elif read_mod_ids(old, loader)["mod_ids"] not in ([], [modid]):
                    raise ValueError("本地 ID 与清单不符")
            for file in candidates(sources, modid, version, loader):
                print(" ", file["provider"], file["filename"])
                if old and entry.get("published") and datetime.fromisoformat(entry["published"]).timestamp() > file["timestamp"]:
                    print("  保留本地较新的版本")
                    break
                if (old and (old / "data").is_dir() and entry.get("metadata_revision") == 2
                        and all(entry.get(k) == v for k, v in file["hashes"].items())):
                    print("  已是最新版")
                    break
                stage = temp / f"{index}-{file['provider']}"
                try:
                    info, count = download(file, stage, loader, modid)
                except Exception as exc:
                    print(f"  {file['provider']} 下载或解包失败，{exc}")
                    continue
                name = file["filename"][:-4]
                if not name or re.search(r'[<>:"/\\|?*]', name) or name.endswith((" ", ".")):
                    raise ValueError("远程文件名异常")
                if old and ".jar-" in old.name:
                    name += ".jar-" + old.name.split(".jar-", 1)[1]
                new = target / name
                if new.exists() and new != old or any(n == new for _, _, n in plan):
                    raise ValueError("目标目录已被占用")
                if entry:
                    entries.remove(entry)
                entries.append({"mod_folder": name, **info})
                plan.append((stage, old, new))
                print(f"  {old.name if old else '新增'} -> {name} ({count} 个数据文件)")
                break
            else:
                print("  无可用来源，跳过")
        except Exception as exc:
            print(f"  跳过 {modid}，{exc}")
    entries.sort(key=lambda e: e["mod_folder"].casefold())
    return plan


def parse_ids(values):
    return list(dict.fromkeys(filter(None, re.split(r"[,，\s]+", " ".join(values)))))


def select_targets(values, targets):
    tokens = parse_ids(values)
    if len(tokens) == 1 and tokens[0].lower() in ("a", "all", "全部"):
        return targets
    chosen = []
    for token in tokens:
        if token in targets:
            chosen.append(token)
        elif token.isdecimal() and 1 <= int(token) <= len(targets):
            chosen.append(targets[int(token)-1])
        else:
            raise ValueError(f"无效目标 {token}")
    if not chosen:
        raise ValueError("请指定至少一个目标")
    return list(dict.fromkeys(chosen))


def default_ids(base, choice, records, parser):
    entries = records[choice]["mods"]
    listed = {e["mod_folder"] for e in entries}
    for folder in (base / choice).iterdir():
        if folder.is_dir() and folder.name not in listed:
            info = read_mod_ids(folder, choice.rsplit("-", 1)[1])
            if info["mod_ids"]:
                entries.append({"mod_folder": folder.name, **info})
    ids = [i for e in entries for i in e["mod_ids"]]
    print(choice, "已有 ID", ", ".join(ids))
    requested = Path(__file__).with_name("structure_requests.json")
    extra = []
    if requested.exists():
        try:
            config = json.loads(requested.read_text(encoding="utf-8-sig"))
            if not isinstance(config, dict) or any(
                not isinstance(group, list) or not all(isinstance(i, str) for i in group)
                for group in config.values()
            ):
                parser.error("structure_requests.json 每个版本的值应为 ID 字符串数组")
            extra = parse_ids(config.get("*", []) + config.get(choice, []))
        except ValueError as exc:
            parser.error(f"structure_requests.json 格式错误，{exc}")
    missing = [i for i in extra if i not in ids]
    if missing:
        print("清单外待下载 ID", ", ".join(missing))
    return parse_ids(ids + extra)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mod_ids", nargs="*", help="可直接传入多个模组 ID")
    parser.add_argument("--target", action="append", help="版本名或编号，可重复或用逗号分隔，all 全选")
    parser.add_argument("--ids", nargs="+")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    base = ROOT / "resources" / "structure"
    manifest = base.parent / "structure_mod_ids.json"
    records = json.loads(manifest.read_text(encoding="utf-8-sig"))
    sources = {"Modrinth": json.loads(Path(__file__).with_name("structure_sources.json").read_text(encoding="utf-8-sig"))}
    if os.getenv("CURSEFORGE_API_KEY"):
        sources["CurseForge"] = json.loads(Path(__file__).with_name("curseforge_sources.json").read_text(encoding="utf-8-sig"))
        print("下载源 Modrinth + CurseForge，优先使用发布较晚的正式版")
    else:
        print("未设置 CURSEFORGE_API_KEY，本次仅使用 Modrinth")
    targets = sorted(k for k in records if (base / k).is_dir())
    values = args.target
    if not values:
        for i, name in enumerate(targets, 1):
            print(f"{i:2}  {name}")
        value = input("选择版本编号（可多选，如 1,2,4），A 全选，回车取消 > ").strip()
        if not value:
            return
        values = [value]
    try:
        choices = select_targets(values, targets)
    except ValueError as exc:
        parser.error(str(exc))
    defaults = {key: default_ids(base, key, records, parser) for key in choices}
    supplied = args.mod_ids + (args.ids or [])
    if not supplied and not args.target:
        value = input("输入新旧模组 ID（仅处理输入项），回车更新已有并补下载 > ").strip()
        if value:
            supplied = [value]
    selected = parse_ids(supplied)
    if supplied and not selected:
        parser.error("请填写有效的模组 ID")
    work = ROOT / "workspace"
    work.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=work) as tmp:
        temp = Path(tmp)
        plan = []
        counts = {}
        for i, choice in enumerate(choices, 1):
            print(f"\n[{i}/{len(choices)}] {choice}")
            stage = temp / choice
            stage.mkdir()
            items = prepare(base / choice, selected or defaults[choice], stage, records, sources)
            counts[choice] = len(items)
            plan.extend(items)
        print("\n各版本可更新数量")
        for key, count in counts.items():
            print(f"  {key}  {count}")
        if not plan or args.dry_run:
            print(f"可更新 {len(plan)} 个，未写入资源目录")
            return
        print(f"共 {len(plan)} 项。旧目录分别备份，新目录只保留 data 和模组原始元数据。")
        if input("输入 Y 确认更新，其他键取消 > ").strip().lower() != "y":
            return
        stamp = datetime.now().strftime("%Y%m%d_%H%M%S_%f")
        backups = {key: work / "structure_backups" / key / stamp for key, count in counts.items() if count}
        for path in backups.values():
            print("备份位置", path)
        install(plan, manifest, records, backups, temp)
        print("更新完成，已同步 structure_mod_ids.json")


if __name__ == "__main__":
    main()
