#!/bin/bash
# Builds target/Daub.app (with a generated icon) using jpackage. macOS only:
# jpackage cannot cross-compile, so Windows installers come from package-windows.ps1.
set -euo pipefail
cd "$(dirname "$0")"

mvn -q -DskipTests package

echo "Drawing the application icon…"
mkdir -p target/icon
javac -d target/icon tools/MakeIcon.java
java -cp target/icon MakeIcon target/icon/icon-1024.png

rm -rf target/Daub.iconset target/Daub.app target/stage
mkdir -p target/Daub.iconset target/stage
for size in 16 32 64 128 256 512; do
    sips -z $size $size target/icon/icon-1024.png \
        --out "target/Daub.iconset/icon_${size}x${size}.png" >/dev/null
    sips -z $((size * 2)) $((size * 2)) target/icon/icon-1024.png \
        --out "target/Daub.iconset/icon_${size}x${size}@2x.png" >/dev/null
done
iconutil -c icns target/Daub.iconset -o target/Daub.icns

cp target/daub.jar target/stage/
jpackage --type app-image --name Daub --app-version 1.0 \
    --input target/stage --main-jar daub.jar \
    --main-class com.github.davidnewcomb.daub.Daub \
    --icon target/Daub.icns --dest target \
    --mac-package-identifier com.github.davidnewcomb.daub \
    --java-options "-Dapple.laf.useScreenMenuBar=true"
rm -rf target/stage
echo "Built target/Daub.app"
