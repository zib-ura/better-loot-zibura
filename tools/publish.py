"""Publish existing Better Loot builds. Offline preview unless --send is given."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
RELEASE = ROOT / "release"
LOADERS = {"fabric": "Fabric", "forge": "Forge", "neoforge": "NeoForge"}
TOKENS = {"modrinth": "MODRINTH_TOKEN", "curseforge": "CURSEFORGE_TOKEN"}


def projects():
    for path in sorted((ROOT / "projects").glob("*/gradle.properties")):
        mc, _, loader = path.parent.name.partition("-")
        if loader in LOADERS:
            yield mc, loader, path


def prepare(mc, loader, path):
    props = dict(re.findall(r"(?m)^([\w.]+)[ \t]*=[ \t]*(.*)$", path.read_text("utf8")))
    version = (props.get("mod_version") or props["version"]).strip()
    if props["minecraft_version"].strip() != mc:
        raise ValueError(f"游戏版本不一致 {path}")
    name = f"better_loot_zibura-{version}-{mc}-{loader}.jar"
    jar = path.parent / "build/libs" / name
    copies = list((ROOT / "Better Loot Builds").rglob(name))
    if jar.exists():
        copies.append(jar)
    if len({hashlib.sha256(p.read_bytes()).digest() for p in copies}) > 1:
        raise ValueError(f"同名构建内容不同 {copies}")
    log = RELEASE / "changelog" / f"{mc}.md"
    if not log.exists():
        log = log.with_name("default.md")
    notes = log.read_text("utf-8-sig").strip()
    return version, copies[0] if copies else jar, log, notes


def metadata(platform, cfg, mc, loader, version, notes, channel):
    title = f"Better Loot Zibura {version} [{mc} {LOADERS[loader]}]"
    fabric = loader == "fabric"
    if platform == "modrinth":
        return dict(project_id=cfg["project_id"], name=title,
                    version_number=f"{version}-{mc}-{loader}", changelog=notes,
                    game_versions=[mc], loaders=[loader], version_type=channel,
                    environment=cfg["environment"], featured=False, status="listed",
                    file_parts=["file"], primary_file="file",
                    dependencies=[dict(project_id="P7dR8mSH", dependency_type="required")] if fabric else [])
    return dict(displayName=title, changelog=notes, changelogType="markdown",
                gameVersionNames=[mc, LOADERS[loader], *cfg["sides"]], releaseType=channel,
                relations=dict(projects=[dict(slug="fabric-api", type="requiredDependency")] if fabric else []))


def upload(platform, project, jar, data):
    import requests
    headers = {"User-Agent": "Zibura/BetterLootPublisher/1.0"}
    token = os.environ[TOKENS[platform]]
    if platform == "modrinth":
        url = "https://api.modrinth.com/v2/version"
        headers["Authorization"] = token
        field = "data"
    else:
        url = f"https://minecraft.curseforge.com/api/projects/{project}/upload-file"
        headers["X-Api-Token"] = token
        field = "metadata"
    with jar.open("rb") as stream:
        response = requests.post(url, headers=headers, timeout=(15, 180), allow_redirects=False,
                                 files={field: (None, json.dumps(data), "application/json"),
                                        "file": (jar.name, stream, "application/java-archive")})
    if not 200 <= response.status_code < 300:
        raise SystemExit(f"{platform} HTTP {response.status_code} {response.text[:500]}")
    return response.json()["id"]


def main():
    jobs = list(projects())
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--mc", nargs="+", choices=sorted({j[0] for j in jobs}))
    group.add_argument("--all", action="store_true")
    group.add_argument("--list", action="store_true")
    parser.add_argument("--loader", choices=LOADERS)
    parser.add_argument("--platform", choices=TOKENS)
    parser.add_argument("--type", choices=["release", "beta", "alpha"], default="release")
    parser.add_argument("--send", action="store_true", help="真实上传")
    args = parser.parse_args()
    cfg = json.loads((RELEASE / "config.json").read_text("utf-8-sig"))
    selected = [(m, l, p) for m, l, p in jobs if (not args.mc or m in args.mc)
                and (not args.loader or l == args.loader)]
    if args.list:
        for mc, loader, _ in selected:
            print(mc, loader)
        return
    if not selected or set(args.mc or []) - {j[0] for j in selected}:
        parser.error("所选游戏版本没有对应加载器")
    history = ROOT / "workspace/publish-history.jsonl"
    done = set(history.read_text("utf8").splitlines()) if history.exists() else set()
    queue, errors = [], set()
    for mc, loader, path in selected:
        version, jar, log, notes = prepare(mc, loader, path)
        print(jar, log.name, notes or "[空日志]")
        if not notes:
            errors.add(f"请填写 {log}")
        if not jar.is_file() or not zipfile.is_zipfile(jar):
            errors.add(f"缺少有效构建 {jar.name}")
        for platform in ([args.platform] if args.platform else TOKENS):
            settings = cfg[platform]
            project = settings["project_id"]
            data = metadata(platform, settings, mc, loader, version, notes, args.type)
            key = json.dumps([platform, project, jar.name])
            if key in done:
                print(platform, "本机已上传，跳过")
                continue
            print(platform, project, json.dumps(data, ensure_ascii=False))
            if not project or (platform == "curseforge" and not project.isdigit()):
                errors.add(f"请配置 {platform} project_id")
            if platform == "modrinth" and not settings["environment"]:
                errors.add("请配置 Modrinth environment")
            if platform == "curseforge" and (not settings["sides"] or
                    set(settings["sides"]) - {"Client", "Server"}):
                errors.add("请配置 CurseForge sides")
            if args.send and not os.getenv(TOKENS[platform]):
                errors.add(f"缺少 {TOKENS[platform]}")
            queue.append((platform, project, jar, data, key))
    print("待上传", len(queue))
    for error in sorted(errors):
        print(error)
    if not args.send:
        print("仅预览，未上传")
        return
    if errors:
        raise SystemExit("检查未通过，未上传")
    history.parent.mkdir(exist_ok=True)
    for platform, project, jar, data, key in queue:
        result = upload(platform, project, jar, data)
        with history.open("a", encoding="utf8") as stream:
            print(key, file=stream)
        print(platform, jar.name, result)


if __name__ == "__main__":
    main()
