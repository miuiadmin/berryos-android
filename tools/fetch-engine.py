#!/usr/bin/env python3
"""Fetch the Android (aarch64) QEMU engine payload used by BerryOS Android.

Reconstructs:
  app/src/main/jniLibs/arm64-v8a/libberry-qemu-system-aarch64.so
  app/src/main/jniLibs/arm64-v8a/libberry-qemu-system-x86_64.so
  app/src/main/assets/engine/{VERSION,libs/,firmware/,share/qemu/}

Sources: Termux main repository (qemu-system-aarch64-headless, qemu-system-x86-64-headless,
11.1.4) and their runtime shared-library closure; EDK2 firmware from qemu-common.
The generated files are large and are ignored by git; run this once before building.
Requires llvm-readelf (from the Android NDK) and outbound HTTPS.
"""
from __future__ import annotations

import io
import os
import shutil
import subprocess
import sys
import tarfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REPO = "https://packages.termux.dev/apt/termux-main"
VERSION = "qemu-11.1.4-termux-1"
ROOTS = ["qemu-system-aarch64-headless", "qemu-system-x86-64-headless"]
SYSTEM_LIBS = {
    "libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so",
    "libstdc++.so", "libcgrouprc.so", "libbase.so",
}
FIRMWARE_MAP = {
    "edk2-aarch64-code.fd": "AAVMF_CODE.fd",
    "edk2-arm-vars.fd": "AAVMF_VARS.fd",
    "edk2-x86_64-code.fd": "OVMF_CODE.fd",
    "edk2-i386-vars.fd": "OVMF_VARS.fd",
}
FIRMWARE_SKIP = {
    "edk2-arm-code.fd", "edk2-loongarch64-code.fd", "edk2-loongarch64-vars.fd",
    "edk2-riscv-code.fd", "edk2-riscv-vars.fd", "edk2-aarch64-code.fd",
    "edk2-arm-vars.fd", "edk2-x86_64-code.fd", "edk2-i386-vars.fd",
    "edk2-i386-secure-code.fd", "edk2-x86_64-secure-code.fd",
}


def find_readelf() -> str:
    if os.environ.get("READELF"):
        return os.environ["READELF"]
    ndk_home = os.environ.get("ANDROID_NDK_HOME")
    candidates = []
    if ndk_home:
        candidates += list(Path(ndk_home).glob("toolchains/llvm/prebuilt/*/bin/llvm-readelf"))
    for base in (Path.home() / "android-sdk/ndk", Path(os.environ.get("ANDROID_HOME", "")) / "ndk"):
        if base.is_dir():
            candidates += sorted(base.glob("*/toolchains/llvm/prebuilt/*/bin/llvm-readelf"))
    for c in candidates:
        if c.is_file():
            return str(c)
    sys.exit("fetch-engine: llvm-readelf not found; set READELF=<path>")


def fetch(url: str) -> bytes:
    with urllib.request.urlopen(url, timeout=60) as r:
        return r.read()


def parse_index() -> dict:
    import gzip
    raw = fetch(f"{REPO}/dists/stable/main/binary-aarch64/Packages.gz")
    text = gzip.decompress(raw).decode()
    entries = {}
    for block in text.split("\n\n"):
        d = {}
        for line in block.splitlines():
            if ": " in line:
                k, v = line.split(": ", 1)
                d[k] = v
        if "Package" in d:
            entries[d["Package"]] = d
    return entries


def package_closure(entries: dict, roots: list[str]) -> set[str]:
    seen: set[str] = set()
    stack = list(roots)
    while stack:
        p = stack.pop()
        if p in seen:
            continue
        e = entries.get(p)
        if not e:
            sys.exit(f"fetch-engine: package missing from index: {p}")
        seen.add(p)
        for dep in e.get("Depends", "").split(","):
            dep = dep.strip().split(" ")[0].split("(")[0]
            if dep and dep not in seen:
                stack.append(dep)
    return seen


def deb_data(path: Path) -> bytes:
    data = path.read_bytes()
    off = 8  # !<arch>\n
    while off < len(data):
        hdr = data[off:off + 60]
        off += 60
        name = hdr[:16].decode().strip().rstrip("/")
        size = int(hdr[48:58].decode().strip())
        body = data[off:off + size]
        off += size + (size % 2)
        if name.startswith("data.tar"):
            return body
    raise ValueError(f"no data.tar in {path}")


def extract_packages(pkgs: set[str], entries: dict, cache: Path, root: Path) -> None:
    for pkg in sorted(pkgs):
        url_name = entries[pkg]["Filename"]
        deb = cache / Path(url_name).name
        if not deb.is_file():
            print("download", pkg)
            deb.write_bytes(fetch(f"{REPO}/{url_name}"))
        with tarfile.open(fileobj=io.BytesIO(deb_data(deb)), mode="r:*") as tf:
            for m in tf.getmembers():
                p = m.name
                keep = (
                    "/usr/lib/" in p
                    or p.endswith("/usr/bin/qemu-system-aarch64")
                    or p.endswith("/usr/bin/qemu-system-x86_64")
                    or "/usr/share/qemu/" in p
                )
                if not keep or m.isdir() or not (m.isfile() or m.issym() or m.islnk()):
                    continue
                idx = p.find("/usr/")
                dest = root / ("usr/" + p[idx + 5:])
                dest.parent.mkdir(parents=True, exist_ok=True)
                if m.issym():
                    if dest.exists() or dest.is_symlink():
                        dest.unlink()
                    os.symlink(m.linkname, dest)
                elif m.islnk():
                    src = root / m.linkname.lstrip("./")
                    if src.exists():
                        if dest.exists():
                            dest.unlink()
                        os.link(src, dest)
                else:
                    f = tf.extractfile(m)
                    if f is not None:
                        dest.write_bytes(f.read())


def dynamic(path: Path, readelf: str) -> str:
    return subprocess.run([readelf, "-d", str(path)], capture_output=True, text=True).stdout


def needed(path: Path, readelf: str) -> list[str]:
    import re
    out = dynamic(path, readelf)
    return re.findall(r"\(NEEDED\)\s+Shared library: \[([^\]]+)\]", out)


def main() -> None:
    readelf = find_readelf()
    cache = ROOT / "build" / "engine-cache"
    stage = ROOT / "build" / "engine-stage"
    for d in (cache, stage):
        d.mkdir(parents=True, exist_ok=True)
    entries = parse_index()
    pkgs = package_closure(entries, ROOTS)
    tq = stage / "termux"
    extract_packages(pkgs, entries, cache, tq)

    usr = tq / "usr"
    # Index termux libraries by exact filename.
    idx: dict[str, Path] = {}
    for p in (usr / "lib").rglob("*"):
        if p.name not in idx and (p.is_file() or p.is_symlink()):
            idx[p.name] = p

    bins = [usr / "bin" / "qemu-system-aarch64", usr / "bin" / "qemu-system-x86_64"]
    seen: set[Path] = set()
    needed_names: dict[str, Path] = {}
    stack: list[Path] = list(bins)
    while stack:
        p = stack.pop().resolve()
        if p in seen:
            continue
        seen.add(p)
        for n in needed(p, readelf):
            if n in SYSTEM_LIBS:
                continue
            src = idx.get(n)
            if src is None:
                sys.exit(f"fetch-engine: unresolved shared library {n} (needed by {p.name})")
            target = src.resolve()
            needed_names[n] = target
            if target not in seen:
                stack.append(target)

    jni = ROOT / "app/src/main/jniLibs/arm64-v8a"
    jni.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(bins[0], jni / "libberry-qemu-system-aarch64.so")
    shutil.copyfile(bins[1], jni / "libberry-qemu-system-x86_64.so")

    assets = ROOT / "app/src/main/assets/engine"
    if assets.exists():
        shutil.rmtree(assets)
    libs_dir = assets / "libs"
    libs_dir.mkdir(parents=True)
    for n, target in sorted(needed_names.items()):
        shutil.copyfile(target, libs_dir / n)

    fw_dir = assets / "firmware"
    fw_dir.mkdir(parents=True)
    qdir = usr / "share/qemu"
    for src_name, dst_name in FIRMWARE_MAP.items():
        shutil.copyfile(qdir / src_name, fw_dir / dst_name)

    share_dir = assets / "share/qemu"
    share_dir.mkdir(parents=True)
    for sub in ("keymaps", "dtb", "firmware"):
        if (qdir / sub).is_dir():
            shutil.copytree(qdir / sub, share_dir / sub)
    for f in qdir.iterdir():
        if (f.is_file() and f.name not in FIRMWARE_SKIP and f.name not in FIRMWARE_MAP
                and f.stat().st_size < 6 * 1024 * 1024):
            shutil.copyfile(f, share_dir / f.name)
    (assets / "VERSION").write_text(VERSION + "\n")

    lic = ROOT / "app/src/main/assets/licenses"
    lic.mkdir(parents=True, exist_ok=True)
    lines = [
        "Termux packages bundled in libs/ and jniLibs/ (source: https://github.com/termux/termux-packages):",
        "",
    ]
    for pkg in sorted(pkgs):
        lines.append(f"{pkg} {entries[pkg].get('Version', '?')}")
    (lic / "TERMUX-COMPONENTS.txt").write_text("\n".join(lines) + "\n")

    print(f"fetch-engine: ok · {len(needed_names)} libs · {len(list(libs_dir.iterdir()))} files in assets/engine")


if __name__ == "__main__":
    main()
