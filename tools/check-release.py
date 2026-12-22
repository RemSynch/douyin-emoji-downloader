"""Validate manual release inputs before loading credentials or building APKs."""
import re
import sys
from pathlib import Path

version, code, inventory = sys.argv[1:]
if not re.fullmatch(r"(?:0|[1-9][0-9]{0,8})(?:\.(?:0|[1-9][0-9]{0,8})){2}", version):
    sys.exit("Use MAJOR.MINOR.PATCH without a v prefix or leading zeros.")
if not re.fullmatch(r"[1-9][0-9]{0,9}", code) or int(code) > 2_100_000_000:
    sys.exit("versionCode must be an integer in 1..2100000000.")
entries = Path(inventory).read_text(encoding="utf-8").splitlines()
if f"v{version}" in entries:
    sys.exit("Tag or draft already exists. Choose a new version.")
codes = [int(m[1]) for name in entries
         if (m := re.fullmatch(r"douyin-emoji-v.*-code([0-9]+)-(?:arm64-v8a|armeabi-v7a)\.apk", name))]
# 28 was the last local build before the automated release workflow.
previous = max([28, *codes])
if int(code) <= previous:
    sys.exit(f"versionCode must exceed {previous}, including earlier drafts.")
