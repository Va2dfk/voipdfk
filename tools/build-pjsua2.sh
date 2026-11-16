#!/usr/bin/env bash
# Compile PJSIP/PJSUA2 pour Android et copie le résultat dans le module :pjsua2 du projet.
# À lancer dans WSL (Ubuntu), depuis la racine du projet :
#   bash tools/build-pjsua2.sh
# Variables optionnelles :
#   PJ_VERSION=2.x.y   tag pjproject (défaut : dernier tag stable 2.x publié)
#   NDK_VERSION=r27c   NDK Linux (LTS) téléchargé depuis dl.google.com
#   ABIS="arm64-v8a armeabi-v7a x86_64"
# Codecs/TLS : build minimal (G.711/G.722, pas de vidéo, pas d'OpenSSL). Voir docs/PJSIP.md.
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${WORK:-$HOME/pjsip-build}"
NDK_VERSION="${NDK_VERSION:-r27c}"
ABIS="${ABIS:-arm64-v8a armeabi-v7a x86_64}"
MODULE="$PROJECT_DIR/pjsua2/src/main"

echo "== Dépendances Ubuntu"
sudo apt-get update -qq
sudo apt-get install -y -qq build-essential git swig unzip curl openjdk-17-jdk-headless python3

mkdir -p "$WORK" && cd "$WORK"

echo "== NDK $NDK_VERSION (Linux)"
NDK_DIR="$WORK/android-ndk-$NDK_VERSION"
if [ ! -d "$NDK_DIR" ]; then
  curl -fL -o ndk.zip "https://dl.google.com/android/repository/android-ndk-$NDK_VERSION-linux.zip"
  unzip -q ndk.zip && rm ndk.zip
fi
export ANDROID_NDK_ROOT="$NDK_DIR"

echo "== pjproject"
if [ -z "${PJ_VERSION:-}" ]; then
  PJ_VERSION="$(git ls-remote --tags --refs https://github.com/pjsip/pjproject.git \
    | sed 's#.*refs/tags/##' | grep -E '^2\.[0-9]+(\.[0-9]+)?$' | sort -V | tail -1)"
fi
echo "   version : $PJ_VERSION"
[ -d pjproject ] || git clone -q https://github.com/pjsip/pjproject.git
cd pjproject
git fetch -q --tags && git checkout -q "$PJ_VERSION" && git clean -fdxq

cat > pjlib/include/pj/config_site.h <<'EOF'
#define PJ_CONFIG_ANDROID 1
#include <pj/config_site_sample.h>
#define PJMEDIA_HAS_VIDEO 0
EOF

rm -rf "$MODULE/java/org" "$MODULE/jniLibs"
mkdir -p "$MODULE/java" "$MODULE/jniLibs"

for ABI in $ABIS; do
  echo "== Compilation $ABI"
  git clean -fdxq -e pjlib/include/pj/config_site.h
  TARGET_ABI="$ABI" APP_PLATFORM=android-24 ./configure-android --use-ndk-cflags > "$WORK/configure-$ABI.log" 2>&1
  make dep > "$WORK/make-$ABI.log" 2>&1
  make >> "$WORK/make-$ABI.log" 2>&1
  make -C pjsip-apps/src/swig >> "$WORK/make-$ABI.log" 2>&1
  OUT=pjsip-apps/src/swig/java/android/pjsua2/src/main
  mkdir -p "$MODULE/jniLibs/$ABI"
  cp "$OUT/jniLibs/$ABI/"*.so "$MODULE/jniLibs/$ABI/"
  if [ ! -f "$MODULE/jniLibs/$ABI/libc++_shared.so" ]; then
    case "$ABI" in
      arm64-v8a) TRIPLE=aarch64-linux-android ;; armeabi-v7a) TRIPLE=arm-linux-androideabi ;;
      x86_64) TRIPLE=x86_64-linux-android ;; x86) TRIPLE=i686-linux-android ;;
    esac
    cp "$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/$TRIPLE/libc++_shared.so" "$MODULE/jniLibs/$ABI/"
  fi
  # Les sources Java générées par SWIG sont identiques pour toutes les ABI.
  [ -d "$MODULE/java/org" ] || cp -r "$OUT/java/org" "$MODULE/java/"
done

echo "$PJ_VERSION" > "$PROJECT_DIR/pjsua2/PJSIP_VERSION"
echo "== Terminé : $(find "$MODULE/jniLibs" -name '*.so' | wc -l) bibliothèques, version $PJ_VERSION"
echo "   Revenir dans Windows et compiler l'app (Gradle détecte le module automatiquement)."
