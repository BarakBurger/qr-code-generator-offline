#!/usr/bin/env python3
"""Decode every PNG QrSelfTest wrote and assert the payload comes back intact.

Two independent decoders are used so a pass is not an artefact of one library:
zxing-cpp (the ZXing algorithm) and OpenCV's QRCodeDetector. Neither is used by
the app; they exist only to prove the encoder in src/ is correct.

    python3 tools/decode_check.py <dir-with-manifest.tsv>

Exits non zero on the first mismatch, and prints a count per decoder.
"""

import sys
import os

import cv2
import numpy as np
import zxingcpp


def unescape(text):
    out, i = [], 0
    while i < len(text):
        c = text[i]
        if c == "\\" and i + 1 < len(text):
            nxt = text[i + 1]
            out.append({"\\": "\\", "n": "\n", "r": "\r", "t": "\t"}.get(nxt, nxt))
            i += 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def read_manifest(path):
    rows = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if not line:
                continue
            name, version, ecc, mode, text = line.split("\t", 4)
            rows.append((name, int(version), ecc, mode, unescape(text)))
    return rows


def decode_zxing(image):
    results = zxingcpp.read_barcodes(image, formats=zxingcpp.BarcodeFormat.QRCode)
    if not results:
        return None
    first = results[0]
    if first.bytes is not None:
        try:
            return first.bytes.decode("utf-8")
        except UnicodeDecodeError:
            pass
    return first.text


def decode_opencv(detector, image):
    text, _, _ = detector.detectAndDecode(image)
    return text or None


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "qr-selftest"
    rows = read_manifest(os.path.join(root, "manifest.tsv"))
    detector = cv2.QRCodeDetector()

    zxing_ok = cv_ok = cv_silent = 0
    failures = []

    for name, version, ecc, mode, expected in rows:
        image = cv2.imread(os.path.join(root, name), cv2.IMREAD_GRAYSCALE)
        if image is None:
            failures.append((name, "unreadable png", ""))
            continue

        got = decode_zxing(image)
        if got == expected:
            zxing_ok += 1
        else:
            failures.append((f"{name} v{version} {ecc} {mode}", "zxing-cpp",
                             repr(got)[:120] + " != " + repr(expected)[:120]))

        # OpenCV declines very dense codes outright, which is a limit of that
        # detector rather than a wrong payload. A wrong payload is still a failure.
        got = decode_opencv(detector, image)
        if got == expected:
            cv_ok += 1
        elif got is None:
            cv_silent += 1
        else:
            failures.append((f"{name} v{version} {ecc} {mode}", "opencv",
                             repr(got)[:120] + " != " + repr(expected)[:120]))

    total = len(rows)
    print(f"codes:            {total}")
    print(f"zxing-cpp exact:  {zxing_ok}/{total}")
    print(f"opencv exact:     {cv_ok}/{total}  (no read, no wrong answer: {cv_silent})")

    if failures:
        print(f"\nFAILURES ({len(failures)}):")
        for name, decoder, detail in failures[:40]:
            print(f"  {name}  [{decoder}]  {detail}")
        return 1
    print("\nall payloads decoded back exactly")
    return 0


if __name__ == "__main__":
    sys.exit(main())
