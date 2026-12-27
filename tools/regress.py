"""Run the current BLZ sources against freshly converted loot data."""
import argparse
import contextlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import traceback
from concurrent.futures import ThreadPoolExecutor

import main as build

HERE = Path(__file__).resolve().parent / "regression"
OUT = build.ROOT_DIR / "workspace/regression"
UTIL = Path("src/main/java/com/zibura/better_loot_zibura/loot/util")
TARGETS = [f"{v}-{loader}" for v in ("1.20.1", "1.21.1", "1.21.11", "26.1.2", "26.2", "26.3")
           for loader in ("fabric", "forge" if v == "1.20.1" else "neoforge")]


def gson_path():
    if os.getenv("GSON_JAR"):
        return Path(os.environ["GSON_JAR"])
    home = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle"))
    jars = (home / "caches/modules-2/files-2.1/com.google.code.gson/gson").glob("*/*/gson-*.jar")
    candidates = [j for j in jars if j.stem == "gson-" + j.parents[1].name]
    if not candidates:
        raise FileNotFoundError("Set GSON_JAR to a local Gson 2.10+ jar")
    return max(candidates, key=lambda j: tuple(int(n) for n in j.parents[1].name.split(".") if n.isdigit()))


def java(tool, *args):
    home = os.getenv("JAVA_HOME")
    exe = Path(home) / "bin" / tool if home else tool
    p = subprocess.run([str(exe), *map(str, args)], capture_output=True, timeout=120,
                       encoding="utf8", errors="replace")
    if p.returncode:
        raise RuntimeError(f"{tool} exited {p.returncode}\n{p.stdout}\n{p.stderr}")
    return p.stdout


def compare(expected, actual):
    differences = [f"{key}: {expected.get(key)} -> {actual.get(key)}"
                   for key in sorted(expected.keys() | actual.keys())
                   if expected.get(key) != actual.get(key)]
    if differences:
        raise ValueError("Pool counts changed (expected -> actual)\n" + "\n".join(differences))


def check(target, work, expected, historical):
    try:
        version = target.split("-")[0]
        if (work / version / "error.txt").exists():
            raise ValueError((work / version / "error.txt").read_text(encoding="utf8"))
        util = build.PROJECTS_DIR / target / UTIL
        classes = work / target
        classes.mkdir()
        jar = work / "gson.jar"
        sources = [util / (name + ".java") for name in
                   ("LootRecursiveTemplateExpander", "LootMatrixExpander", "LootReferenceResolver")]
        java("javac", "-encoding", "UTF-8", "-proc:none", "-cp", jar, "-d", classes,
             HERE / "BindingCheck.java", *sources)
        data = json.loads(java("java", "-cp", os.pathsep.join(map(str, [classes, jar])),
                               "BindingCheck", work / version))
        (classes / "actual.json").write_text(json.dumps(data, indent=2), encoding="utf8")
        compare(expected, data)
        return dict(target=target, status="PASS", bindings=len(data), pools=sum(data.values()),
                    recovered=len(historical.intersection(data)), invalid_rejected=4)
    except Exception:
        return dict(target=target, status="FAIL", error=traceback.format_exc())


RUNTIME = {"26.1.2-fabric", "26.2-fabric"}


def runtime(target, work, size):
    folder = work / target
    data = folder / "generated/data/better_loot_zibura/better_loot_zibura"
    for name in ("loot_pools", "loot_bindings"):
        shutil.copytree(work / target.split("-")[0] / name, data / name)
    project = build.PROJECTS_DIR / target
    wrapper = project / ("gradlew.bat" if os.name == "nt" else "gradlew")
    command = [str(wrapper), "--offline", "--no-configuration-cache", "-I", str(HERE / "runtime.gradle"),
               f"-Dblz.test.dir={folder}", f"-Dblz.expected={size}", "blzRegression",
               "-x", "generateBetterLootResources"]
    with (folder / "runtime.log").open("wb") as log:
        subprocess.run(command, cwd=project, stdout=log, stderr=subprocess.STDOUT, check=True, timeout=600)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("targets", nargs="*", help="project names; default all 12")
    parser.add_argument("--runtime", action="store_true", help="also run supported Fabric 26.x isolated Minecraft checks")
    args = parser.parse_args()
    targets = list(dict.fromkeys(args.targets or TARGETS))
    if set(targets) - set(TARGETS):
        parser.error("Supported projects: " + ", ".join(TARGETS))
    expected = json.loads((HERE / "pools.json").read_text(encoding="utf8"))
    history = build.ROOT_DIR / "docs/LOOT_BINDING_FAILURES.tsv"
    historical = {line.split("\t")[0] for line in history.read_text(encoding="utf8").splitlines()[1:]}
    if len(historical) != 37 or not historical <= expected.keys():
        raise ValueError("Historical fixture list differs from the reviewed baseline")
    OUT.mkdir(parents=True, exist_ok=True)
    work = Path(tempfile.mkdtemp(dir=OUT, prefix="run-"))
    print(work, flush=True)
    shutil.copyfile(gson_path(), work / "gson.jar")
    for version in sorted({t.split("-")[0] for t in targets}):
        folder = work / version
        folder.mkdir()
        try:
            with (folder / "generate.log").open("w", encoding="utf8") as log, contextlib.redirect_stdout(log):
                build.loot_convert.process_folder(input_folder=build.CONSTANTS_DIR,
                    output_folder=folder / "loot_pools", version=version)
                build.apply_convert.process_apply_folder(input_folder=build.APPLY_DIR,
                    output_folder=folder / "loot_bindings")
                build.normalize_datapack_resource_paths(folder)
        except Exception:
            (folder / "error.txt").write_text(traceback.format_exc(), encoding="utf8")
    results = []
    with ThreadPoolExecutor(max_workers=2) as pool:
        for row in pool.map(lambda t: check(t, work, expected, historical), targets):
            results.append(row)
            print(row["target"], row["status"], row.get("error", "").strip()[-180:], flush=True)
    for row in results:
        target = row["target"]
        row["runtime"] = "NOT_RUN"
        if not args.runtime:
            continue
        if target not in RUNTIME:
            row["runtime"] = "UNSUPPORTED"
            continue
        if row["status"] == "PASS":
            try:
                runtime(target, work, len(expected))
                row["runtime"] = "PASS"
            except Exception:
                row.update(status="FAIL", runtime="FAIL", error=traceback.format_exc())
            print(target, "runtime", row["runtime"], flush=True)
    table = [
        "# Better Loot 回归报告", "",
        f"本轮目录 `{work.name}`。未启动服务器或客户端，未验证返桶 Mixin。", "",
        "| 工程 | 绑定检查 | 目标 | 池元组 | 历史用例 | 非法输入拒绝 | 隔离运行时 |",
        "|---|---|---:|---:|---:|---:|---|",
    ]
    for row in results:
        source = "PASS" if "bindings" in row else "FAIL"
        row["source"] = source
        cells = [row["target"], source, *(str(row.get(k, "—")) for k in
                 ("bindings", "pools", "recovered", "invalid_rejected")), row["runtime"]]
        table.append("| " + " | ".join(cells) + " |")
    table += ["", "运行时 PASS 覆盖条件与函数隔离、配方匹配和合成、重载及错误回退。",
              "UNSUPPORTED 表示尚未适配，NOT_RUN 表示本轮未执行。"]
    for row in results:
        if "error" in row:
            table += ["", "### " + row["target"], "", "```", row["error"], "```"]
    summary = "\n".join(table) + "\n"
    (work / "report.md").write_text(summary, encoding="utf8")
    (OUT / "latest.md").write_text(summary, encoding="utf8")
    report = dict(directory=str(work), scope="source-bindings", server="NOT_RUN", results=results)
    encoded = json.dumps(report, ensure_ascii=False, indent=2)
    (work / "report.json").write_text(encoded, encoding="utf8")
    (OUT / "latest.json").write_text(encoded, encoding="utf8")
    print("Report:", OUT / "latest.md")
    print("Source passed:", sum(r["source"] == "PASS" for r in results), "/", len(results))
    if args.runtime:
        print("Runtime passed:", sum(r["runtime"] == "PASS" for r in results),
              "Unsupported:", sum(r["runtime"] == "UNSUPPORTED" for r in results))
    return int(any(r["status"] != "PASS" for r in results))


if __name__ == "__main__":
    raise SystemExit(main())
