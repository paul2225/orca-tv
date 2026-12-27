#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
tools=$sdk/build-tools/34.0.0
android=$sdk/platforms/android-34/android.jar
out=$(mktemp -d)
trap 'rm -rf -- "$out"' EXIT
mkdir -p "$out"/{classes,res/drawable-nodpi}
cp -R res/drawable "$out/res/"
cp ../themes/twilight/wallpapers/01-fuji-twilight.jpg "$out/res/drawable-nodpi/fuji.jpg"
cp ../themes/twilight/wallpapers/02-coastal-train.jpg "$out/res/drawable-nodpi/coast.jpg"
cp ../themes/twilight/wallpapers/03-ancient-arch.jpg "$out/res/drawable-nodpi/arch.jpg"
"$tools/aapt2" compile --dir "$out/res" -o "$out/res.zip"
"$tools/aapt2" link -I "$android" --manifest AndroidManifest.xml --java "$out" -o "$out/app.apk" "$out/res.zip"
javac --release 8 -encoding UTF-8 -cp "$android" -d "$out/classes" "$out/tv/orca/minimal/R.java" src/*.java
"$tools/d8" --min-api 26 --lib "$android" --output "$out" "$out"/classes/tv/orca/minimal/*.class
(cd "$out" && jar uf app.apk classes.dex)
"$tools/zipalign" -f 4 "$out/app.apk" "$out/aligned.apk"
dir=${XDG_DATA_HOME:-$HOME/.local/share}/orca-tv
mkdir -p "$dir"
if [[ ! -e "$dir/test.p12" ]]; then
    openssl rand -hex 32 > "$dir/test.pass"
    keytool -genkeypair -alias orca -dname "CN=Orca TV Development" -keyalg RSA -keysize 3072 \
        -validity 3650 -storetype PKCS12 -keystore "$dir/test.p12" -storepass:file "$dir/test.pass"
fi
"$tools/apksigner" sign --ks "$dir/test.p12" --ks-pass "file:$dir/test.pass" --out "$out/signed.apk" "$out/aligned.apk"
"$tools/apksigner" verify --verbose "$out/signed.apk"
cp "$out/signed.apk" Orca-TV.apk
sha256sum Orca-TV.apk
