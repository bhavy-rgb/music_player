#!/usr/bin/env python3
"""Packs numbered .webp frames into one file the app reads in a single pass.

Layout:
  "SCORPBK1"          8 bytes, magic
  uint16 width        pixels
  uint16 height
  uint32 count
  count x (uint32 length, then the WebP bytes)

Keeping the frames as WebP means the app holds the compressed set in memory
(about 4 MB) and decodes only the window around the playhead.
"""
import struct
import sys
from pathlib import Path

MAGIC = b"SCORPBK1"


def webp_size(data: bytes) -> tuple[int, int]:
    if data[:4] != b"RIFF" or data[8:12] != b"WEBP":
        raise ValueError("not a WebP file")
    # VP8L carries the size in 14 bits; VP8X in 24-bit fields; VP8 in the keyframe header.
    chunk = data[12:16]
    if chunk == b"VP8 ":
        w, h = struct.unpack("<HH", data[26:30])
        return w & 0x3FFF, h & 0x3FFF
    if chunk == b"VP8L":
        bits = int.from_bytes(data[21:25], "little")
        return (bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1
    if chunk == b"VP8X":
        w = int.from_bytes(data[24:27], "little") + 1
        h = int.from_bytes(data[27:30], "little") + 1
        return w, h
    raise ValueError("unsupported WebP variant")


def main() -> int:
    if len(sys.argv) != 3:
        print("usage: pack-backdrop.py <frames-dir> <out-file>", file=sys.stderr)
        return 2

    frames = sorted(Path(sys.argv[1]).glob("*.webp"))
    if not frames:
        print("no frames found", file=sys.stderr)
        return 1

    blobs = [f.read_bytes() for f in frames]
    width, height = webp_size(blobs[0])

    out = bytearray(MAGIC)
    out += struct.pack("<HHI", width, height, len(blobs))
    for blob in blobs:
        out += struct.pack("<I", len(blob))
        out += blob

    target = Path(sys.argv[2])
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(out)

    total = len(out)
    print(f"packed {len(blobs)} frames at {width}x{height} into {target} ({total / 1_048_576:.1f} MiB)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
