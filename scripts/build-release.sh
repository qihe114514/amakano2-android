#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

signing_pem_dir="${AMAKANO_SIGNING_PEM_DIR:-}"
if [[ -z "$signing_pem_dir" ]]; then
    printf 'Set AMAKANO_SIGNING_PEM_DIR to the folder containing private.pem and certificate.pem.\n' >&2
    exit 2
fi

private_key="$signing_pem_dir/private.pem"
certificate="$signing_pem_dir/certificate.pem"
if [[ ! -f "$private_key" || ! -f "$certificate" ]]; then
    printf 'Signing folder must contain private.pem and certificate.pem.\n' >&2
    exit 2
fi

private_public_key_hash="$(openssl pkey -in "$private_key" -pubout -outform DER 2>/dev/null | shasum -a 256 | awk '{print $1}')"
certificate_public_key_hash="$(openssl x509 -in "$certificate" -pubkey -noout | openssl pkey -pubin -outform DER 2>/dev/null | shasum -a 256 | awk '{print $1}')"
if [[ "$private_public_key_hash" != "$certificate_public_key_hash" ]]; then
    printf 'The PEM private key and certificate do not match.\n' >&2
    exit 2
fi

sdk_dir="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$sdk_dir" && -f local.properties ]]; then
    sdk_dir="$(sed -n 's/^sdk\.dir=//p' local.properties | head -n 1)"
fi
if [[ -z "$sdk_dir" ]]; then
    printf 'Set ANDROID_HOME or ANDROID_SDK_ROOT to your Android SDK folder.\n' >&2
    exit 2
fi

build_tools_dir="$(find "$sdk_dir/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
apksigner="$build_tools_dir/apksigner"
aapt="$build_tools_dir/aapt"
if [[ ! -x "$apksigner" || ! -x "$aapt" ]]; then
    printf 'Android SDK build-tools with apksigner and aapt are required.\n' >&2
    exit 2
fi

umask 077
mkdir -p .signing apk
keystore="$repo_root/.signing/amakano-release.p12"
if [[ -n "${AMAKANO_ANDROID_STORE_PASSWORD:-}" ]]; then
    store_password="$AMAKANO_ANDROID_STORE_PASSWORD"
    printf '%s' "$store_password" > "$repo_root/.signing/store-password"
elif [[ -f "$repo_root/.signing/store-password" ]]; then
    store_password="$(cat "$repo_root/.signing/store-password")"
else
    openssl rand -hex 32 > "$repo_root/.signing/store-password"
    store_password="$(cat "$repo_root/.signing/store-password")"
fi
chmod 600 "$repo_root/.signing/store-password"
if [[ ! -f "$keystore" ]]; then
    openssl pkcs12 -export \
        -inkey "$private_key" \
        -in "$certificate" \
        -name amakano \
        -out "$keystore" \
        -passout "file:$repo_root/.signing/store-password"
fi

export AMAKANO_ANDROID_STORE_FILE="$keystore"
export AMAKANO_ANDROID_STORE_PASSWORD="$store_password"
export AMAKANO_ANDROID_KEY_ALIAS=amakano
export AMAKANO_ANDROID_KEY_PASSWORD="$store_password"

./gradlew :app:testDebugUnitTest :app:lint :app:assembleRelease

release_apk="$repo_root/app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$release_apk" ]]; then
    printf 'Release APK was not produced at %s.\n' "$release_apk" >&2
    exit 1
fi

"$apksigner" verify --verbose --print-certs "$release_apk" > .signing/apksigner-verification.txt
expected_fingerprint="$(openssl x509 -in "$certificate" -noout -fingerprint -sha256 | cut -d= -f2 | tr -d ':' | tr '[:upper:]' '[:lower:]')"
actual_fingerprint="$(awk '/Signer: certificate SHA-256 digest:/ {print $NF; exit}' .signing/apksigner-verification.txt | tr '[:upper:]' '[:lower:]')"
if [[ "$expected_fingerprint" != "$actual_fingerprint" ]]; then
    printf 'APK signing certificate does not match the Vela quick app certificate.\n' >&2
    exit 1
fi

version_code="$(sed -n 's/^[[:space:]]*versionCode = \([0-9][0-9]*\)$/\1/p' app/build.gradle.kts | head -n 1)"
version_name="$(sed -n 's/^[[:space:]]*versionName = "\([^"]*\)"$/\1/p' app/build.gradle.kts | head -n 1)"
if ! "$aapt" dump badging "$release_apk" | rg -q "^package: name='cn\.amakanotwo\.qihe' versionCode='$version_code' versionName='$version_name'"; then
    printf 'Release APK package name or version does not match the configured app.\n' >&2
    exit 1
fi

artifact="$repo_root/apk/甜蜜女友2-Android-v${version_name}-${version_code}.apk"
cp "$release_apk" "$artifact"
chmod 644 "$artifact"
printf 'Verified release APK: %s\n' "$artifact"
printf 'Signer SHA-256: %s\n' "$actual_fingerprint"
