#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

# Builds the engine of the AI models that apps share (.gguf files): llama.cpp's server (MIT), as a
# program that feature_local_ai's ServerModel runs. Used by build/android.Dockerfile (ai-engine):
#
#   ANDROID_NDK_ROOT=... build/scripts/ai-engine.sh <arm64-v8a|x86_64> <output directory>
#
# The version and the options are ElectrIA's (its scripts/motor-android.sh), so that a model does the
# same in both apps. On arm64 it uses an Adreno GPU through OpenCL, else the processor, with a variant
# for each generation. Without Qualcomm's binary kernels, whose licence isn't free.
set -euo pipefail

VERSION=b13689
OPENCL=v2026.12.21

abi=$1
out=$2
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
clone() { git -c advice.detachedHead=false clone -q --depth 1 -b "$3" "https://github.com/$1" "$work/$2"; }
common=(-G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_ROOT/build/cmake/android.toolchain.cmake"
    -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_shared -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON)

clone ggml-org/llama.cpp llama.cpp "$VERSION"
gpu=(-DGGML_OPENCL=OFF)
if [ "$abi" = arm64-v8a ]; then
    # Only to link: phones have their maker's libOpenCL.so
    clone KhronosGroup/OpenCL-Headers headers "$OPENCL"
    clone KhronosGroup/OpenCL-ICD-Loader loader "$OPENCL"
    cmake -S "$work/loader" -B "$work/opencl" "${common[@]}" -DOPENCL_ICD_LOADER_HEADERS_DIR="$work/headers" -DBUILD_TESTING=OFF
    cmake --build "$work/opencl"
    gpu=(-DGGML_OPENCL=ON -DGGML_OPENCL_USE_ADRENO_BIN_KERNELS=OFF
        -DOpenCL_INCLUDE_DIR="$work/headers" -DOpenCL_LIBRARY="$work/opencl/libOpenCL.so")
fi

cmake -S "$work/llama.cpp" -B "$work/build" "${common[@]}" "${gpu[@]}" \
    -DBUILD_SHARED_LIBS=ON -DGGML_BACKEND_DL=ON -DGGML_CPU_ALL_VARIANTS=ON -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF \
    -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_APP=OFF -DLLAMA_BUILD_UI=OFF -DLLAMA_USE_PREBUILT_UI=OFF \
    -DLLAMA_OPENSSL=OFF -DLLAMA_BUILD_IS_DEV=OFF
cmake --build "$work/build" --target llama-server
# The variants are loaded when it starts: nothing depends on them, so they are built by name
ninja -C "$work/build" -t targets all | sed -n 's/^\(ggml-\(cpu\|opencl\)[^:/]*\): phony$/\1/p' | sort -u |
    xargs -r cmake --build "$work/build" --target

mkdir -p "$out"
find "$work/build/bin" -maxdepth 1 -name 'lib*.so' ! -name 'libggml-rpc.so' -exec cp {} "$out/" \;
# Android only runs what is among the libraries of an app, and is called as one. The C++ runtime
# (libc++_shared.so) is the one of the editors, built with the same NDK
cp "$work/build/bin/llama-server" "$out/libllama-server.so"
"$ANDROID_NDK_ROOT"/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip --strip-unneeded "$out"/*.so
ls -l "$out"
