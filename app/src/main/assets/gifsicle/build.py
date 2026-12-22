"""Rebuild the independent Gifsicle executable shipped in each ARM APK with NDK r27c."""
from pathlib import Path
import hashlib
import subprocess
import sys
import tarfile
import tempfile

root = Path(__file__).resolve().parents[2]
archive = Path(__file__).with_name("gifsicle-1.100.tgz")
assert hashlib.sha256(archive.read_bytes()).hexdigest() == "abc59ee738c8c09d97a5b5e473d00cb43316dbe4af941c4c2840e32ca01df386"
clang = next(Path(sys.argv[1]).glob("toolchains/llvm/prebuilt/*/bin/clang.exe" if sys.platform == "win32" else "toolchains/llvm/prebuilt/*/bin/clang"))
targets = {"arm64-v8a": "aarch64-linux-android29", "armeabi-v7a": "armv7a-linux-androideabi29"}
with tempfile.TemporaryDirectory() as tmp:
    with tarfile.open(archive) as tar:
        tar.extractall(tmp, filter="data")
    src = Path(tmp)/"gifsicle-1.100"
    cfg = (src/"config.h.in").read_text()
    defs = dict(GETTIMEOFDAY_PROTO=2, PACKAGE='"gifsicle"', VERSION='"1.100"', PACKAGE_VERSION='"1.100"',
                PATHNAME_SEPARATOR="'/'", RANDOM="random", SIZEOF_FLOAT=4, SIZEOF_UNSIGNED_INT=4,
                SIZEOF_UNSIGNED_LONG="__SIZEOF_LONG__", SIZEOF_VOID_P="__SIZEOF_POINTER__", STDC_HEADERS=1)
    for key in "CBRTF INT64_T INTTYPES_H MKSTEMP POW SNPRINTF STDINT_H STDIO_H STDLIB_H STRERROR STRINGS_H STRING_H SYS_SELECT_H SYS_STAT_H SYS_TIME_H SYS_TYPES_H TIME_H UINT64_T UINTPTR_T UNISTD_H U_INT_TYPES __SYNC_FETCH_AND_ADD".split():
        defs["HAVE_"+key] = 1
    (src/"config.h").write_text("\n".join(f"#define {k} {defs[k]}" if (k:=line.removeprefix("#undef ")) in defs else line for line in cfg.splitlines())+"\n")
    sources = ["src/"+name+".c" for name in "clp fmalloc giffunc gifread gifunopt kcolor merge optimize quantize support xform gifsicle gifwrite".split()]
    for abi, target in targets.items():
        dest = root/"jniLibs"/abi/"libgifsicle.so"
        dest.parent.mkdir(exist_ok=True, parents=True)
        subprocess.run([clang, "--target="+target, "-O2", "-fPIE", "-pie", "-s", "-Wl,-z,max-page-size=16384", "-DHAVE_CONFIG_H", "-I.", "-Iinclude", *sources, "-lm", "-o", dest],cwd=src,check=True)
