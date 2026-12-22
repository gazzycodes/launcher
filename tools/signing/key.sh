#!/usr/bin/env bash
# The key that signs every build. Android only installs an update signed with the same key, so it must never
# change and must never be lost. It is private: never commit it unencrypted, print it or attach it to anything.
#
#   key.sh ready       get the key ready for a build, and check that it is the right one
#   key.sh lock        encrypt the key with the SIGNING_PASSPHRASE secret into tools/signing/key.enc
#   key.sh apk FILE    check that a built app is signed with the right key
#
# Where the key lives:
#   before SIGNING_PASSPHRASE exists: in the Actions cache of this repository (kept alive by keep-key.yml)
#   after: in tools/signing/key.enc, encrypted (AES-256), which only that secret opens
set -euo pipefail
cd "$(dirname "$0")/../.."
KEY="$HOME/launcher-key/launcher.keystore"
ENC=tools/signing/key.enc
PIN=tools/signing/certificate.sha256   # public: anyone can read it from an APK
fail() { echo "::error::$*"; exit 1; }
plain() { tr -d ': \r\n' | tr '[:upper:]' '[:lower:]'; }
print_of() { keytool -list -v -keystore "$1" -storepass android 2>/dev/null | sed -n 's/^.*SHA256: *//p' | head -1 | plain; }
crypt() { openssl enc "$@" -aes-256-cbc -pbkdf2 -iter 1000000 -md sha256 -pass env:SIGNING_PASSPHRASE; }

case "${1:-}" in
  ready)
    mkdir -p "$(dirname "$KEY")"
    if [ -f "$ENC" ]; then
      [ -n "${SIGNING_PASSPHRASE:-}" ] || fail "The signing key is locked and the secret SIGNING_PASSPHRASE is missing."
      (umask 077; crypt -d -in "$ENC" -out "$KEY") || fail "SIGNING_PASSPHRASE doesn't open the signing key."
    elif [ ! -f "$KEY" ]; then
      # Only the very first build may make a key. Once a certificate is pinned, a missing key stops the build.
      [ ! -f "$PIN" ] || fail "The signing key is missing. No new one is made, because its builds would not install over the released ones."
      (umask 077; keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias launcher \
        -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Launcher" 2>/dev/null)
      echo "Made the signing key."
    fi
    found=$(print_of "$KEY")
    if [ -f "$PIN" ]; then [ "$found" = "$(plain < "$PIN")" ] || fail "This is not the key the releases are signed with."
    else echo "$found" > "$PIN"; echo "Certificate SHA-256 (public): $found"; fi
    [ -z "${GITHUB_ENV:-}" ] || echo "LAUNCHER_KEYSTORE=$KEY" >> "$GITHUB_ENV"
    ;;
  lock)
    [ -n "${SIGNING_PASSPHRASE:-}" ] || { echo "No SIGNING_PASSPHRASE yet, nothing to lock."; exit 0; }
    [ ! -f "$ENC" ] || { echo "Already locked."; exit 0; }
    [ "${#SIGNING_PASSPHRASE}" -ge 24 ] || fail "SIGNING_PASSPHRASE needs at least 24 characters, because the locked key is public."
    [ -f "$KEY" ] && [ "$(print_of "$KEY")" = "$(plain < "$PIN")" ] || fail "The right key isn't here, so nothing was locked."
    crypt -e -salt -in "$KEY" -out "$ENC"
    crypt -d -in "$ENC" | cmp - "$KEY" || { rm -f "$ENC"; fail "The locked key didn't open again."; }
    echo "Locked."
    ;;
  apk)
    signer=$(ls -d "${ANDROID_HOME:?}"/build-tools/*/apksigner | sort -V | tail -1)
    found=$("$signer" verify --print-certs "$2" | sed -n 's/^.*certificate SHA-256 digest: *//p' | sort -u | plain)
    [ ! -f "$PIN" ] || [ "$found" = "$(plain < "$PIN")" ] || fail "$2 is not signed with the release key."
    echo "$2 is signed with the release key."
    ;;
  *) echo "Usage: key.sh ready | lock | apk FILE"; exit 2 ;;
esac
