#!/usr/bin/env python3
"""Unit tests for `scripts/hooks/copy_ios_compose_resources.sh`."""

from __future__ import annotations

import os
import pathlib
import subprocess
import tempfile
import unittest

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
COPY_SCRIPT = REPO_ROOT / "scripts" / "hooks" / "copy_ios_compose_resources.sh"


def setup_fake_env(tmp_path: pathlib.Path) -> tuple[pathlib.Path, pathlib.Path, pathlib.Path]:
    """Create minimal fake repo aggregated-resources and BUILT_PRODUCTS_DIR trees."""
    repo = tmp_path / "repo"
    sim_res = (
        repo
        / "shared"
        / "build"
        / "kotlin-multiplatform-resources"
        / "aggregated-resources"
        / "iosSimulatorArm64"
        / "composeResources"
        / "xxx.yyy.zzz.core.ui.generated.resources"
        / "values-zh"
    )
    sim_res.mkdir(parents=True)
    (sim_res / "strings.commonMain.cvr").write_text("sim-zh\n", encoding="utf-8")

    dev_res = (
        repo
        / "shared"
        / "build"
        / "kotlin-multiplatform-resources"
        / "aggregated-resources"
        / "iosArm64"
        / "composeResources"
        / "architecture.shared.generated.resources"
        / "values"
    )
    dev_res.mkdir(parents=True)
    (dev_res / "strings.commonMain.cvr").write_text("device-default\n", encoding="utf-8")

    products = tmp_path / "Products" / "Debug-iphonesimulator"
    app_bundle = products / "iosApp.app"
    (app_bundle / "_CodeSignature").mkdir(parents=True)
    (app_bundle / "_CodeSignature" / "CodeResources").write_text("sig\n", encoding="utf-8")
    return repo, products, app_bundle


def run_copy_hook(
    repo: pathlib.Path,
    products: pathlib.Path,
    sdk_name: str = "iphonesimulator27.2",
    archs: str = "arm64",
) -> subprocess.CompletedProcess[str]:
    """Invoke `copy_ios_compose_resources.sh` with overridden Xcode env vars."""
    env = {
        "PATH": os.environ.get("PATH", "/usr/bin:/bin"),
        "REPO_ROOT_OVERRIDE": str(repo),
        "BUILT_PRODUCTS_DIR": str(products),
        "UNLOCALIZED_RESOURCES_FOLDER_PATH": "iosApp.app",
        "SDK_NAME": sdk_name,
        "ARCHS": archs,
    }
    return subprocess.run(
        ["bash", str(COPY_SCRIPT)],
        env=env,
        capture_output=True,
        text=True,
        check=False,
    )


class CopyIosComposeResourcesHookTest(unittest.TestCase):
    """Covers simulator/device mapping, incremental no-op, and fail-fast guards."""

    def test_copies_simulator_resources_and_preserves_signature_when_unchanged(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            repo, products, app_bundle = setup_fake_env(pathlib.Path(tmp))

            first = run_copy_hook(repo, products, sdk_name="iphonesimulator27.2", archs="arm64")
            self.assertEqual(first.returncode, 0, msg=first.stderr)
            copied = (
                app_bundle
                / "compose-resources"
                / "composeResources"
                / "xxx.yyy.zzz.core.ui.generated.resources"
                / "values-zh"
                / "strings.commonMain.cvr"
            )
            self.assertTrue(copied.is_file())
            self.assertEqual(copied.read_text(encoding="utf-8"), "sim-zh\n")
            self.assertFalse((app_bundle / "_CodeSignature").exists())

            # Recreate signature and verify unchanged second run keeps _CodeSignature intact.
            (app_bundle / "_CodeSignature").mkdir(parents=True)
            second = run_copy_hook(repo, products, sdk_name="iphonesimulator27.2", archs="arm64")
            self.assertEqual(second.returncode, 0, msg=second.stderr)
            self.assertTrue((app_bundle / "_CodeSignature").exists())

    def test_copies_device_resources_for_iphoneos(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            repo, products, app_bundle = setup_fake_env(pathlib.Path(tmp))

            res = run_copy_hook(repo, products, sdk_name="iphoneos18.2", archs="arm64")
            self.assertEqual(res.returncode, 0, msg=res.stderr)
            copied = (
                app_bundle
                / "compose-resources"
                / "composeResources"
                / "architecture.shared.generated.resources"
                / "values"
                / "strings.commonMain.cvr"
            )
            self.assertTrue(copied.is_file())
            self.assertEqual(copied.read_text(encoding="utf-8"), "device-default\n")

    def test_fails_when_source_dir_missing_empty_or_arch_unsupported(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = pathlib.Path(tmp)
            repo, products, _ = setup_fake_env(tmp_path)

            unsupported = run_copy_hook(repo, products, sdk_name="macosx", archs="arm64")
            self.assertNotEqual(unsupported.returncode, 0)

            bad_arch = run_copy_hook(repo, products, sdk_name="iphonesimulator27.2", archs="x86_64")
            self.assertNotEqual(bad_arch.returncode, 0)

            # Empty source directory (no files) must fail.
            empty_dir = (
                repo
                / "shared"
                / "build"
                / "kotlin-multiplatform-resources"
                / "aggregated-resources"
                / "iosSimulatorArm64"
                / "composeResources"
            )
            for item in empty_dir.rglob("*"):
                if item.is_file():
                    item.unlink()
            empty_res = run_copy_hook(repo, products, sdk_name="iphonesimulator27.2", archs="arm64")
            self.assertNotEqual(empty_res.returncode, 0)

            # Completely missing source directory must fail.
            for item in sorted(empty_dir.rglob("*"), reverse=True):
                item.rmdir()
            empty_dir.rmdir()
            missing_res = run_copy_hook(repo, products, sdk_name="iphonesimulator27.2", archs="arm64")
            self.assertNotEqual(missing_res.returncode, 0)


if __name__ == "__main__":
    unittest.main()
