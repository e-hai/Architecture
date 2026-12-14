#!/usr/bin/env python3
"""
统一 SSOT 配置引擎与本地 Web 配置台服务端单元测试（基于标准库 unittest）。

遵循 AGENTS.md §8 测试先行规范，覆盖：
1. `.xcconfig` 读写与 `#include?` 合并，严格保护并拦截 `ANDROID_STORE_*` 签名字段；
2. Dev / Prod 参数校验（Dev 允许测试 AdMob ID，Prod 禁用；`API_HOST` 协议自动拆解；Secret 红线扫描）；
3. `google-services.json` 与 `GoogleService-Info.plist` 解析及包名/BUNDLE_ID 一致性拦截；
4. Dev `dev.local.xcconfig` 覆写与 `#include?` 前插保护；
5. HTTP 服务接口锁定（CSRF 校验、跨环境请求 HTTP 403 拦截、Prod 禁止 `/api/init-project` 且仅写 `prod.local.xcconfig`、`GET /api/state` 脱敏）。
"""

from __future__ import annotations

import base64
import io
import json
import plistlib
import shutil
import subprocess
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from pathlib import Path

TESTS_DIR = Path(__file__).resolve().parent
SCRIPTS_DIR = TESTS_DIR.parent
INTERNAL_SCRIPTS_DIR = SCRIPTS_DIR / "internal"
REPO_ROOT = SCRIPTS_DIR.parent
if str(INTERNAL_SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(INTERNAL_SCRIPTS_DIR))

import config_studio as cs  # noqa: E402


def _make_firebase_json(pkg_name: str, project_id: str = "demo-firebase") -> bytes:
    payload = {
        "project_info": {"project_id": project_id, "project_number": "123456"},
        "client": [
            {
                "client_info": {
                    "mobilesdk_app_id": "1:123456:android:abcdef",
                    "android_client_info": {"package_name": pkg_name},
                }
            }
        ],
    }
    return json.dumps(payload).encode("utf-8")


def _make_firebase_plist(bundle_id: str, google_app_id: str = "1:123456:ios:abcdef") -> bytes:
    buf = io.BytesIO()
    plistlib.dump({"BUNDLE_ID": bundle_id, "GOOGLE_APP_ID": google_app_id, "PROJECT_ID": "demo-firebase"}, buf)
    return buf.getvalue()


class ConfigStudioTest(unittest.TestCase):
    """覆盖配置真源读写、规则校验、环境隔离与本地 Web API 测试。"""

    def setUp(self) -> None:
        self.tmp_dir = Path(tempfile.mkdtemp(prefix="test_config_studio_"))
        self.root = self._create_fixture_workspace()

    def tearDown(self) -> None:
        shutil.rmtree(self.tmp_dir, ignore_errors=True)

    def _create_fixture_workspace(self) -> Path:
        root = self.tmp_dir / "repo"
        (root / "config").mkdir(parents=True)
        (root / "androidApp" / "src" / "dev").mkdir(parents=True)
        (root / "androidApp" / "src" / "prod").mkdir(parents=True)
        (root / "androidApp" / "src" / "main" / "kotlin" / "com" / "acme" / "app" / "android" / "bridge").mkdir(
            parents=True
        )
        (root / "iosApp" / "Config" / "Firebase" / "Dev").mkdir(parents=True)
        (root / "iosApp" / "Config" / "Firebase" / "Prod").mkdir(parents=True)
        (root / "iosApp" / "Sources" / "Bridge").mkdir(parents=True)
        (root / "shared" / "src" / "commonMain" / "kotlin" / "com" / "acme" / "app" / "shared").mkdir(
            parents=True
        )
        (root / "core" / "log").mkdir(parents=True)
        (root / "core" / "ads").mkdir(parents=True)
        (root / "tools" / "config-studio").mkdir(parents=True)

        shutil.copy(REPO_ROOT / "config" / "dev.xcconfig", root / "config" / "dev.xcconfig")
        shutil.copy(REPO_ROOT / "config" / "prod.xcconfig", root / "config" / "prod.xcconfig")
        # 模拟已完成初始化的包名
        dev_txt = (root / "config" / "dev.xcconfig").read_text(encoding="utf-8").replace("xxx.yyy.zzz", "com.acme.app")
        (root / "config" / "dev.xcconfig").write_text(dev_txt, encoding="utf-8")
        prod_txt = (root / "config" / "prod.xcconfig").read_text(encoding="utf-8").replace("xxx.yyy.zzz", "com.acme.app")
        (root / "config" / "prod.xcconfig").write_text(prod_txt, encoding="utf-8")

        (root / "shared" / "src" / "commonMain" / "kotlin" / "com" / "acme" / "app" / "shared" / "App.kt").write_text(
            "fun App(autoInitDeferredKits: Boolean = true) {}\n",
            encoding="utf-8",
        )
        (
            root / "androidApp" / "src" / "main" / "kotlin" / "com" / "acme" / "app" / "android" / "bridge" / "NativeKitBootstrap.kt"
        ).write_text("data class AndroidKitBootstrapConfig(val deferCrashReport: Boolean = false)\n", encoding="utf-8")
        (root / "iosApp" / "Sources" / "Bridge" / "NativeKitBootstrap.swift").write_text(
            "public init(deferCrashReport: Bool = false) {}\n", encoding="utf-8"
        )
        (root / "tools" / "config-studio" / "index.html").write_text(
            "<!doctype html><html><body><!-- __STUDIO_BOOTSTRAP__ -->Studio</body></html>",
            encoding="utf-8",
        )
        return root

    def test_repo_ssot_xcconfigs_parse_cleanly(self) -> None:
        dev_cfg = cs.parse_xcconfig(REPO_ROOT / "config" / "dev.xcconfig", resolve_vars=True)
        self.assertEqual(dev_cfg["APP_ID"], "xxx.yyy.zzz.dev")
        self.assertEqual(dev_cfg["PRODUCT_BUNDLE_IDENTIFIER"], "xxx.yyy.zzz.dev")
        self.assertEqual(dev_cfg["API_HOST"], "dev-api.example.com")

        prod_cfg = cs.parse_xcconfig(REPO_ROOT / "config" / "prod.xcconfig", resolve_vars=True)
        self.assertEqual(prod_cfg["APP_ID"], "xxx.yyy.zzz")
        self.assertEqual(prod_cfg["PRODUCT_BUNDLE_IDENTIFIER"], "xxx.yyy.zzz")
        self.assertEqual(prod_cfg["REMOTE_CONFIG_MIN_FETCH_INTERVAL_SECONDS"], "3600")

    def test_signing_keys_hidden_rejected_and_preserved_on_prod_merge(self) -> None:
        local_prod = self.root / "config" / "prod.local.xcconfig"
        local_prod.write_text(
            "ANDROID_STORE_FILE = config/keystore/release.jks\n"
            "ANDROID_STORE_PASSWORD = super_secret_pwd\n"
            "ANDROID_KEY_ALIAS = release_key\n"
            "ANDROID_KEY_PASSWORD = super_secret_pwd\n"
            "API_HOST = old.example.com\n",
            encoding="utf-8",
        )

        # GET state / public config 绝不暴露签名私钥
        pub = cs.get_public_config("prod", self.root)
        for forbidden in cs.FORBIDDEN_SIGNING_KEYS:
            self.assertNotIn(forbidden, pub)

        # 传入签名字段必须报错拦截
        res = cs.validate_config_payload(
            env="prod",
            config={"ANDROID_STORE_PASSWORD": "hack"},
            extras={},
        )
        self.assertFalse(res.is_valid)
        self.assertIn("ANDROID_STORE_PASSWORD", "\n".join(res.errors))

        # 合并非签名字段时，原有 ANDROID_STORE_* 必须原封不动保留
        cs.apply_env_changes(
            env="prod",
            root=self.root,
            config={"API_HOST": "api.acme.com", "APPSFLYER_KEY": "prod_af_key"},
            extras={},
        )
        merged = local_prod.read_text(encoding="utf-8")
        self.assertIn("ANDROID_STORE_FILE = config/keystore/release.jks", merged)
        self.assertIn("ANDROID_STORE_PASSWORD = super_secret_pwd", merged)
        self.assertIn("API_HOST = api.acme.com", merged)
        self.assertIn("APPSFLYER_KEY = prod_af_key", merged)

    def test_validation_dev_vs_prod_admob_url_and_firebase(self) -> None:
        # Dev 允许测试 AdMob ID，并自动拆解 https:// 前缀
        dev_res = cs.validate_config_payload(
            env="dev",
            config={
                "API_HOST": "https://dev.acme.com/api",
                "ANDROID_ADMOB_APP_ID": "ca-app-pub-3940256099942544~3347511713",
                "DEVELOPMENT_TEAM": "a1b2c3d4e5",
            },
        )
        self.assertTrue(dev_res.is_valid, msg=dev_res.errors)
        self.assertEqual(dev_res.normalized_config["API_SCHEME"], "https")
        self.assertEqual(dev_res.normalized_config["API_HOST"], "dev.acme.com/api")
        self.assertEqual(dev_res.normalized_config["DEVELOPMENT_TEAM"], "A1B2C3D4E5")

        # Prod 严禁 Google 官方测试广告 ID 与 Secret 明文
        prod_res = cs.validate_config_payload(
            env="prod",
            config={
                "IOS_ADMOB_APP_ID": "ca-app-pub-3940256099942544~1458002511",
                "ANDROID_ADMOB_BANNER_ID": "ca-app-pub-1111~2222",  # 错误使用 ~
                "APPSFLYER_KEY": "ghp_abcdefghijklmnopqrstuvwxyz123456",
            },
            extras={},
        )
        self.assertFalse(prod_res.is_valid)
        err_text = "\n".join(prod_res.errors)
        self.assertIn("3940256099942544", err_text)
        self.assertIn("ANDROID_ADMOB_BANNER_ID", err_text)
        self.assertIn("机密", err_text)

        # Firebase 包名错配检测
        _, json_errs, _ = cs.validate_firebase_bytes(
            "android", _make_firebase_json("com.wrong.pkg"), expected_app_id="com.acme.app"
        )
        self.assertTrue(any("com.wrong.pkg" in e for e in json_errs))

        meta, plist_errs, _ = cs.validate_firebase_bytes(
            "ios", _make_firebase_plist("com.acme.app"), expected_app_id="com.acme.app"
        )
        self.assertEqual(plist_errs, [])
        self.assertEqual(meta["bundle_id"], "com.acme.app")

    def test_http_server_prod_isolation_and_forbids_init(self) -> None:
        dev_before = (self.root / "config" / "dev.xcconfig").read_text(encoding="utf-8")
        prod_before = (self.root / "config" / "prod.xcconfig").read_text(encoding="utf-8")

        server = cs.create_studio_server(root=self.root, locked_env="prod", host="127.0.0.1", port=0)
        port = server.server_address[1]
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            base = f"http://127.0.0.1:{port}"
            with urllib.request.urlopen(f"{base}/") as html_resp:
                self.assertEqual(html_resp.status, 200)
                self.assertIn('"lockedEnv": "prod"', html_resp.read().decode("utf-8"))

            # Prod 环境禁止执行首次立项
            req_init = urllib.request.Request(
                f"{base}/api/init-project",
                data=json.dumps({"env": "prod", "project_init": {"app_name": "Acme", "package_name": "com.acme.app"}}).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": server.csrf_token},
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx:
                urllib.request.urlopen(req_init)
            self.assertEqual(ctx.exception.code, 403)
            ctx.exception.close()

            # Prod 保存仅写入 config/prod.local.xcconfig，不动 Dev 与 tracked prod.xcconfig
            req_save = urllib.request.Request(
                f"{base}/api/save",
                data=json.dumps(
                    {
                        "env": "prod",
                        "config": {
                            "APP_ID": "com.acme.app.rel",
                            "APP_NAME": "Acme",
                            "API_SCHEME": "https",
                            "API_HOST": "api.acme.com",
                            "DEVELOPMENT_TEAM": "Z9Y8X7W6V5",
                            "APPSFLYER_KEY": "af_prod_key",
                            "IOS_APPSFLYER_APP_ID": "id99887766",
                        },
                        "extras": {},
                    }
                ).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": server.csrf_token},
                method="POST",
            )
            with urllib.request.urlopen(req_save) as resp:
                self.assertEqual(resp.status, 200)

            self.assertEqual((self.root / "config" / "dev.xcconfig").read_text(encoding="utf-8"), dev_before)
            self.assertEqual((self.root / "config" / "prod.xcconfig").read_text(encoding="utf-8"), prod_before)
            prod_local = (self.root / "config" / "prod.local.xcconfig").read_text(encoding="utf-8")
            self.assertIn("APP_ID = com.acme.app.rel", prod_local)
            self.assertIn("API_HOST = api.acme.com", prod_local)
            self.assertIn("IOS_APPSFLYER_APP_ID = 99887766", prod_local)

            for platform, fname, raw_bytes in (
                ("android", "google-services.json", _make_firebase_json("com.acme.app.rel")),
                ("ios", "GoogleService-Info.plist", _make_firebase_plist("com.acme.app.rel")),
            ):
                req_fb = urllib.request.Request(
                    f"{base}/api/upload-firebase",
                    data=json.dumps(
                        {
                            "env": "prod",
                            "platform": platform,
                            "filename": fname,
                            "contentBase64": base64.b64encode(raw_bytes).decode("ascii"),
                        }
                    ).encode("utf-8"),
                    headers={"Content-Type": "application/json", "X-Studio-Token": server.csrf_token},
                    method="POST",
                )
                with urllib.request.urlopen(req_fb) as resp:
                    self.assertEqual(resp.status, 200)

            self.assertTrue((self.root / "androidApp" / "src" / "prod" / "google-services.json").is_file())
            self.assertTrue((self.root / "iosApp" / "Config" / "Firebase" / "Prod" / "GoogleService-Info.plist").is_file())
            self.assertFalse((self.root / "androidApp" / "src" / "dev" / "google-services.json").exists())
        finally:
            server.shutdown()
            server.server_close()

    def test_http_server_locked_env_csrf_and_upload(self) -> None:
        server = cs.create_studio_server(root=self.root, locked_env="dev", host="127.0.0.1", port=0)
        port = server.server_address[1]
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            base = f"http://127.0.0.1:{port}"
            with urllib.request.urlopen(f"{base}/") as html_resp:
                self.assertEqual(html_resp.status, 200)
                html_text = html_resp.read().decode("utf-8")
                self.assertIn('"lockedEnv": "dev"', html_text)
                self.assertIn(server.csrf_token, html_text)
            with urllib.request.urlopen(f"{base}/api/state") as resp:
                self.assertEqual(resp.status, 200)
                state = json.loads(resp.read().decode("utf-8"))
            self.assertEqual(state["lockedEnv"], "dev")
            self.assertEqual(state["packageName"], "com.acme.app")
            for forbidden in cs.FORBIDDEN_SIGNING_KEYS:
                self.assertNotIn(forbidden, state["config"])

            # 缺少 CSRF token 必须返回 403
            req_no_csrf = urllib.request.Request(
                f"{base}/api/save",
                data=json.dumps({"env": "dev", "config": {"API_HOST": "x.com"}}).encode("utf-8"),
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx1:
                urllib.request.urlopen(req_no_csrf)
            self.assertEqual(ctx1.exception.code, 403)
            ctx1.exception.close()

            # 跨环境 env="prod" 必须返回 403
            req_wrong_env = urllib.request.Request(
                f"{base}/api/save",
                data=json.dumps({"env": "prod", "config": {"API_HOST": "x.com"}}).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": server.csrf_token},
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx2:
                urllib.request.urlopen(req_wrong_env)
            self.assertEqual(ctx2.exception.code, 403)
            ctx2.exception.close()

            # 正常保存 Dev 配置与上传 Dev Firebase plist
            req_save = urllib.request.Request(
                f"{base}/api/save",
                data=json.dumps(
                    {
                        "env": "dev",
                        "config": {"API_HOST": "dev2.acme.com", "APP_NAME": "Acme (Dev)"},
                    }
                ).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": server.csrf_token},
                method="POST",
            )
            with urllib.request.urlopen(req_save) as resp:
                self.assertEqual(resp.status, 200)
            self.assertIn("API_HOST = dev2.acme.com", (self.root / "config" / "dev.xcconfig").read_text(encoding="utf-8"))

            plist_b64 = base64.b64encode(_make_firebase_plist("com.acme.app.dev")).decode("ascii")
            req_upload = urllib.request.Request(
                f"{base}/api/upload-firebase",
                data=json.dumps(
                    {
                        "env": "dev",
                        "platform": "ios",
                        "filename": "GoogleService-Info.plist",
                        "contentBase64": plist_b64,
                    }
                ).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": server.csrf_token},
                method="POST",
            )
            with urllib.request.urlopen(req_upload) as resp:
                self.assertEqual(resp.status, 200)
            self.assertTrue((self.root / "iosApp" / "Config" / "Firebase" / "Dev" / "GoogleService-Info.plist").is_file())
            self.assertFalse((self.root / "config" / "prod.local.xcconfig").exists())
        finally:
            server.shutdown()
            server.server_close()

    def test_shell_wrapper_help_and_rejects_removed_import_flag(self) -> None:
        (self.root / "scripts" / "internal").mkdir(parents=True, exist_ok=True)
        shutil.copy(REPO_ROOT / "kmp", self.root / "kmp")
        shutil.copy(
            REPO_ROOT / "scripts" / "internal" / "config_studio.py",
            self.root / "scripts" / "internal" / "config_studio.py",
        )
        (self.root / "kmp").chmod(0o755)

        help_proc = subprocess.run(
            ["bash", str(self.root / "kmp"), "studio", "--help"],
            cwd=self.root,
            text=True,
            capture_output=True,
            check=False,
        )
        self.assertEqual(help_proc.returncode, 0, msg=help_proc.stderr)
        self.assertIn("--env", help_proc.stdout)

        bad_proc = subprocess.run(
            ["bash", str(self.root / "kmp"), "studio", "--import", "bundle.zip", "--env", "dev"],
            cwd=self.root,
            text=True,
            capture_output=True,
            check=False,
        )
        self.assertNotEqual(bad_proc.returncode, 0)

    def test_dev_local_xcconfig_override_and_append_before_include(self) -> None:
        # 1. 无 dev.local.xcconfig 时回退 config/dev.xcconfig 默认值
        dev_cfg = self.root / "config" / "dev.xcconfig"
        parsed_default = cs.parse_xcconfig(dev_cfg)
        self.assertEqual(parsed_default.get("API_HOST"), "dev-api.example.com")
        self.assertEqual(parsed_default.get("DEVELOPMENT_TEAM"), "")

        # 2. 存在 dev.local.xcconfig 时仅个人覆写字段生效，并允许追加新键插入在 #include? 之前
        dev_local = self.root / "config" / "dev.local.xcconfig"
        dev_local.write_text(
            'DEVELOPMENT_TEAM = D1E2V3L4O5\nAPI_SCHEME = http\nAPI_HOST = 192.168.1.50:8080\nNEW_KEY = from_local\n',
            encoding="utf-8",
        )
        parsed_override = cs.parse_xcconfig(dev_cfg)
        self.assertEqual(parsed_override.get("DEVELOPMENT_TEAM"), "D1E2V3L4O5")
        self.assertEqual(parsed_override.get("API_SCHEME"), "http")
        self.assertEqual(parsed_override.get("API_HOST"), "192.168.1.50:8080")
        self.assertEqual(parsed_override.get("APP_ID"), "com.acme.app.dev")

        # 3. _update_xcconfig_text 新增缺失键时必须插入在 #include? "dev.local.xcconfig" 之前
        updated, changed = cs._update_xcconfig_text(
            dev_cfg.read_text(encoding="utf-8"),
            {"NEW_KEY": "from_shared"},
            append_missing=True,
        )
        self.assertEqual(changed, ["NEW_KEY"])
        self.assertLess(updated.index("NEW_KEY = from_shared"), updated.index('#include? "dev.local.xcconfig"'))
        dev_cfg.write_text(updated, encoding="utf-8")
        self.assertEqual(cs.parse_xcconfig(dev_cfg).get("NEW_KEY"), "from_local")

    def _create_template_fixture_workspace(self, dir_name: str = "tpl_repo") -> Path:
        tpl_root = self.tmp_dir / dir_name
        (tpl_root / "config").mkdir(parents=True)
        (tpl_root / "androidApp" / "src" / "main" / "kotlin" / "xxx" / "yyy" / "zzz" / "android" / "bridge").mkdir(
            parents=True
        )
        (tpl_root / "shared" / "src" / "commonMain" / "kotlin" / "xxx" / "yyy" / "zzz" / "shared").mkdir(parents=True)
        shutil.copy(REPO_ROOT / "config" / "dev.xcconfig", tpl_root / "config" / "dev.xcconfig")
        shutil.copy(REPO_ROOT / "config" / "prod.xcconfig", tpl_root / "config" / "prod.xcconfig")
        return tpl_root

    def test_template_state_locks_save_and_upload_and_init_project_stays_stage1_only(self) -> None:
        tpl_root = self._create_template_fixture_workspace("tpl_repo")

        # 1. 模板态下 ./kmp studio prod 必须对 /api/save 与 /api/upload-firebase 返回 403
        prod_server = cs.create_studio_server(root=tpl_root, locked_env="prod", host="127.0.0.1", port=0)
        prod_thread = threading.Thread(target=prod_server.serve_forever, daemon=True)
        prod_thread.start()
        try:
            base = f"http://127.0.0.1:{prod_server.server_address[1]}"
            with urllib.request.urlopen(f"{base}/api/state") as resp:
                prod_state = json.loads(resp.read().decode("utf-8"))
            self.assertTrue(prod_state["isTemplate"])
            self.assertEqual(prod_state["packageName"], "xxx.yyy.zzz")

            for path, payload in (
                ("/api/save", {"env": "prod", "config": {"APP_ID": "com.acme.nova"}}),
                (
                    "/api/upload-firebase",
                    {
                        "env": "prod",
                        "platform": "android",
                        "filename": "google-services.json",
                        "contentBase64": base64.b64encode(_make_firebase_json("com.acme.nova")).decode("ascii"),
                    },
                ),
            ):
                req = urllib.request.Request(
                    f"{base}{path}",
                    data=json.dumps(payload).encode("utf-8"),
                    headers={"Content-Type": "application/json", "X-Studio-Token": prod_server.csrf_token},
                    method="POST",
                )
                with self.assertRaises(urllib.error.HTTPError) as ctx:
                    urllib.request.urlopen(req)
                self.assertEqual(ctx.exception.code, 403)
                ctx.exception.close()
        finally:
            prod_server.shutdown()
            prod_server.server_close()

        # 2. 模板态下 Dev /api/save 返回 403；/api/init-project 仅执行 Stage 1 立项且不叠加 Dev config 覆写
        dev_server = cs.create_studio_server(root=tpl_root, locked_env="dev", host="127.0.0.1", port=0)
        dev_thread = threading.Thread(target=dev_server.serve_forever, daemon=True)
        dev_thread.start()
        orig_run_init = cs.run_project_init
        try:
            base = f"http://127.0.0.1:{dev_server.server_address[1]}"
            req_save_dev = urllib.request.Request(
                f"{base}/api/save",
                data=json.dumps({"env": "dev", "config": {"API_HOST": "dev.nova.com"}}).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": dev_server.csrf_token},
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx_dev:
                urllib.request.urlopen(req_save_dev)
            self.assertEqual(ctx_dev.exception.code, 403)
            ctx_dev.exception.close()

            def _fake_run_init(root_path: Path, project_init: dict[str, object], dry_run: bool = False) -> list[str]:
                shutil.rmtree(root_path / "androidApp" / "src" / "main" / "kotlin" / "xxx")
                bootstrap = (
                    root_path / "androidApp" / "src" / "main" / "kotlin" / "com" / "acme" / "nova" / "android" / "bridge" / "NativeKitBootstrap.kt"
                )
                bootstrap.parent.mkdir(parents=True, exist_ok=True)
                bootstrap.write_text("package com.acme.nova.android.bridge\n", encoding="utf-8")
                dev_xcconfig = root_path / "config" / "dev.xcconfig"
                dev_xcconfig.write_text(
                    dev_xcconfig.read_text(encoding="utf-8").replace("xxx.yyy.zzz", "com.acme.nova"),
                    encoding="utf-8",
                )
                return ["[stub] init_project.sh (com.acme.nova)"]

            cs.run_project_init = _fake_run_init  # type: ignore[assignment]
            req_init = urllib.request.Request(
                f"{base}/api/init-project",
                data=json.dumps(
                    {
                        "env": "dev",
                        "project_init": {
                            "app_name": "NovaHealth",
                            "package_name": "com.acme.nova",
                            "plugin_prefix": "nova",
                            "debug_panel": True,
                            "excluded_kits": [],
                        },
                        "config": {"APP_ID": "should.be.ignored.dev", "API_HOST": "ignored.example.com"},
                    }
                ).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": dev_server.csrf_token},
                method="POST",
            )
            with urllib.request.urlopen(req_init) as resp:
                self.assertEqual(resp.status, 200)
                init_res = json.loads(resp.read().decode("utf-8"))
            self.assertTrue(init_res["ok"])
            self.assertFalse(init_res["state"]["isTemplate"])
            self.assertEqual(init_res["state"]["packageName"], "com.acme.nova")
            self.assertEqual(init_res["state"]["config"]["APP_ID"], "com.acme.nova.dev")
            self.assertNotEqual(init_res["state"]["config"]["API_HOST"], "ignored.example.com")
        finally:
            cs.run_project_init = orig_run_init  # type: ignore[assignment]
            dev_server.shutdown()
            dev_server.server_close()

    def test_http_server_unified_mode_three_stage_and_prod_unlock_guard(self) -> None:
        # 0. 验证 ./kmp studio --help 默认统一入口文案及根目录 ConfigStudio.command 可执行脚本
        kmp_help = subprocess.run([str(REPO_ROOT / "kmp"), "studio", "--help"], capture_output=True, text=True, check=False)
        self.assertEqual(kmp_help.returncode, 0)
        self.assertIn("--env", kmp_help.stdout)
        launcher = REPO_ROOT / "ConfigStudio.command"
        self.assertTrue(launcher.is_file())
        self.assertTrue((launcher.stat().st_mode & 0o111) != 0, "ConfigStudio.command 必须具备可执行权限")

        # 1. 模板态下统一模式（locked_env=None）禁止解锁 Prod 或直接保存
        tpl_root = self._create_template_fixture_workspace("tpl_unified_repo")
        tpl_server = cs.create_studio_server(root=tpl_root, locked_env=None, host="127.0.0.1", port=0)
        tpl_thread = threading.Thread(target=tpl_server.serve_forever, daemon=True)
        tpl_thread.start()
        try:
            base = f"http://127.0.0.1:{tpl_server.server_address[1]}"
            with urllib.request.urlopen(f"{base}/api/state") as resp:
                tpl_state = json.loads(resp.read().decode("utf-8"))
            self.assertIsNone(tpl_state["lockedEnv"])
            self.assertTrue(tpl_state["isTemplate"])
            self.assertFalse(tpl_state["prodUnlocked"])
            self.assertIn("dev", tpl_state["environments"])
            self.assertIn("prod", tpl_state["environments"])

            req_unlock_tpl = urllib.request.Request(
                f"{base}/api/unlock-prod",
                data=b"{}",
                headers={"Content-Type": "application/json", "X-Studio-Token": tpl_server.csrf_token},
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx:
                urllib.request.urlopen(req_unlock_tpl)
            self.assertEqual(ctx.exception.code, 403)
            ctx.exception.close()
        finally:
            tpl_server.shutdown()
            tpl_server.server_close()

        # 2. 已初始化项目统一模式：默认可读双环境状态，Dev 可直接保存；Prod 写入/上传需先 /api/unlock-prod 并携带 X-Prod-Unlock-Token
        unified_server = cs.create_studio_server(root=self.root, locked_env=None, host="127.0.0.1", port=0)
        unified_thread = threading.Thread(target=unified_server.serve_forever, daemon=True)
        unified_thread.start()
        try:
            base = f"http://127.0.0.1:{unified_server.server_address[1]}"
            with urllib.request.urlopen(f"{base}/") as resp:
                html_body = resp.read().decode("utf-8")
            self.assertIn('"lockedEnv": null', html_body)

            with urllib.request.urlopen(f"{base}/api/state") as resp:
                st = json.loads(resp.read().decode("utf-8"))
            self.assertIsNone(st["lockedEnv"])
            self.assertFalse(st["prodUnlocked"])
            self.assertEqual(st["environments"]["dev"]["config"]["APP_ID"], "com.acme.app.dev")
            self.assertEqual(st["environments"]["prod"]["config"]["APP_ID"], "com.acme.app")

            # 未解锁时保存 Prod 必须被 403 拦截
            prod_payload = json.dumps({"env": "prod", "config": {"API_HOST": "api.acme.com"}}).encode("utf-8")
            req_prod_before = urllib.request.Request(
                f"{base}/api/save",
                data=prod_payload,
                headers={"Content-Type": "application/json", "X-Studio-Token": unified_server.csrf_token},
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx_before:
                urllib.request.urlopen(req_prod_before)
            self.assertEqual(ctx_before.exception.code, 403)
            ctx_before.exception.close()

            # 解锁 Prod
            req_unlock = urllib.request.Request(
                f"{base}/api/unlock-prod",
                data=json.dumps({"env": "prod"}).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": unified_server.csrf_token},
                method="POST",
            )
            with urllib.request.urlopen(req_unlock) as resp:
                self.assertEqual(resp.status, 200)
                unlock_data = json.loads(resp.read().decode("utf-8"))
            self.assertTrue(unlock_data["ok"])
            self.assertTrue(unlock_data["state"]["prodUnlocked"])
            prod_token = unlock_data["prodUnlockToken"]
            self.assertTrue(len(prod_token) > 10)

            # 缺少或错误 X-Prod-Unlock-Token 仍返回 403
            req_prod_no_header = urllib.request.Request(
                f"{base}/api/save",
                data=prod_payload,
                headers={"Content-Type": "application/json", "X-Studio-Token": unified_server.csrf_token},
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx_no_hdr:
                urllib.request.urlopen(req_prod_no_header)
            self.assertEqual(ctx_no_hdr.exception.code, 403)
            ctx_no_hdr.exception.close()

            # 携带正确 X-Prod-Unlock-Token 后，保存 Prod 成功写入 prod.local.xcconfig 且不污染 dev.xcconfig
            req_prod_ok = urllib.request.Request(
                f"{base}/api/save",
                data=prod_payload,
                headers={
                    "Content-Type": "application/json",
                    "X-Studio-Token": unified_server.csrf_token,
                    "X-Prod-Unlock-Token": prod_token,
                },
                method="POST",
            )
            with urllib.request.urlopen(req_prod_ok) as resp:
                self.assertEqual(resp.status, 200)
                save_res = json.loads(resp.read().decode("utf-8"))
            self.assertTrue(save_res["ok"])
            self.assertEqual(save_res["state"]["environments"]["prod"]["config"]["API_HOST"], "api.acme.com")
            self.assertNotIn("api.acme.com", (self.root / "config" / "dev.xcconfig").read_text(encoding="utf-8"))
            self.assertIn("API_HOST = api.acme.com", (self.root / "config" / "prod.local.xcconfig").read_text(encoding="utf-8"))

            # 切回 Dev 调用 /api/lock-prod 后，旧 Prod Token 立即失效
            req_lock = urllib.request.Request(
                f"{base}/api/lock-prod",
                data=b"{}",
                headers={"Content-Type": "application/json", "X-Studio-Token": unified_server.csrf_token},
                method="POST",
            )
            with urllib.request.urlopen(req_lock) as resp:
                lock_res = json.loads(resp.read().decode("utf-8"))
            self.assertFalse(lock_res["state"]["prodUnlocked"])

            req_prod_revoked = urllib.request.Request(
                f"{base}/api/save",
                data=prod_payload,
                headers={
                    "Content-Type": "application/json",
                    "X-Studio-Token": unified_server.csrf_token,
                    "X-Prod-Unlock-Token": prod_token,
                },
                method="POST",
            )
            with self.assertRaises(urllib.error.HTTPError) as ctx_revoked:
                urllib.request.urlopen(req_prod_revoked)
            self.assertEqual(ctx_revoked.exception.code, 403)
            ctx_revoked.exception.close()

            # Dev 在统一模式下可直接写入 dev.xcconfig
            req_dev_ok = urllib.request.Request(
                f"{base}/api/save",
                data=json.dumps({"env": "dev", "config": {"API_HOST": "dev.acme.com"}}).encode("utf-8"),
                headers={"Content-Type": "application/json", "X-Studio-Token": unified_server.csrf_token},
                method="POST",
            )
            with urllib.request.urlopen(req_dev_ok) as resp:
                self.assertEqual(resp.status, 200)
                dev_res = json.loads(resp.read().decode("utf-8"))
            self.assertEqual(dev_res["state"]["environments"]["dev"]["config"]["API_HOST"], "dev.acme.com")
            self.assertIn("API_HOST = dev.acme.com", (self.root / "config" / "dev.xcconfig").read_text(encoding="utf-8"))
        finally:
            unified_server.shutdown()
            unified_server.server_close()


if __name__ == "__main__":
    unittest.main()
