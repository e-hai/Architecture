#!/usr/bin/env bash

# ==============================================================================
# macOS 双击启动器：一键启动 KMP 跨平台统一配置台 (./kmp studio)
# ==============================================================================
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$REPO_ROOT"

exec "${REPO_ROOT}/kmp" studio
