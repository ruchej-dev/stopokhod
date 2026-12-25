#!/usr/bin/env python3
"""Tests for tools/rustore_publish.py.

Run with: python3 tools/test_rustore_publish.py
"""
from __future__ import annotations

import base64
import sys
import tempfile
import unittest
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa

sys.path.insert(0, str(Path(__file__).resolve().parent))

import rustore_publish as rp  # noqa: E402


class FakeClient:
    def __init__(self, versions: list[dict] | None = None) -> None:
        self.versions = versions or []
        self.calls: list[tuple] = []

    def list_versions(self) -> list[dict]:
        self.calls.append(("list_versions",))
        return self.versions

    def create_draft(self, whats_new: str) -> int:
        self.calls.append(("create_draft", whats_new))
        return 42

    def upload_artifact(self, version_id: int, path: Path, fmt: str) -> dict:
        self.calls.append(("upload_artifact", version_id, path.name, fmt))
        return {"code": "OK"}

    def upload_icon(self, version_id: int, path: Path) -> dict:
        self.calls.append(("upload_icon", version_id, path.name))
        return {"code": "OK"}

    def upload_screenshot(self, version_id: int, ordinal: int, path: Path) -> dict:
        self.calls.append(("upload_screenshot", version_id, ordinal, path.name))
        return {"code": "OK"}

    def commit(self, version_id: int) -> dict:
        self.calls.append(("commit", version_id))
        return {"code": "OK"}

    def version_status(self, version_id: int) -> str:
        self.calls.append(("version_status", version_id))
        return "TAKEN_FOR_MODERATION"


class RuStorePublishTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root / "docs" / "play" / "rustore" / "ru").mkdir(parents=True)
        (self.root / "docs" / "icons").mkdir(parents=True)
        (self.root / "docs" / "play" / "release-notes-ru.md").write_text(
            "# Что нового — 9.9.9\n\n- Тестовое изменение.\n", encoding="utf-8"
        )
        (self.root / "docs" / "play" / "rustore" / "ru" / "01.jpg").write_bytes(b"jpg")
        (self.root / "docs" / "play" / "rustore" / "ru" / "02.jpg").write_bytes(b"jpg")
        (self.root / "docs" / "play" / "rustore" / "ru" / "03.jpg").write_bytes(b"jpg")
        (self.root / "docs" / "icons" / "01-warm_512.png").write_bytes(b"png")
        self.artifact = self.root / "stopokhod-9.9.9-release.apk"
        self.artifact.write_bytes(b"apk")

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def test_auth_payload_signature_is_valid(self) -> None:
        key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        der = key.private_bytes(
            serialization.Encoding.DER,
            serialization.PrivateFormat.PKCS8,
            serialization.NoEncryption(),
        )
        private_b64 = base64.b64encode(der).decode()
        loaded = rp.load_private_key(private_b64)
        timestamp = "2026-12-16T10:00:00.000+00:00"
        payload = rp.build_auth_payload("12345", loaded, timestamp)
        self.assertEqual(payload["keyId"], "12345")
        self.assertEqual(payload["timestamp"], timestamp)
        signature = base64.b64decode(payload["signature"])
        key.public_key().verify(
            signature,
            ("12345" + timestamp).encode(),
            padding.PKCS1v15(),
            hashes.SHA512(),
        )

    def test_ca_bundle_contains_standard_and_rustore_roots(self) -> None:
        destination = self.root / "bundle.pem"
        bundle = rp.create_ca_bundle(destination)
        text = bundle.read_text(encoding="utf-8")
        root = rp.RUSTORE_ROOT_CA.read_text(encoding="utf-8").strip()
        self.assertIn(root, text)
        self.assertGreater(len(text), len(root) + 1000)
        client = rp.RuStoreClient("key-id", "private-key")
        self.assertEqual(client.session.verify, str(rp.create_ca_bundle()))

    def test_publishes_new_version(self) -> None:
        client = FakeClient()
        result = rp.publish(client, "9.9.9", 99, self.artifact, "apk", root=self.root)
        self.assertEqual(result, {"status": "submitted", "versionId": 42, "versionStatus": "TAKEN_FOR_MODERATION"})
        self.assertEqual(client.calls[0], ("list_versions",))
        self.assertEqual(client.calls[1], ("create_draft", "- Тестовое изменение."))
        self.assertIn(("upload_artifact", 42, self.artifact.name, "apk"), client.calls)
        self.assertIn(("upload_icon", 42, "01-warm_512.png"), client.calls)
        screenshots = [c for c in client.calls if c[0] == "upload_screenshot"]
        self.assertEqual([c[2] for c in screenshots], [0, 1, 2])
        self.assertIn(("commit", 42), client.calls)

    def test_skips_already_active_version(self) -> None:
        client = FakeClient([{"versionId": 7, "versionCode": 99, "versionStatus": "ACTIVE"}])
        result = rp.publish(client, "9.9.9", 99, self.artifact, "apk", root=self.root)
        self.assertEqual(result, {"status": "skipped", "versionId": 7, "versionStatus": "ACTIVE"})
        self.assertEqual(client.calls, [("list_versions",)])

    def test_reuses_existing_draft(self) -> None:
        client = FakeClient([{"versionId": 8, "versionCode": 99, "versionStatus": "DRAFT"}])
        result = rp.publish(client, "9.9.9", 99, self.artifact, "aab", root=self.root)
        self.assertEqual(result["versionId"], 8)
        self.assertEqual(result["status"], "submitted")
        self.assertNotIn("create_draft", [c[0] for c in client.calls])
        self.assertIn(("upload_artifact", 8, self.artifact.name, "aab"), client.calls)

    def test_missing_notes_section_is_an_error(self) -> None:
        client = FakeClient()
        with self.assertRaises(rp.RuStoreError):
            rp.publish(client, "8.8.8", 98, self.artifact, "apk", root=self.root)

    def test_read_version_code(self) -> None:
        (self.root / "version.properties").write_text(
            "versionCode=7\nversionName=1.6.0\n", encoding="utf-8"
        )
        self.assertEqual(rp.read_version_code(self.root, "1.6.0"), 7)
        with self.assertRaises(rp.RuStoreError):
            rp.read_version_code(self.root, "1.7.0")


if __name__ == "__main__":
    unittest.main(verbosity=2)
