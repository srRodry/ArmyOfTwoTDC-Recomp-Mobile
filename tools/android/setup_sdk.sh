#!/usr/bin/env bash
set -euo pipefail

# Sets up ReXGlue SDK v0.16.1 (pinned commit) with AO2DC Mobile multi-GPU patches,
# and optionally fetches byLaws/libadrenotools for custom Turnip Vulkan drivers on Adreno.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
SDK_DIR="${REPO_ROOT}/thirdparty/rexglue-sdk"
PATCH_DIR="${REPO_ROOT}/thirdparty/patches"
ADRENOTOOLS_DIR="${REPO_ROOT}/thirdparty/libadrenotools"

REXGLUE_REPO="https://github.com/rexglue/rexglue-sdk.git"
REXGLUE_COMMIT="62ca06cdb403dcd7c3b87407d8295d6ec90d5e60" # v0.16.1
WITH_ADRENOTOOLS="${WITH_ADRENOTOOLS:-1}"

echo "==> [1/3] Preparing ReXGlue SDK v0.16.1 (${REXGLUE_COMMIT:0:12})..."
if [[ ! -d "${SDK_DIR}/.git" ]]; then
    rm -rf "${SDK_DIR}"
    git clone --depth 1 --branch v0.16.1 "${REXGLUE_REPO}" "${SDK_DIR}"
fi

git -C "${SDK_DIR}" fetch --tags --depth 1 origin "${REXGLUE_COMMIT}" || true
git -C "${SDK_DIR}" reset --hard "${REXGLUE_COMMIT}"
git -C "${SDK_DIR}" clean -fdx
git -C "${SDK_DIR}" submodule update --init --recursive --depth 1

echo "==> [2/3] Applying AO2DC Mobile + Multi-GPU Vulkan patches..."
for p in "${PATCH_DIR}"/*.patch; do
    [[ -f "${p}" ]] || continue
    echo "    Applying $(basename "${p}")"
    git -C "${SDK_DIR}" apply --whitespace=nowarn "${p}"
done

if [[ "${WITH_ADRENOTOOLS}" == "1" ]]; then
    echo "==> [3/3] Fetching libadrenotools (optional Turnip loader for Qualcomm Adreno)..."
    if [[ ! -d "${ADRENOTOOLS_DIR}/.git" ]]; then
        git clone --depth 1 --recursive https://github.com/bylaws/libadrenotools.git "${ADRENOTOOLS_DIR}" \
            || echo "WARN: Could not clone libadrenotools; custom Turnip loader will be disabled."
    fi
else
    echo "==> [3/3] Skipping libadrenotools (WITH_ADRENOTOOLS=0)."
fi

echo "==> SDK setup complete."
