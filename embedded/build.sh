#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export GOOS=android GOARCH=arm64 CGO_ENABLED=1
ndk="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.1.12297006}"
export CC="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android35-clang"
mkdir -p "$1"
go build -mod=readonly -buildvcs=false -tags ts_omit_logtail -p 5 -trimpath -buildmode=c-shared \
    -ldflags="-s -w -extldflags=-Wl,-z,max-page-size=16384" -o "$1/libprivatefeed.so" .
