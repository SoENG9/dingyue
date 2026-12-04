#!/usr/bin/env bash
# 订阅管家 · 单文件 HTML -> 可安装 APK（不依赖 Gradle / Android Studio）
# 用法：ANDROID_SDK=/path/to/android-sdk ./build.sh
# 签名：默认生成临时 debug 证书（out/debug.jks，仅本地开发用，不能覆盖已发布版本）。
#       如需用自己的证书：KEYSTORE_PATH=/path/to/your.jks KEYSTORE_PASS=xxx KEYSTORE_ALIAS=xxx ./build.sh
set -euo pipefail

A="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK="${ANDROID_SDK:-$A/android-sdk}"
BT="${BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
JAR="${ANDROID_JAR:-$SDK/platforms/android-35/android.jar}"
P="$A"
OUT="$A/out"

rm -rf "$OUT/classes" "$OUT/dex" "$OUT/compiled" "$OUT/gen"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/compiled" "$OUT/gen"

echo "[1/7] 生成黑金 launcher 图标 + 通知小图标"
python3 "$A/make_icons.py"

echo "[2/7] aapt2 compile 资源"
"$BT/aapt2" compile --dir "$P/res" -o "$OUT/compiled/res.zip"

echo "[3/7] aapt2 link（含 R.java）"
"$BT/aapt2" link -o "$OUT/unsigned.apk" \
  -I "$JAR" --manifest "$P/AndroidManifest.xml" \
  --java "$OUT/gen" \
  -A "$P/assets" --min-sdk-version 21 --target-sdk-version 36 \
  "$OUT/compiled/res.zip"

echo "[4/7] javac + d8"
javac -source 8 -target 8 -encoding UTF-8 -nowarn \
  -classpath "$JAR" -d "$OUT/classes" \
  "$P/src/com/dingyue/app/MainActivity.java" \
  "$OUT/gen/com/dingyue/app/R.java"
"$BT/d8" --lib "$JAR" --min-api 21 --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class' | sort)

echo "[5/7] 装入 classes.dex 并 zipalign"
( cd "$OUT/dex" && zip -q -X "$OUT/unsigned.apk" classes.dex )
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "[6/7] 签名（默认临时 debug 证书；正式升级请用 KEYSTORE_PATH 指定自己的证书）"
KS="${KEYSTORE_PATH:-$OUT/debug.jks}"
KS_ALIAS="${KEYSTORE_ALIAS:-androiddebugkey}"
KS_PASS="${KEYSTORE_PASS:-android}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"
if [ ! -f "$KS" ]; then
  echo "  未找到签名证书，生成临时 debug 证书：$KS"
  keytool -genkeypair -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 -validity 10950 \
    -storetype PKCS12 -keystore "$KS" \
    -storepass "$KS_PASS" -keypass "$KEY_PASS" \
    -dname "CN=Android Debug, OU=Android, O=Android, L=Unknown, ST=Unknown, C=US" >/dev/null 2>&1
fi
"$BT/apksigner" sign \
  --ks "$KS" --ks-type PKCS12 --ks-key-alias "$KS_ALIAS" \
  --ks-pass pass:"$KS_PASS" --key-pass pass:"$KEY_PASS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT/signed.apk" "$OUT/aligned.apk"

echo "[7/7] 验证并输出"
"$BT/apksigner" verify --verbose "$OUT/signed.apk"
cp "$OUT/signed.apk" "$A/订阅管家-v42.apk"
echo "完成：$A/订阅管家-v42.apk（升级前记得调大 AndroidManifest.xml 的 versionCode）"
