#!/bin/bash
# Build LibTorch + lite interpreter for Android from torch 2.9.0 source — the runtime
# that runs our bytecode-v10 .ptl models on-device. The Android counterpart to
# apps/ios/spike/build_libtorch_ios.sh.
#
#   ./build_libtorch_android.sh                 # arm64-v8a  → build_android_arm64/install
#   ./build_libtorch_android.sh x86_64          # emulator   → build_android_x86_64/install
#
# WHY FROM SOURCE, and not `org.pytorch:pytorch_android_lite`:
# the last published Maven artifact is 1.13.1 (2022). Our .ptl files are exported by
# tools/export_mobile.py against torch 2.9, and the models are full TorchScript pipelines
# with preprocessing and data-dependent control flow baked into the graph — exactly the
# things whose operator versions move. Building the same 2.9 runtime iOS uses is what
# makes the two clients bit-exact rather than approximately equal.
#
# HOST TOOLCHAIN: this does NOT use the NDK's own clang. Google ships the NDK toolchain
# as linux-x86_64 only, so on an aarch64 build host those binaries run under qemu
# emulation — correct but far too slow for a PyTorch build. The NDK *sysroot* is
# host-agnostic, so android-env.sh points the host's clang at it instead. On an x86_64
# host this is equally valid and costs nothing.
#
# The compile is the long part (tens of minutes to a few hours).
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../../.." && pwd)"
# shellcheck source=../android-env.sh
. "$HERE/../android-env.sh"

ROOT="$REPO/local/libtorch-android"
SRC="$ROOT/pytorch"

ABI="${1:-arm64-v8a}"
case "$ABI" in
    arm64-v8a) TRIPLE=aarch64-linux-android; BUILDDIR=build_android_arm64 ;;
    x86_64)    TRIPLE=x86_64-linux-android;  BUILDDIR=build_android_x86_64 ;;
    *) echo "unsupported ABI '$ABI' (use arm64-v8a or x86_64)" >&2; exit 1 ;;
esac
CLANG_TARGET="$(android_clang_target "$TRIPLE")"
RUNTIME_ARCH="$(android_runtime_arch "$TRIPLE")"
echo "==> target: $ABI ($CLANG_TARGET) → $BUILDDIR"

echo "==> clone pytorch v2.9.0 (shallow; flash-attention/GPU submodules skipped)"
mkdir -p "$ROOT"
if [ ! -d "$SRC/.git" ]; then
    git clone --depth 1 --branch v2.9.0 https://github.com/pytorch/pytorch.git "$SRC"
fi
cd "$SRC"
git submodule deinit -f third_party/flash-attention 2>/dev/null || true
git submodule update --init --recursive 2>&1 | tail -3

# PyTorch's build generates C++ from Python during configure; it needs a host interpreter
# with pyyaml + typing_extensions, independent of the Android target. Prefer the repo venv
# (the iOS script does the same) because modern distros refuse `pip install --user`.
if [ -z "${PYTHON:-}" ] && [ -x "$REPO/.venv/bin/python" ]; then
    PYTHON="$REPO/.venv/bin/python"
fi
PY="${PYTHON:-$(command -v python3)}"
# Windows venvs live in Scripts/, not bin/ — prefer the repo venv in either layout.
if [ -z "${PYTHON:-}" ] && [ -x "$REPO/.venv/Scripts/python.exe" ]; then
    PY="$REPO/.venv/Scripts/python.exe"
fi
"$PY" -c "import yaml, typing_extensions" 2>/dev/null || {
    echo "the build's codegen needs pyyaml + typing_extensions on $PY" >&2
    echo "  python3 -m venv $REPO/.venv && $REPO/.venv/bin/pip install pyyaml typing_extensions" >&2
    exit 1
}
NINJA="$(command -v ninja)"
export CMAKE_POLICY_VERSION_MINIMUM=3.5   # cmake 4.x compat for old submodules

# CMake's Android support will not honour a -DCMAKE_C_COMPILER override, and on a
# non-x86_64 Linux host it cannot even find the NDK's unified sysroot. The shim NDK
# solves both: CMake picks "the NDK's" compiler by its own rules, and that compiler is a
# wrapper around the host's native clang. See android_cmake_ndk in android-env.sh.
#
# On a Windows host the shim is pointless — the NDK's prebuilt toolchain IS native
# (toolchains/llvm/prebuilt/windows-x86_64 carries Windows clang/clang++/lld), and a
# #!/bin/sh wrapper script would not even be executable by CMake there. Use the real NDK.
case "$(basename "$NDK_PREBUILT")" in
    windows-*)
        echo "==> host-matching NDK toolchain ($(basename "$NDK_PREBUILT")) — no shim needed"
        SHIM_NDK="$ANDROID_NDK_HOME"
        # Native tools (cmake, ninja from a Windows venv) cannot open /c/... paths,
        # so everything crossing into them must be a native path. -m (mixed) not -w:
        # CMake reads backslashes as escape sequences ("E:\Android" = bad escape \A),
        # while forward-slash native paths work for every Windows tool here.
        winpath() { cygpath -m "$1"; }
        NATIVE_PATHS=1
        ;;
    *)
        SHIM_NDK="$(ANDROID_NDK_SHIM="$ROOT/ndk-shim" android_cmake_ndk)"
        winpath() { printf '%s' "$1"; }
        NATIVE_PATHS=
        ;;
esac
echo "==> cmake NDK: $SHIM_NDK"

echo "==> cmake configure (Android $ABI / lite interpreter / CPU)"
cmake -GNinja -S . -B "$BUILDDIR" \
  -DCMAKE_MAKE_PROGRAM="$(winpath "$NINJA")" -DPython_EXECUTABLE="$(winpath "$PY")" -DPYTHON_EXECUTABLE="$(winpath "$PY")" \
  -DCMAKE_SYSTEM_NAME=Android \
  -DCMAKE_SYSTEM_VERSION="$ANDROID_API" \
  -DCMAKE_ANDROID_ARCH_ABI="$ABI" \
  -DCMAKE_ANDROID_NDK="$(winpath "$SHIM_NDK")" \
  -DCMAKE_ANDROID_STL_TYPE=c++_static \
  -DCMAKE_BUILD_TYPE=Release \
  -DANDROID_ABI="$ABI" -DANDROID_PLATFORM="android-$ANDROID_API" \
  -DINTERN_BUILD_MOBILE=ON -DBUILD_LITE_INTERPRETER=ON \
  -DBUILD_PYTHON=OFF -DBUILD_TEST=OFF -DBUILD_BINARY=OFF \
  -DBUILD_SHARED_LIBS=OFF \
  -DUSE_DISTRIBUTED=OFF -DUSE_MKLDNN=OFF -DUSE_NNPACK=OFF \
  -DUSE_PYTORCH_QNNPACK=OFF -DUSE_XNNPACK=ON \
  -DUSE_CUDA=OFF -DUSE_VULKAN=OFF -DUSE_NUMPY=OFF -DUSE_OPENMP=OFF \
  -DUSE_BLAS=OFF -DUSE_LAPACK=OFF \
  -DCMAKE_INSTALL_PREFIX="$(winpath "$PWD/$BUILDDIR/install")"

echo "==> compile + install (long)"
cmake --build "$BUILDDIR" --target install -- -j"$(nproc)"

# Static libs, unlike iOS's dylibs: an APK has no dylib-embedding problem to solve, and
# linking them into our single JNI .so keeps one artifact per ABI.
DEST="$HERE/../libtorch-android/$ABI"
mkdir -p "$DEST"
cp -r "$SRC/$BUILDDIR/install/lib" "$SRC/$BUILDDIR/install/include" "$DEST/"
echo "==> done ($ABI) → $DEST"
ls "$DEST/lib/"*.a 2>/dev/null | head
