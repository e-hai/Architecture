#!/usr/bin/env bash

# ==============================================================================
# iOS 静态 Framework Compose Multiplatform 资源同步脚本（Xcode Post-Build Phase）
#
# 背景：
# 1. `shared/build.gradle.kts` 使用 `isStatic = true` 导出 `Shared.framework`，
#    静态框架下 Gradle 仅在真正执行 `:shared:embedAndSignAppleFrameworkForXcode` 时
#    将聚合资源同步到 `.app/compose-resources/`；
# 2. `compile_kmp_framework.sh` 在 Kotlin/Gradle 输入指纹未变时会跳过 Gradle，导致
#    更换 DerivedData 或 Clean 构建后 `.app/compose-resources` 缺失并在首屏抛出
#    `MissingResourceException`；
# 3. 本脚本在每次构建产物生成后，幂等校验并同步
#    `shared/build/kotlin-multiplatform-resources/aggregated-resources/<arch>/composeResources`
#    到 `$BUILT_PRODUCTS_DIR/$UNLOCALIZED_RESOURCES_FOLDER_PATH/compose-resources/composeResources`，
#    并在内容变更时失效 `_CodeSignature` 以确保重签正确。
# ==============================================================================

set -euo pipefail

REPO_ROOT="${REPO_ROOT_OVERRIDE:-${SRCROOT:-$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)}}"
if [ -z "${REPO_ROOT_OVERRIDE:-}" ] && [ -n "${SRCROOT:-}" ]; then
    REPO_ROOT="$(cd "${SRCROOT}/.." && pwd)"
fi

BUILT_PRODUCTS_DIR="${BUILT_PRODUCTS_DIR:?缺少 BUILT_PRODUCTS_DIR 环境变量}"
UNLOCALIZED_RESOURCES_FOLDER_PATH="${UNLOCALIZED_RESOURCES_FOLDER_PATH:?缺少 UNLOCALIZED_RESOURCES_FOLDER_PATH 环境变量}"
SDK_NAME="${SDK_NAME:-iphonesimulator}"
ARCHS="${ARCHS:-arm64}"

resolve_kmp_target() {
    local sdk="$1"
    local archs="$2"
    local has_arm64=false

    for arch in $archs; do
        if [ "$arch" = "arm64" ]; then
            has_arm64=true
            break
        fi
    done

    if [ "$has_arm64" != true ]; then
        return 1
    fi

    case "$sdk" in
        iphonesimulator*)
            printf 'iosSimulatorArm64\n'
            ;;
        iphoneos*)
            printf 'iosArm64\n'
            ;;
        *)
            return 1
            ;;
    esac
}

if ! KMP_TARGET=$(resolve_kmp_target "$SDK_NAME" "$ARCHS"); then
    echo "error: [ComposeResources-iOS] 不支持的 SDK_NAME (${SDK_NAME}) 或 ARCHS (${ARCHS})，无法定位 KMP 资源目录。" >&2
    exit 1
fi

SRC_DIR="${REPO_ROOT}/shared/build/kotlin-multiplatform-resources/aggregated-resources/${KMP_TARGET}/composeResources"
if [ ! -d "$SRC_DIR" ]; then
    echo "error: [ComposeResources-iOS] 源资源目录不存在: ${SRC_DIR}" >&2
    exit 1
fi

FIRST_SRC_FILE="$(find "$SRC_DIR" -type f -print -quit 2>/dev/null || true)"
if [ -z "$FIRST_SRC_FILE" ]; then
    echo "error: [ComposeResources-iOS] 源资源目录为空（未找到任何资源文件）: ${SRC_DIR}" >&2
    exit 1
fi

BUNDLE_DIR="${BUILT_PRODUCTS_DIR}/${UNLOCALIZED_RESOURCES_FOLDER_PATH}"
DEST_ROOT="${BUNDLE_DIR}/compose-resources"
DEST_DIR="${DEST_ROOT}/composeResources"
CODE_SIG_DIR="${BUNDLE_DIR}/_CodeSignature"

mkdir -p "$DEST_DIR"
RSYNC_CHANGES="$(rsync -a --delete --itemize-changes "${SRC_DIR}/" "${DEST_DIR}/")"

FIRST_DEST_FILE="$(find "$DEST_DIR" -type f -print -quit 2>/dev/null || true)"
if [ -z "$FIRST_DEST_FILE" ]; then
    echo "error: [ComposeResources-iOS] 拷贝后目标目录为空: ${DEST_DIR}" >&2
    exit 1
fi

if [ -n "$RSYNC_CHANGES" ]; then
    rm -rf "$CODE_SIG_DIR"
    echo "[ComposeResources-iOS] ✔ 已同步 ${KMP_TARGET} composeResources 至 ${DEST_ROOT}（资源有更新，已失效 _CodeSignature 等待重签）。"
else
    echo "[ComposeResources-iOS] ✔ ${KMP_TARGET} composeResources 已是最新: ${DEST_ROOT}"
fi
