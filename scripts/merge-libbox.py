#!/usr/bin/env python3
"""Merge the three official SagerNet libbox AARs into one Android AAR.

Usage:
  python scripts/merge-libbox.py arm64.aar amd64.aar arm.aar app/libs/libbox.aar

Inputs must be the main (API 24) libbox.aar files produced by
`go run ./cmd/internal/build_libbox -target android -platform android/<arch>`.
No Java classes or native code are modified; only the JNI directories are combined.
"""
import hashlib
import os
import sys
import zipfile


def main() -> int:
    if len(sys.argv) != 5:
        print(__doc__)
        return 2
    arm64, x86_64, armv7, output = sys.argv[1:]
    inputs = {arm64: "arm64-v8a", x86_64: "x86_64", armv7: "armeabi-v7a"}
    for path in inputs:
        if not os.path.isfile(path):
            print("Missing input:", path, file=sys.stderr)
            return 1
    os.makedirs(os.path.dirname(os.path.abspath(output)), exist_ok=True)
    with zipfile.ZipFile(arm64) as base, zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as out:
        for item in base.infolist():
            out.writestr(item, base.read(item.filename))
        for path, abi in inputs.items():
            if abi == "arm64-v8a":
                continue
            with zipfile.ZipFile(path) as source:
                member = f"jni/{abi}/libbox.so"
                out.writestr(member, source.read(member))
    digest = hashlib.sha256(open(output, "rb").read()).hexdigest()
    print(f"Wrote {output} ({os.path.getsize(output)} bytes)")
    print("SHA-256:", digest)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
