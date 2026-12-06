"""Prepare pinned, licensed real-model fixtures for a disposable CI emulator.

No weights enter Git or the production APK. The full suite receives a known
ready store; the freshModels acceptance scenario backs it up and exercises the
application's own first-use preparation separately.
"""
import argparse
import base64
import hashlib
from pathlib import Path
import re
import subprocess
import urllib.request

MODELS = {
    "discogs-effnet-bsdynamic-1.onnx": (18027718, "a280825b334797cf677939db8cd5762c0392aedd0ca6415dbc1cd083f045e43c"),
    "mtg_jamendo_moodtheme-discogs-effnet-1.onnx": (2739322, "7d6270acaa5f4bba4b115a0d6849aca05ed6bd153dcb6d9da4f6ab9f99ef10ff"),
    "tinyclip-atmospheres-v4.onnx": (158993255, "c6811b6a8127a3091e2fc21e0a5b48f0234de40afa30472028b15ab215092dd9"),
}
RELEASE = "https://github.com/Axfff/Vibe-Player/releases/download/photo-models-v4/"


def verified(path, size, sha):
    if not path.is_file() or path.stat().st_size != size:
        return False
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest() == sha


def prepare(directory):
    directory.mkdir(parents=True, exist_ok=True)
    for name, (size, sha) in MODELS.items():
        target = directory / name
        if not verified(target, size, sha):
            partial = directory / (name + ".part")
            try:
                with urllib.request.urlopen(RELEASE + name, timeout=30) as response, partial.open("wb") as out:
                    if not response.url.startswith("https://"):
                        raise RuntimeError("Model downloads must remain HTTPS")
                    count = 0
                    while chunk := response.read(65536):
                        count += len(chunk)
                        if count > size:
                            raise RuntimeError("Oversized model response: " + name)
                        out.write(chunk)
                if not verified(partial, size, sha):
                    raise RuntimeError("Wrong model bytes: " + name)
                partial.replace(target)
            finally:
                partial.unlink(missing_ok=True)
        print("Verified", name, sha, flush=True)


def stage(directory, adb, serial, package):
    if not serial.startswith("emulator-") or not re.fullmatch(r"[a-zA-Z][a-zA-Z0-9_.]*\.debug", package):
        raise ValueError("Fixture staging requires an explicitly named emulator and debug app")
    def run(*args):
        return subprocess.check_output([adb, "-s", serial, *args], text=True).strip()
    if run("shell", "getprop", "ro.hardware") not in {"ranchu", "goldfish"}:
        raise ValueError("Never stage acceptance models on a personal device")
    external = f"/sdcard/Android/data/{package}/files/test-models"
    run("shell", "mkdir", "-p", external)
    run("shell", "run-as", package, "mkdir", "-p", "no_backup/photo-models")
    for name, (size, sha) in MODELS.items():
        if not verified(directory / name, size, sha):
            raise RuntimeError("Unverified staged model: " + name)
        run("push", str(directory / name), external + "/" + name)
        # run-as lacks the app's external-storage mount namespace. Stream through
        # stdin instead of weakening scoped-storage permissions or requiring root.
        # ASCII transport also avoids Windows adb stdin treating 0x1a as EOF.
        command = f"run-as {package} sh -c 'base64 -d > no_backup/photo-models/{name}'"
        with subprocess.Popen([adb, "-s", serial, "shell", "-T", command],
                              stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE) as process:
            with (directory / name).open("rb") as source:
                while chunk := source.read(65535):  # multiple of three; only final chunk pads
                    process.stdin.write(base64.b64encode(chunk))
            process.stdin.close()
            process.stdin = None
            _, error = process.communicate()
            if process.returncode:
                raise RuntimeError("Fixture staging failed: " + error.decode(errors="replace"))
        actual = run("shell", "run-as", package, "sha256sum", "no_backup/photo-models/" + name).split()[0]
        if actual != sha:
            raise RuntimeError("Device fixture digest mismatch: " + name)
    print("Staged verified fixtures on", serial, package, flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, required=True)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial")
    parser.add_argument("--package", default="com.iven.musicplayergo.debug")
    args = parser.parse_args()
    prepare(args.directory)
    if args.serial:
        stage(args.directory, args.adb, args.serial, args.package)
