#!/usr/bin/env python3
"""Download and SHA-256 verify bundled Sherpa-ONNX AAR and xiao_ya TTS model files."""

import argparse
import hashlib
import os
from pathlib import Path
import shutil
import tarfile
import tempfile
import time
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
MODULE_DIR = ROOT / "modules" / "sherpa-tts"
AAR_PATH = MODULE_DIR / "libs" / "sherpa-onnx-static-link-onnxruntime-2.0.3.aar"
AAR_URL = (
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/"
    "sherpa-onnx-static-link-onnxruntime-2.0.3.aar"
)
AAR_SHA256 = "7744a3a8f08f017d59c2d8ed8d9b700345561f5abe9f4e06dc6eaef3a0b977b4"

MODEL_DIR = MODULE_DIR / "src" / "main" / "assets" / "vits-piper-zh_CN-xiao_ya-medium"
MODEL_URL = (
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"
    "vits-piper-zh_CN-xiao_ya-medium.tar.bz2"
)
MODEL_FILES = {
    "date.fst": "eb8aa079ae3cb81d8f4404992f39d61a0cb990947512b5b8d1e54d1f6980e718",
    "lexicon.txt": "003e76f89fec389ec109b557f47cc315a1ac31a99091f0cc9d15949f9024416b",
    "number.fst": "743f402181fcfebf76cc2f0546b71fa26476e626fbe4e460fb7b4c3a7a8bd5bd",
    "phone.fst": "1ac2b6fa56b1442320c4de7db08353bab8963a2b57f365eebcdd3a2d3562f8d7",
    "tokens.txt": "e9e6d2838a2676749adbf0376c4cf3c3cd28eb27ed953dcc2adcab8db3c33ba7",
    "zh_CN-xiao_ya-medium.onnx": "c8882021fe2da5440870c4d18a45ffd8036ee3219660b0eef8a1f57cc3f0c166",
}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def verify_file(path: Path, expected: str) -> bool:
    return path.is_file() and sha256_file(path) == expected


def verify_all() -> list[str]:
    missing_or_bad: list[str] = []
    if not verify_file(AAR_PATH, AAR_SHA256):
        missing_or_bad.append(str(AAR_PATH.relative_to(ROOT)))
    for name, expected in MODEL_FILES.items():
        target = MODEL_DIR / name
        if not verify_file(target, expected):
            missing_or_bad.append(str(target.relative_to(ROOT)))
    return missing_or_bad


def download_file(url: str, dest: Path, retries: int = 3) -> None:
    req_headers = {"User-Agent": "legado-custom-prepare-sherpa-tts/1.0"}
    last_err: Exception | None = None
    for attempt in range(1, retries + 1):
        try:
            print(f"Downloading {url} (attempt {attempt}/{retries})...", flush=True)
            req = urllib.request.Request(url, headers=req_headers)
            with urllib.request.urlopen(req, timeout=60) as resp, dest.open("wb") as out:
                shutil.copyfileobj(resp, out, length=1024 * 1024)
            return
        except Exception as err:  # noqa: BLE001
            last_err = err
            if attempt < retries:
                time.sleep(attempt * 2)
    raise RuntimeError(f"Failed to download {url}: {last_err}") from last_err


def ensure_aar() -> None:
    if verify_file(AAR_PATH, AAR_SHA256):
        print(f"OK: {AAR_PATH.relative_to(ROOT)}", flush=True)
        return
    AAR_PATH.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=AAR_PATH.parent, delete=False) as tmp:
        tmp_path = Path(tmp.name)
    try:
        download_file(AAR_URL, tmp_path)
        actual = sha256_file(tmp_path)
        if actual != AAR_SHA256:
            raise RuntimeError(f"AAR SHA-256 mismatch: expected {AAR_SHA256}, got {actual}")
        os.replace(tmp_path, AAR_PATH)
        print(f"Downloaded and verified: {AAR_PATH.relative_to(ROOT)}", flush=True)
    finally:
        if tmp_path.exists():
            tmp_path.unlink()


def ensure_model() -> None:
    if all(verify_file(MODEL_DIR / name, digest) for name, digest in MODEL_FILES.items()):
        print(f"OK: {MODEL_DIR.relative_to(ROOT)} (all 6 files verified)", flush=True)
        return
    MODEL_DIR.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=MODEL_DIR.parent) as tmp_dir_str:
        tmp_dir = Path(tmp_dir_str)
        archive_path = tmp_dir / "model.tar.bz2"
        download_file(MODEL_URL, archive_path)
        extracted: dict[str, Path] = {}
        with tarfile.open(archive_path, "r:bz2") as tar:
            for member in tar.getmembers():
                if not member.isfile():
                    continue
                basename = Path(member.name).name
                if basename in MODEL_FILES:
                    src = tar.extractfile(member)
                    if src is None:
                        continue
                    out_file = tmp_dir / basename
                    with src, out_file.open("wb") as dst:
                        shutil.copyfileobj(src, dst, length=1024 * 1024)
                    extracted[basename] = out_file
        missing = sorted(set(MODEL_FILES) - set(extracted))
        if missing:
            raise RuntimeError(f"Archive missing expected model files: {missing}")
        for name, expected in MODEL_FILES.items():
            actual = sha256_file(extracted[name])
            if actual != expected:
                raise RuntimeError(f"{name} SHA-256 mismatch: expected {expected}, got {actual}")
            os.replace(extracted[name], MODEL_DIR / name)
        print(f"Downloaded and verified: {MODEL_DIR.relative_to(ROOT)}", flush=True)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify files without downloading.")
    args = parser.parse_args()
    if args.check:
        bad = verify_all()
        if bad:
            print("Missing or invalid Sherpa-TTS files:")
            for item in bad:
                print(f"  - {item}")
            return 1
        print("All 7 Sherpa-TTS binary/model files verified.")
        return 0
    ensure_aar()
    ensure_model()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
