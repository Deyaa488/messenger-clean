#!/usr/bin/env python3
"""
================================================================================
COPYRIGHT & EXPERIMENTAL-USE NOTICE (READ BEFORE ANY PUBLIC DISTRIBUTION)
================================================================================
This script downloads and optimizes `AppleColorEmoji-Linux.ttf` from
https://github.com/samuelngs/apple-emoji-ttf for PERSONAL EXPERIMENTAL USE ONLY.

- The Apple Color Emoji font artwork and design are the exclusive property of
  Apple Inc. ("Apple" is a registered trademark of Apple Inc.).
- This font MUST NOT be shipped in any public, commercial, or Google Play
  release without appropriate licensing.
- Before any public release, replace this font with an open-license alternative
  such as Twemoji (CC-BY 4.0) or OpenMoji (CC-BY-SA 4.0) or Fluent Emoji (MIT).
================================================================================
"""

from __future__ import annotations

import hashlib
import io
import os
import sys
import urllib.request
from pathlib import Path

from fontTools.ttLib import TTFont
from PIL import Image

RELEASE_URL = (
    "https://github.com/samuelngs/apple-emoji-ttf/releases/download/"
    "macos-26-20260722-484daf4e/AppleColorEmoji-Linux.ttf"
)
EXPECTED_SHA256 = "e37c7af6265ac4a0af6d57bc65e86109a776d9966e8343334557f63da482516f"
USER_AGENT = (
    "Mozilla/5.0 (compatible; Google-Agent; "
    "+https://developers.google.com/crawling/docs/crawlers-fetchers/google-agent)"
)


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def download_source(cache_path: Path) -> None:
    if cache_path.exists() and sha256_file(cache_path) == EXPECTED_SHA256:
        print(f"[emoji-opt] Using verified cached source: {cache_path}")
        return
    cache_path.parent.mkdir(parents=True, exist_ok=True)
    print(f"[emoji-opt] Downloading {RELEASE_URL} ...")
    import subprocess
    subprocess.run(
        ["curl", "-fSL", "--retry", "3", "-A", USER_AGENT, "-o", str(cache_path), RELEASE_URL],
        check=True,
    )
    actual = sha256_file(cache_path)
    if actual != EXPECTED_SHA256:
        cache_path.unlink(missing_ok=True)
        raise RuntimeError(f"SHA-256 mismatch: expected {EXPECTED_SHA256}, got {actual}")
    print(f"[emoji-opt] Verified source SHA-256 ({cache_path.stat().st_size / (1024*1024):.1f} MB)")


def quantize_png_bytes(raw: bytes, max_dim: int = 64) -> bytes:
    """Downscale (if larger than max_dim) and palette-quantize PNG with alpha for massive size savings."""
    with Image.open(io.BytesIO(raw)) as im:
        im = im.convert("RGBA")
        if max(im.size) > max_dim:
            im.thumbnail((max_dim, max_dim), Image.Resampling.LANCZOS)
        # FastOctree (method=2) supports RGBA palette quantization cleanly
        quantized = im.quantize(colors=256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.FLOYDSTEINBERG)
        buf = io.BytesIO()
        quantized.save(buf, format="PNG", optimize=True)
        opt = buf.getvalue()
        return opt if len(opt) < len(raw) else raw


def optimize_cbdt_font(src_path: Path, out_path: Path, target_ppem: int = 64) -> None:
    font = TTFont(str(src_path))
    if "CBDT" not in font or "CBLC" not in font:
        raise RuntimeError("Source font does not contain CBDT/CBLC bitmap tables")

    cblc = font["CBLC"]
    cbdt = font["CBDT"]
    strikes = list(zip(cblc.strikes, cbdt.strikeData))
    ppems = [s[0].bitmapSizeTable.ppemX for s in strikes]
    print(f"[emoji-opt] Source CBDT strikes (ppem): {ppems}")

    # Pick the single strike closest to target_ppem (>= target_ppem preferred, else largest)
    best_idx = min(
        range(len(strikes)),
        key=lambda i: (0 if ppems[i] >= target_ppem else 1, abs(ppems[i] - target_ppem)),
    )
    chosen_cblc, chosen_cbdt = strikes[best_idx]
    orig_ppem = chosen_cblc.bitmapSizeTable.ppemX
    print(f"[emoji-opt] Keeping single strike index={best_idx} (orig ppem={orig_ppem})")

    cblc.strikes = [chosen_cblc]
    cbdt.strikeData = [chosen_cbdt]

    total_glyphs = 0
    saved_bytes = 0
    orig_png_bytes = 0
    for glyph_name, bitmap in chosen_cbdt.items():
        raw = getattr(bitmap, "imageData", None)
        if not raw or not raw.startswith(b"\x89PNG"):
            continue
        orig_png_bytes += len(raw)
        opt = quantize_png_bytes(raw, max_dim=orig_ppem)
        if len(opt) < len(raw):
            saved_bytes += len(raw) - len(opt)
            bitmap.imageData = opt
        total_glyphs += 1

    out_path.parent.mkdir(parents=True, exist_ok=True)
    font.save(str(out_path))
    font.close()

    # Validate the generated font reloads cleanly
    check = TTFont(str(out_path))
    for req_tbl in ("CBDT", "CBLC", "cmap"):
        if req_tbl not in check:
            raise RuntimeError(f"Output font missing required table: {req_tbl}")
    check.close()

    src_mb = src_path.stat().st_size / (1024 * 1024)
    out_mb = out_path.stat().st_size / (1024 * 1024)
    print(
        f"[emoji-opt] Optimized {total_glyphs} PNG glyphs: "
        f"{src_mb:.2f} MB -> {out_mb:.2f} MB (saved {src_mb - out_mb:.2f} MB, {100.0*(1 - out_mb/src_mb):.1f}% smaller)"
    )


def main() -> int:
    repo_root = Path(__file__).resolve().parent.parent
    out_path = Path(sys.argv[1]) if len(sys.argv) > 1 else (repo_root / "app/src/main/assets/web/fonts/AppleColorEmoji.ttf")
    cache_path = Path(os.environ.get("APPLE_EMOJI_CACHE", "/tmp/apple-emoji-cache/AppleColorEmoji-Linux.ttf"))
    download_source(cache_path)
    optimize_cbdt_font(cache_path, out_path)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
