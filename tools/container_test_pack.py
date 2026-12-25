"""Build isolated BLZ conversion fixtures. Never write to production resources."""

import argparse
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

from python_util.version_profile import get_version_profile


ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "workspace" / "container-tests"
SHARED_VERSIONS = ("1.20.1", "1.21.1")
GROUPS = (
    ("apple", "milk_bucket"),
    ("honey_bottle", "water_bucket"),
    ("lava_bucket", "powder_snow_bucket"),
)
KIT = ("apple", "bucket", "honey_bottle", "lava_bucket", "bucket", "bowl", "cobblestone")
PREFIX = "data/better_loot_zibura/better_loot_zibura/item_unifications/convertible/"


def write_fixtures(pack, profile=None):
    for i, pair in enumerate(GROUPS):
        group = {"replace": True, "values": ["minecraft:" + name for name in pair]}
        pack.writestr(f"{PREFIX}blz_container_test_{i}.json", json.dumps(group))
    kit = "".join(f"give @s minecraft:{item} 1\n" for item in KIT)
    directories = ("functions", "function") if profile is None else (
        "function" if profile.singular_data_dirs else "functions",
    )
    for directory in directories:
        pack.writestr(f"data/blztest/{directory}/kit.mcfunction", kit)


def condition_binding():
    def pool(item, condition=None):
        row = [[{"items": [{"id": "minecraft:" + item}]}], 1, 1]
        if condition is not None:
            row.append({"customCondition": condition})
        return row

    biome = "better_loot_zibura:match_biome_registry"
    rows = [
        pool("apple", {"condition": biome, "registry_key": ["minecraft:nether_wastes", "#minecraft:is_overworld"]}),
        pool("diamond", [{"condition": "minecraft:random_chance", "chance": 1.0},
                         {"condition": "blztest:invalid"}]),
        pool("emerald", {"condition": biome, "registry_key": ["minecraft:the_end", "minecraft:nether_wastes"]}),
        pool("stick"),
    ]
    return {"target": "blztest:conditions", "config": [[rows, 1]]}


def build_shared():
    directory = OUT / "shared"
    directory.mkdir(parents=True, exist_ok=True)
    formats = [get_version_profile(v).data_pack_format for v in SHARED_VERSIONS]
    recipe = "convertible/blz_container_test_0/minecraft/apple/to/minecraft/milk_bucket.json"
    for name in ("container-test", "conditions", "reload", "id-override"):
        output = directory / f"BLZ-{name}.zip"
        # 1.20.1 reads pack_format only. 1.21.1 checks the inclusive range.
        metadata = {"description": f"BLZ {name} (1.20.1 / 1.21.1) - test only",
                    "pack_format": formats[0], "supported_formats": formats}
        with ZipFile(output, "w", ZIP_DEFLATED) as pack:
            pack.writestr("pack.mcmeta", json.dumps({"pack": metadata}))
            if name == "container-test":
                write_fixtures(pack)
            elif name == "conditions":
                pack.writestr("data/blztest/better_loot_zibura/loot_bindings/conditions.json",
                              json.dumps(condition_binding()))
                for folder in ("loot_tables", "loot_table"):
                    pack.writestr(f"data/blztest/{folder}/conditions.json",
                                  json.dumps({"type": "minecraft:chest", "pools": []}))
            elif name == "reload":
                pack.writestr(PREFIX + "blz_container_test_0.json", json.dumps(
                    {"replace": True, "values": ["minecraft:carrot", "minecraft:milk_bucket"]}))
            else:
                for folder, key in (("recipes", "item"), ("recipe", "id")):
                    pack.writestr(f"data/better_loot_zibura/{folder}/{recipe}", json.dumps({
                        "type": "minecraft:crafting_shapeless",
                        "ingredients": [{"item": "minecraft:apple"}, {"item": "minecraft:bucket"}],
                        "result": {key: "minecraft:golden_apple"},
                    }))
        yield output


def build(version, jar=None):
    profile = get_version_profile(version)
    directory = OUT / version
    directory.mkdir(parents=True, exist_ok=True)
    if jar is None:
        metadata = {"description": "BLZ container tests - disposable world only"}
        fmt = profile.data_pack_format
        if profile.modern_pack_metadata:
            metadata.update(min_format=fmt, max_format=fmt)
        else:
            metadata["pack_format"] = fmt
        output = directory / f"BLZ-container-test-{version}.zip"
        with ZipFile(output, "w", ZIP_DEFLATED) as pack:
            pack.writestr("pack.mcmeta", json.dumps({"pack": metadata}))
            write_fixtures(pack, profile)
    else:
        # Some loaders enumerate mod files directly and never see world datapacks.
        output = directory / f"{jar.stem}-{version}-TEST-ONLY.jar"
        with ZipFile(jar) as source:
            names = source.namelist()
            if not any(n.endswith("/loot/util/ItemLookup.class") for n in names):
                raise ValueError("Expected a built Better Loot JAR with ItemLookup")
            if any(n.startswith(PREFIX + "blz_container_test_") or
                   n.startswith("data/blztest/") or
                   n.upper().endswith((".SF", ".RSA", ".DSA", ".EC")) for n in names):
                raise ValueError("Use an unsigned, unmodified build without test fixtures")
            with ZipFile(output, "x", ZIP_DEFLATED) as pack:
                for entry in source.infolist():
                    pack.writestr(entry, source.read(entry))
                write_fixtures(pack, profile)
    with ZipFile(output) as pack:
        bad = pack.testzip()
        if bad:
            raise ValueError(f"Invalid archive entry: {bad}")
    return output


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version", nargs="?", help="Minecraft version, defaults to 1.20.1 and 1.21.1")
    parser.add_argument("--jar", type=Path, help="Create a separate test copy of this BLZ build")
    args = parser.parse_args()
    if args.jar and not args.version:
        parser.error("--jar requires the Minecraft version")
    if not args.jar and (not args.version or args.version in SHARED_VERSIONS):
        for output in build_shared():
            print(output)
    else:
        print(build(args.version, args.jar))
