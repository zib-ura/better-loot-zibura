"""Build isolated BLZ conversion fixtures. Never write to production resources."""

import argparse
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

from python_util.version_profile import get_version_profile


ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "workspace" / "container-tests"
GROUPS = (
    ("apple", "milk_bucket"),
    ("honey_bottle", "water_bucket"),
    ("lava_bucket", "powder_snow_bucket"),
)
KIT = ("apple", "bucket", "honey_bottle", "lava_bucket", "bucket", "bowl", "cobblestone")
PREFIX = "data/better_loot_zibura/better_loot_zibura/item_unifications/convertible/"


def write_fixtures(pack, profile):
    for i, pair in enumerate(GROUPS):
        group = {"replace": True, "values": ["minecraft:" + name for name in pair]}
        pack.writestr(f"{PREFIX}blz_container_test_{i}.json", json.dumps(group))
    directory = "function" if profile.singular_data_dirs else "functions"
    pack.writestr(f"data/blztest/{directory}/kit.mcfunction",
                  "".join(f"give @s minecraft:{item} 1\n" for item in KIT))


def build(version, jar=None):
    profile = get_version_profile(version)
    OUT.mkdir(parents=True, exist_ok=True)
    if jar is None:
        metadata = {"description": "BLZ container tests - disposable world only"}
        fmt = profile.data_pack_format
        if profile.modern_pack_metadata:
            metadata.update(min_format=fmt, max_format=fmt)
        else:
            metadata["pack_format"] = fmt
        output = OUT / f"BLZ-container-test-{version}.zip"
        with ZipFile(output, "w", ZIP_DEFLATED) as pack:
            pack.writestr("pack.mcmeta", json.dumps({"pack": metadata}))
            write_fixtures(pack, profile)
    else:
        # Some loaders enumerate mod files directly and never see world datapacks.
        output = OUT / f"{jar.stem}-{version}-TEST-ONLY.jar"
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
    parser.add_argument("version", nargs="?", help="Minecraft version, e.g. 1.21.11")
    parser.add_argument("--jar", type=Path, help="Create a separate test copy of this BLZ build")
    args = parser.parse_args()
    if args.jar and not args.version:
        parser.error("--jar requires the Minecraft version")
    versions = [args.version] if args.version else sorted({
        p.name.split("-")[0] for p in (ROOT / "projects").glob("[0-9]*-*") if p.is_dir()
    })
    for version in versions:
        print(build(version, args.jar))
