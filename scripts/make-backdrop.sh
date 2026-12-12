#!/usr/bin/env bash
# Turns a video into the frame sequence Scorp uses as its landing backdrop.
#
#   ./scripts/make-backdrop.sh hero.mp4
#
# Two steps: ffmpeg writes one WebP per frame, then the packer concatenates
# them into a single file the app can read in one go. 15 fps and 640px wide is
# deliberate: this plays behind a scrim, so detail is wasted, and the whole
# sequence has to fit in memory without competing with the audio engine.
set -euo pipefail

src="${1:?usage: make-backdrop.sh <video>}"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

fps="${FPS:-15}"
width="${WIDTH:-640}"
quality="${QUALITY:-48}"

echo "extracting frames at ${fps}fps, ${width}px wide"
ffmpeg -y -i "$src" -an \
  -vf "fps=${fps},scale=${width}:-2" \
  -c:v libwebp -quality "$quality" -compression_level 6 \
  "$work/f_%04d.webp"

python3 "$root/scripts/pack-backdrop.py" "$work" \
  "$root/app/src/main/resources/backdrop/backdrop.bin"

echo "done"
