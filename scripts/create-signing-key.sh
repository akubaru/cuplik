#!/usr/bin/env bash
# Creates the Cuplik signing key on your own machine. Run once, keep the result forever.
# Needs openssl. With the GitHub CLI (gh) it can also store the key as repository secrets.
set -euo pipefail
umask 077

REPO="akubaru/cuplik"
DIR="${CUPLIK_KEY_DIR:-$HOME/cuplik-kunci}"

fail() { echo "GAGAL: $*" >&2; exit 1; }

command -v openssl >/dev/null || fail "openssl belum ada. Di Termux: pkg install openssl-tool"
[ ! -e "$DIR" ] || fail "$DIR sudah ada. Kunci lama tidak akan ditimpa."

mkdir -p "$DIR"
cd "$DIR"

openssl rand -hex 24 > password.txt
# The unencrypted key exists only until it is packed into the keystore.
trap 'rm -f key.pem cert.pem' EXIT
MSYS2_ARG_CONV_EXCL="/CN=" openssl req -x509 -newkey rsa:4096 -sha256 -days 10950 -nodes \
    -subj "/CN=akubaru" -keyout key.pem -out cert.pem 2>/dev/null || fail "kunci tidak bisa dibuat"
openssl pkcs12 -export -name cuplik -inkey key.pem -in cert.pem \
    -out cuplik-release.p12 -passout file:password.txt || fail "keystore tidak bisa dibuat"
openssl x509 -in cert.pem -noout -fingerprint -sha256 | sed 's/.*=//' > sidik-jari.txt

echo
echo "Kunci jadi, tersimpan di: $DIR"
echo "  cuplik-release.p12  kunci (RAHASIA)"
echo "  password.txt        password kunci (RAHASIA)"
echo "  sidik-jari.txt      aman dibagikan"
echo
echo "Sidik jari SHA-256:"
cat sidik-jari.txt
echo
echo "PENTING: simpan cadangan folder ini di password manager atau tempat aman lain."
echo "Kalau kuncinya hilang, Cuplik yang sudah terpasang tidak bisa di-update."
echo

manual() {
    echo "Kunci belum dikirim ke GitHub. Setelah gh terpasang dan login, jalankan:"
    echo "  cd \"$DIR\""
    echo "  openssl base64 -A -in cuplik-release.p12 | gh secret set SIGNING_KEY -R $REPO"
    echo "  gh secret set SIGNING_PASSWORD -R $REPO < password.txt"
}

if ! command -v gh >/dev/null || ! gh auth status >/dev/null 2>&1; then
    manual
    exit 0
fi

echo "Kirim kunci ke GitHub Secrets di $REPO, supaya APK bisa ditandatangani otomatis?"
echo "Isinya tidak bisa dibaca lagi dari GitHub, tapi siapa pun yang bisa mengubah"
echo "workflow di repo itu bisa memakainya."
answer=""
read -r -p "Ketik y untuk kirim: " answer || true
if [ "$answer" = "y" ] || [ "$answer" = "Y" ]; then
    openssl base64 -A -in cuplik-release.p12 | gh secret set SIGNING_KEY -R "$REPO"
    gh secret set SIGNING_PASSWORD -R "$REPO" < password.txt
    echo "Selesai. Kunci tersimpan di GitHub Secrets."
else
    manual
fi
