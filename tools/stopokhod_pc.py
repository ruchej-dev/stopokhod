#!/usr/bin/env python3
"""PC-side helper for Stopokhod debugging and data extraction.

Subcommands:
  pull   Pull the app database and DataStore file from a release-installed phone.
         It temporarily installs a debuggable APK signed with the same release key (data is
         preserved), reads the app-private files through `run-as`, then restores the release APK.
  map    Rebuild the interactive route review map and serve it on http://127.0.0.1:8088.

The script never prints keystore passwords and keeps all extracted data under the chosen output
directory (ignored by git by default).
"""
import argparse, glob, os, shutil, subprocess, sys, tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PKG = "com.stopokhod.app"
FILES = [
    ("databases/stopokhod.db", "stopokhod.db"),
    ("databases/stopokhod.db-wal", "stopokhod.db-wal"),
    ("databases/stopokhod.db-shm", "stopokhod.db-shm"),
    ("files/datastore/settings.pb", "settings.pb"),
]


def run(cmd, **kwargs):
    print("+", " ".join(str(c) for c in cmd))
    return subprocess.run(cmd, check=True, **kwargs)


def adb_serial_args(serial):
    return ["-s", serial] if serial else []


def choose_serial(serial):
    if serial:
        return serial
    out = subprocess.check_output(["adb", "devices"], text=True)
    devices = [line.split()[0] for line in out.splitlines()[1:] if line.strip().endswith("\tdevice")]
    if not devices:
        raise SystemExit("No Android device connected (adb devices is empty)")
    return devices[0]


def load_keystore_props():
    path = ROOT / "keystore.properties"
    if not path.exists():
        raise SystemExit("keystore.properties is missing; release signing is required to keep app data")
    props = {}
    for line in path.read_text().splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            key, value = line.split("=", 1)
            props[key.strip()] = value.strip().replace("\\:", ":")
    return props


def find_build_tool(name):
    sdk = None
    local = ROOT / "local.properties"
    if local.exists():
        for line in local.read_text().splitlines():
            if line.startswith("sdk.dir="):
                sdk = line.split("=", 1)[1].strip()
    if not sdk:
        sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk:
        sdk = str(Path.home() / "Android" / "Sdk")
    candidates = sorted(glob.glob(os.path.join(sdk, "build-tools", "*", name)), key=lambda p: [int(x) if x.isdigit() else x for x in p.split("/")])
    if not candidates:
        raise SystemExit(f"Cannot find {name} in {sdk}/build-tools")
    return candidates[-1]


def sign_with_release_key(apk_in, apk_out):
    props = load_keystore_props()
    apksigner = find_build_tool("apksigner")
    env = os.environ.copy()
    run([
        apksigner, "sign",
        "--ks", str(ROOT / props.get("storeFile", "release.keystore")),
        "--ks-key-alias", props["keyAlias"],
        "--ks-pass", "pass:" + props["storePassword"],
        "--key-pass", "pass:" + props["keyPassword"],
        "--in", str(apk_in), "--out", str(apk_out),
    ], stdout=subprocess.DEVNULL)


def find_release_apk():
    apks = sorted(glob.glob(str(ROOT / "dist" / "stopokhod-*-release.apk")),
                  key=lambda p: os.path.getmtime(p), reverse=True)
    if apks:
        return apks[0]
    apk = ROOT / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk"
    if apk.exists():
        return str(apk)
    run([str(ROOT / "gradlew"), ":app:assembleRelease", "-q"], cwd=ROOT)
    return str(apk)


def pull(args):
    serial = choose_serial(args.serial)
    adb = ["adb", *adb_serial_args(serial)]
    out_dir = Path(args.output).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)
    release_apk = find_release_apk()
    debug_apk = ROOT / "app" / "build" / "outputs" / "apk" / "debug" / "app-debug.apk"
    run([str(ROOT / "gradlew"), ":app:assembleDebug", "-q"], cwd=ROOT)
    signed_apk = Path(tempfile.gettempdir()) / "stopokhod-debuggable-release-key.apk"
    sign_with_release_key(debug_apk, signed_apk)
    try:
        run(["adb", *adb_serial_args(serial), "install", "-r", "-d", str(signed_apk)])
        run(["adb", *adb_serial_args(serial), "shell", "am", "force-stop", PKG])
        for remote, local_name in FILES:
            target = out_dir / local_name
            try:
                data = subprocess.check_output(
                    ["adb", *adb_serial_args(serial), "exec-out", "run-as", PKG, "cat", remote]
                )
                target.write_bytes(data)
                print(f"saved {target} ({len(data)} bytes)")
            except subprocess.CalledProcessError:
                print(f"skip {remote} (missing)")
    finally:
        print("restoring the release build:", release_apk)
        run(["adb", *adb_serial_args(serial), "install", "-r", "-d", str(release_apk)])
        subprocess.run(["adb", *adb_serial_args(serial), "shell", "am", "force-stop", PKG], check=False)
        subprocess.run(["adb", *adb_serial_args(serial), "shell", "am", "start", "-n", f"{PKG}/.ui.MainActivity"],
                       stdout=subprocess.DEVNULL, check=False)
    print(f"Done. Data saved to {out_dir}")


def map_cmd(_args):
    root = ROOT / "tools" / "route_analysis"
    server = root / "route_map_server.py"
    os.chdir(root)
    run([sys.executable, "build_route_map.py"])
    print("Open http://127.0.0.1:8088/route_map.html (Ctrl+C to stop the server)")
    try:
        subprocess.run([sys.executable, str(server), "8088"], check=False)
    except KeyboardInterrupt:
        pass


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    p_pull = sub.add_parser("pull", help="pull the app database and settings from the phone")
    p_pull.add_argument("--serial", help="adb device serial (default: first connected device)")
    p_pull.add_argument("--output", default=str(ROOT / "tools" / "route_analysis" / "device_dump"))
    p_pull.set_defaults(func=pull)
    p_map = sub.add_parser("map", help="build and serve the route review map")
    p_map.set_defaults(func=map_cmd)
    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
