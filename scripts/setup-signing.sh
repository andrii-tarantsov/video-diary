#!/usr/bin/env bash
# Creates a permanent signing key, stores it in GitHub Secrets and starts a new build.
# Requires openssl and an authenticated GitHub CLI (gh).
set -euo pipefail
umask 077

REPO="andrii-tarantsov/video-diary"
DIR="$HOME/.video-diary-signing"
KEYSTORE="$DIR/permanent.keystore"

mkdir -p "$DIR"

read -r -s -p "Keystore password (at least 6 characters): " PASSWORD
echo
if [ "${#PASSWORD}" -lt 6 ]; then
    echo "The password is too short." >&2
    exit 1
fi
export PASSWORD

if [ ! -f "$KEYSTORE" ]; then
    TMP="$(mktemp -d)"
    trap 'rm -rf "$TMP"' EXIT
    openssl req -x509 -newkey rsa:2048 -nodes -days 10000 -subj "/CN=Video Diary" \
        -keyout "$TMP/key.pem" -out "$TMP/cert.pem"
    openssl pkcs12 -export -name videodiary -inkey "$TMP/key.pem" -in "$TMP/cert.pem" \
        -out "$KEYSTORE" -passout env:PASSWORD
fi

# Fails here if the password does not match an existing keystore.
openssl pkcs12 -in "$KEYSTORE" -passin env:PASSWORD -noout

base64 < "$KEYSTORE" | gh secret set SIGNING_KEYSTORE_BASE64 --repo "$REPO"
printf '%s' "$PASSWORD" | gh secret set SIGNING_STORE_PASSWORD --repo "$REPO"
gh workflow run build-apk.yml --repo "$REPO"

echo "Done. Keystore: $KEYSTORE. Keep this file and the password."
