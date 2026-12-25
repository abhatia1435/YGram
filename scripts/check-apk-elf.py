"""Check contents without unpacking private APK data to disk."""
import re
import struct
import subprocess
import sys
import zipfile


def verify_strings(apk, path, aapt2):
    # Match GenerateStringResourceIdsAssetTask's little-endian ID/hash pairs.
    raw = apk.read("assets/string_resource_ids.bin")
    count, = struct.unpack_from("<I", raw)
    if count == 0 or len(raw) != 4 + 8 * count:
        raise ValueError("Invalid localization index")
    indexed = set(struct.iter_unpack("<II", raw[4:]))
    if len(indexed) != count:
        raise ValueError("Duplicate localization index entries")
    # Only retain resource IDs and names. Never log literal values.
    result = subprocess.run([aapt2, "dump", "resources", path], stdout=subprocess.PIPE, check=True)
    found = set()
    for token, name in re.findall(rb"resource (0x[0-9a-fA-F]+) string/([^\s]+)", result.stdout):
        code = 0
        # R.txt uses underscores for dots in AndroidX credential resource names.
        for char in name.replace(b".", b"_"):
            code = (31 * code + char) & 0xffffffff
        found.add((int(token, 16), code))
    missing = indexed - found
    if missing:
        raise ValueError(f"{len(missing)} indexed strings missing or renamed in APK")
    print(f"Verified all {count} localization IDs and name hashes.")


def check(path, aapt2):
    with zipfile.ZipFile(path) as apk:
        if apk.testzip() or len(set(apk.namelist())) != len(apk.namelist()):
            raise ValueError("Bad CRC or duplicate ZIP entry")
        libraries = [n for n in apk.namelist() if n.startswith("lib/") and n.endswith(".so")]
        if not libraries:
            raise ValueError("Missing native libraries")
        for name in libraries:
            data = apk.read(name)
            if not name.startswith("lib/arm64-v8a/") or data[:6] != b"\x7fELF\x02\x01" or struct.unpack_from("<H", data, 18)[0] != 183:
                raise ValueError("Unexpected ELF type in " + name)
            offset = struct.unpack_from("<Q", data, 32)[0]
            size, count = struct.unpack_from("<HH", data, 54)
            if size < 56 or offset + size * count > len(data):
                raise ValueError("Invalid program headers")
            loads = 0
            for pos in range(offset, offset + size * count, size):
                kind, _, start, address, _, _, _, alignment = struct.unpack_from("<IIQQQQQQ", data, pos)
                if kind == 1:
                    loads += 1
                    if alignment < 16384 or (address - start) % 16384:
                        raise ValueError("Incompatible load segment in " + name)
            if not loads:
                raise ValueError("No load segments in " + name)
        verify_strings(apk, path, aapt2)
        print(f"ZIP integrity and 16 KiB ELF alignment passed for {len(libraries)} libraries.")


if __name__ == "__main__":
    check(sys.argv[1], sys.argv[2])
