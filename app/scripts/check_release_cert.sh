#!/usr/bin/env bash
# Phase 10: the signed APK must carry the published release certificate (.github/ci/release-cert-sha256.txt).
#
#   app/scripts/check_release_cert.sh <apk> <cert file>
#
# Release #1 (v1.0.0-beta.1) stopped here with an empty digest: the old one-line check gave apksigner's
# output straight to sed, so a different line or a failed apksigner left nothing to compare and said
# nothing. Now every step either works or says why: the APK must exist, apksigner's whole output is
# printed (a certificate is public), any signer's "certificate SHA-256 digest" line counts, and each
# build-tools from the newest down is tried until one prints a digest. APKSIGNER=<path> picks one
# (a local test on Windows: APKSIGNER=.../apksigner.bat).
set -euo pipefail

apk="${1:?usage: check_release_cert.sh <apk> <cert file>}"
cert_file="${2:?usage: check_release_cert.sh <apk> <cert file>}"

if [ ! -f "$apk" ]; then
  echo "::error::No signed APK at $apk"
  exit 1
fi
if grep -q '^NOT-SET' "$cert_file"; then
  echo "::error::The release key's SHA-256 isn't in $cert_file yet (Phase 10.1)"
  exit 1
fi
expected="$(grep -v '^#' "$cert_file" | tr -d ' :\r\n' | tr 'A-F' 'a-f')"
if [ "${#expected}" -ne 64 ]; then
  echo "::error::$cert_file must hold one SHA-256 (64 hex digits), found '$expected'"
  exit 1
fi

# The digest from one apksigner run, or nothing.
digest_from() {
  local signer="$1" out
  echo "apksigner: $signer"
  if ! out="$("$signer" verify --print-certs "$apk" 2>&1)"; then
    printf '%s\n' "$out"
    echo "(this apksigner failed)"
    return 0
  fi
  printf '%s\n' "$out"
  printf '%s\n' "$out" | tr -d '\r' \
    | sed -n 's/^Signer[^:]*certificate SHA-256 digest: *//p' \
    | head -n 1 | tr -d ' :' | tr 'A-F' 'a-f' > "$digest_file"
}

digest_file="$(mktemp)"
trap 'rm -f "$digest_file"' EXIT
actual=""
if [ -n "${APKSIGNER:-}" ]; then
  digest_from "$APKSIGNER"
  actual="$(cat "$digest_file")"
else
  : "${ANDROID_HOME:?ANDROID_HOME is not set}"
  while IFS= read -r tools; do
    [ -x "${tools}apksigner" ] || continue
    digest_from "${tools}apksigner"
    actual="$(cat "$digest_file")"
    [ -n "$actual" ] && break
  done < <(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -Vr)
fi

if [ -z "$actual" ]; then
  echo "::error::No apksigner printed a certificate SHA-256 digest for $apk (its output is above)"
  exit 1
fi
echo "signed with SHA-256 $actual"
if [ "$actual" != "$expected" ]; then
  echo "::error::The APK isn't signed with the published release key ($cert_file: $expected)"
  exit 1
fi
echo "The APK carries the published release certificate."
