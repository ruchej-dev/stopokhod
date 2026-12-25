#!/usr/bin/env python3
"""Publishes a Stopokhod release to RuStore via the official RuStore API.

Usage:
    python3 tools/rustore_publish.py <version> [--format apk|aab] [--artifact path]

Environment:
    RUSTORE_KEY_ID        ID of the RuStore API key (numeric)
    RUSTORE_PRIVATE_KEY   Base64 private key shown once when the API key was created
    GITHUB_REPOSITORY     owner/repo used to download the release asset (default ruchej-dev/stopokhod)

The script is idempotent: if the versionCode is already active or under moderation it skips the
upload; an existing DRAFT for the same versionCode is reused. New drafts are created with
publishType=INSTANTLY so RuStore publishes them as soon as moderation passes.
"""
from __future__ import annotations

import argparse
import base64
import datetime as dt
import os
import re
import sys
import tempfile
from pathlib import Path

import requests
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding

API_BASE = "https://public-api-m.rustore.ru"
PACKAGE_NAME = "com.stopokhod.app"
DEFAULT_REPOSITORY = "ruchej-dev/stopokhod"
ROOT = Path(__file__).resolve().parents[1]
RUSTORE_ROOT_CA = Path(__file__).resolve().parent / "certs" / "russian_trusted_root_ca.pem"
VALID_FORMATS = ("apk", "aab")

# Version statuses that mean the release is already published or being processed.
DONE_STATUSES = {
    "ACTIVE",
    "PARTIAL_ACTIVE",
    "READY_FOR_PUBLICATION",
    "TAKEN_FOR_MODERATION",
    "MODERATION",
    "AUTO_CHECK",
    "PREVIOUS_ACTIVE",
}
FAILED_STATUSES = {"REJECTED_BY_MODERATOR", "AUTO_CHECK_FAILED", "REJECTED_BY_SECURITY"}


class RuStoreError(RuntimeError):
    """RuStore API returned an error or the release cannot be published."""


def load_private_key(value: str):
    raw = value.strip()
    if raw.startswith("-----BEGIN"):
        return serialization.load_pem_private_key(raw.encode(), password=None)
    decoded = base64.b64decode("".join(raw.split()), validate=True)
    if decoded.startswith(b"-----BEGIN"):
        return serialization.load_pem_private_key(decoded, password=None)
    return serialization.load_der_private_key(decoded, password=None)


def build_auth_payload(key_id: str, private_key, timestamp: str | None = None) -> dict[str, str]:
    """Builds the signed POST /public/auth/ body; timestamp is UTC with milliseconds."""
    timestamp = timestamp or dt.datetime.now(dt.timezone.utc).isoformat(timespec="milliseconds")
    message = (key_id + timestamp).encode()
    signature = private_key.sign(message, padding.PKCS1v15(), hashes.SHA512())
    return {
        "keyId": key_id,
        "timestamp": timestamp,
        "signature": base64.b64encode(signature).decode(),
    }


def whats_new_section(notes: str, version: str) -> str:
    match = re.search(
        rf"^#\s+Что нового\s+[—-]\s+{re.escape(version)}\s*$\n(.*?)(?=^#\s|\Z)",
        notes,
        re.MULTILINE | re.DOTALL,
    )
    if not match or not match.group(1).strip():
        raise RuStoreError(f"docs/play/release-notes-ru.md has no 'Что нового — {version}' section")
    return match.group(1).strip()


def create_ca_bundle(destination: Path | None = None) -> Path:
    """Combines the standard CA bundle with the Russian Trusted Root CA used by RuStore.

    public-api-m.rustore.ru serves a chain signed by the Russian Trusted Root CA, which is not
    part of the Mozilla/certifi bundle shipped with requests on CI runners. TLS verification stays
    enabled: only that official public root is added.
    """
    bundle = destination or Path(tempfile.gettempdir()) / "stopokhod-rustore-ca.pem"
    standard = Path(requests.certs.where()).read_bytes()
    extra = RUSTORE_ROOT_CA.read_bytes()
    bundle.write_bytes(standard.rstrip() + b"\n" + extra)
    return bundle


class RuStoreClient:
    def __init__(
        self,
        key_id: str,
        private_key: str,
        package: str = PACKAGE_NAME,
        base_url: str = API_BASE,
        session: requests.Session | None = None,
    ) -> None:
        self.key_id = key_id
        self.private_key = private_key
        self.package = package
        self.base_url = base_url.rstrip("/")
        if session is None:
            session = requests.Session()
            session.verify = str(create_ca_bundle())
        self.session = session
        self.token: str | None = None

    def authenticate(self) -> str:
        private_key = load_private_key(self.private_key)
        payload = build_auth_payload(self.key_id, private_key)
        response = self.session.post(
            f"{self.base_url}/public/auth/", json=payload, timeout=30
        )
        data = self._check(response, "POST /public/auth/")
        try:
            self.token = data["body"]["jwe"]
        except (KeyError, TypeError) as error:
            raise RuStoreError("RuStore auth response has no body.jwe") from error
        return self.token

    def _check(self, response: requests.Response, context: str) -> dict:
        try:
            payload = response.json()
        except ValueError as error:
            raise RuStoreError(
                f"{context}: HTTP {response.status_code}: {response.text[:300]}"
            ) from error
        code = payload.get("code", "OK") if isinstance(payload, dict) else None
        if response.status_code >= 300 or code not in (None, "OK"):
            message = payload.get("message") if isinstance(payload, dict) else None
            raise RuStoreError(
                f"{context}: HTTP {response.status_code}: {message or response.text[:300]}"
            )
        return payload

    def request(self, method: str, path: str, **kwargs) -> dict:
        if not self.token:
            self.authenticate()
        for attempt in range(2):
            headers = dict(kwargs.pop("headers", {}))
            headers["Public-Token"] = self.token or ""
            response = self.session.request(
                method,
                f"{self.base_url}{path}",
                headers=headers,
                timeout=kwargs.pop("timeout", 300),
                **kwargs,
            )
            if response.status_code == 401 and attempt == 0:
                self.authenticate()
                continue
            return self._check(response, f"{method} {path}")

    def list_versions(self) -> list[dict]:
        data = self.request(
            "GET",
            f"/public/v1/application/{self.package}/version",
            params={"size": 100},
        )
        body = data.get("body") or {}
        content = body.get("content") if isinstance(body, dict) else None
        return content or []

    def create_draft(self, whats_new: str) -> int:
        data = self.request(
            "POST",
            f"/public/v1/application/{self.package}/version",
            json={"whatsNew": whats_new, "publishType": "INSTANTLY"},
        )
        body = data.get("body")
        if isinstance(body, int):
            return body
        if isinstance(body, dict) and isinstance(body.get("versionId"), int):
            return body["versionId"]
        raise RuStoreError(f"Unexpected create-draft response body: {body!r}")

    def upload_artifact(self, version_id: int, path: Path, fmt: str) -> dict:
        if fmt == "apk":
            endpoint = (
                f"/public/v1/application/{self.package}/version/{version_id}/apk"
                "?servicesType=Unknown&isMainApk=true"
            )
        elif fmt == "aab":
            endpoint = f"/public/v1/application/{self.package}/version/{version_id}/aab"
        else:
            raise RuStoreError(f"Unsupported artifact format: {fmt}")
        with path.open("rb") as stream:
            return self.request(
                "POST",
                endpoint,
                files={"file": (path.name, stream, "application/octet-stream")},
            )

    def upload_icon(self, version_id: int, path: Path) -> dict:
        with path.open("rb") as stream:
            return self.request(
                "POST",
                f"/public/v1/application/{self.package}/version/{version_id}/image/icon",
                files={"file": (path.name, stream, "application/octet-stream")},
            )

    def upload_screenshot(self, version_id: int, ordinal: int, path: Path) -> dict:
        with path.open("rb") as stream:
            return self.request(
                "POST",
                f"/public/v2/application/{self.package}/version/{version_id}"
                f"/image/screenshot/PORTRAIT/{ordinal}/SCREENSHOT",
                files={"file": (path.name, stream, "application/octet-stream")},
            )

    def commit(self, version_id: int) -> dict:
        return self.request(
            "POST",
            f"/public/v1/application/{self.package}/version/{version_id}/commit",
            params={"priorityUpdate": 0},
        )

    def version_status(self, version_id: int) -> str:
        data = self.request(
            "GET",
            f"/public/v1/application/{self.package}/version",
            params={"ids": version_id},
        )
        body = data.get("body") or {}
        for item in body.get("content", []) if isinstance(body, dict) else []:
            if item.get("versionId") == version_id:
                return str(item.get("versionStatus", "UNKNOWN"))
        return "UNKNOWN"


def download_release_asset(
    repository: str, version: str, fmt: str, destination: Path
) -> Path:
    name = f"stopokhod-{version}-release.{fmt}"
    url = f"https://github.com/{repository}/releases/download/v{version}/{name}"
    response = requests.get(url, stream=True, timeout=300)
    if response.status_code != 200:
        raise RuStoreError(f"Could not download {url}: HTTP {response.status_code}")
    with destination.open("wb") as out:
        for chunk in response.iter_content(chunk_size=1024 * 1024):
            if chunk:
                out.write(chunk)
    return destination


def screenshot_paths(root: Path) -> list[Path]:
    directory = root / "docs" / "play" / "rustore" / "ru"
    paths = sorted(directory.glob("*.jpg")) + sorted(directory.glob("*.png"))
    if not 3 <= len(paths) <= 10:
        raise RuStoreError(
            f"Expected 3..10 RuStore screenshots in {directory}, found {len(paths)}"
        )
    return paths


def read_version_code(root: Path, version: str) -> int:
    properties = (root / "version.properties").read_text(encoding="utf-8")
    file_version = re.search(r"^versionName=(.+)$", properties, re.MULTILINE)
    code = re.search(r"^versionCode=(\d+)$", properties, re.MULTILINE)
    if not file_version or not code:
        raise RuStoreError("version.properties has no versionName/versionCode")
    if file_version.group(1).strip() != version:
        raise RuStoreError(
            f"version.properties has versionName={file_version.group(1).strip()}, expected {version}"
        )
    return int(code.group(1))


def publish(
    client: RuStoreClient,
    version: str,
    version_code: int,
    artifact: Path,
    fmt: str,
    root: Path = ROOT,
) -> dict:
    versions = client.list_versions()
    for item in versions:
        if int(item.get("versionCode", -1)) != version_code:
            continue
        status = item.get("versionStatus")
        version_id = item.get("versionId")
        if status in DONE_STATUSES:
            return {"status": "skipped", "versionId": version_id, "versionStatus": status}
        if status in FAILED_STATUSES:
            raise RuStoreError(
                f"Version {version} ({version_code}) is in status {status}; "
                "fix it in RuStore Console before publishing again"
            )
        if status == "DRAFT":
            print(f"Reusing RuStore draft versionId={version_id}")
            return _finish_draft(client, version_id, artifact, fmt, root)
    notes = (root / "docs" / "play" / "release-notes-ru.md").read_text(encoding="utf-8")
    whats_new = whats_new_section(notes, version)
    version_id = client.create_draft(whats_new)
    print(f"Created RuStore draft versionId={version_id}")
    return _finish_draft(client, version_id, artifact, fmt, root)


def _finish_draft(
    client: RuStoreClient, version_id: int, artifact: Path, fmt: str, root: Path
) -> dict:
    client.upload_artifact(version_id, artifact, fmt)
    icon = root / "docs" / "icons" / "01-warm_512.png"
    if icon.is_file():
        client.upload_icon(version_id, icon)
    for ordinal, path in enumerate(screenshot_paths(root)):
        client.upload_screenshot(version_id, ordinal, path)
    client.commit(version_id)
    status = client.version_status(version_id)
    return {"status": "submitted", "versionId": version_id, "versionStatus": status}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version", help="Release version, e.g. 1.5.0")
    parser.add_argument("--format", choices=VALID_FORMATS, default="apk")
    parser.add_argument("--artifact", type=Path, help="Local APK/AAB instead of downloading the GitHub asset")
    args = parser.parse_args(argv)
    version = args.version.lstrip("v")
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        print(f"error: invalid version {version!r}", file=sys.stderr)
        return 2
    key_id = os.environ.get("RUSTORE_KEY_ID", "").strip()
    private_key = os.environ.get("RUSTORE_PRIVATE_KEY", "").strip()
    if not key_id or not private_key:
        print("RUSTORE_KEY_ID / RUSTORE_PRIVATE_KEY are not set: nothing is published")
        return 0
    with tempfile.TemporaryDirectory() as tmp:
        artifact = args.artifact
        if artifact is None:
            artifact = download_release_asset(
                os.environ.get("GITHUB_REPOSITORY", DEFAULT_REPOSITORY),
                version,
                args.format,
                Path(tmp) / f"stopokhod-{version}-release.{args.format}",
            )
        client = RuStoreClient(key_id, private_key)
        version_code = read_version_code(ROOT, version)
        result = publish(client, version, version_code, artifact, args.format)
        print(
            "RuStore result: status={status} versionId={versionId} "
            "versionStatus={versionStatus}".format(**result)
        )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
