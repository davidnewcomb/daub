#!/bin/bash
# Builds a Linux package for Daub with jpackage.
#
# Must be run on Linux: jpackage cannot cross-compile, so a Mac or Windows machine
# cannot produce a .deb or .rpm. Needs a JDK 17 or newer.
#
#   ./package-linux.sh             # deb or rpm, whichever this system can build
#   ./package-linux.sh deb         # needs dpkg-deb and fakeroot
#   ./package-linux.sh rpm         # needs rpmbuild
#   ./package-linux.sh app-image   # just a folder with bin/Daub, no packaging tools needed
set -euo pipefail
cd "$(dirname "$0")"

VERSION=1.0.0
# Debian insists on a maintainer address; override it if you repackage this yourself.
MAINTAINER="${DAUB_MAINTAINER:-david.newcomb@bigsoft.co.uk}"

require() {
    local missing=()
    for command in "$@"; do
        command -v "$command" >/dev/null 2>&1 || missing+=("$command")
    done
    if [ ${#missing[@]} -gt 0 ]; then
        echo "Missing: ${missing[*]}" >&2
        echo "  Debian and Ubuntu: sudo apt install fakeroot" >&2
        echo "  Fedora and RHEL:   sudo dnf install rpm-build" >&2
        echo "Or build without packaging tools: ./package-linux.sh app-image" >&2
        exit 1
    fi
}

TYPE="${1:-auto}"
if [ "$TYPE" = "auto" ]; then
    if command -v dpkg-deb >/dev/null 2>&1; then
        TYPE=deb
    elif command -v rpmbuild >/dev/null 2>&1; then
        TYPE=rpm
    else
        TYPE=app-image
    fi
    echo "Building a $TYPE (pass deb, rpm or app-image to choose)."
fi

require jpackage
case "$TYPE" in
    deb) require dpkg-deb fakeroot ;;
    rpm) require rpmbuild ;;
    app-image) ;;
    *) echo "Unknown type '$TYPE'. Use deb, rpm or app-image." >&2; exit 2 ;;
esac

echo "Building the jar…"
mvn -q -DskipTests package

echo "Drawing the application icon…"
mkdir -p target/icon target/stage
javac -d target/icon tools/MakeIcon.java
java -cp target/icon MakeIcon target/icon/daub-256.png

cp target/daub.jar target/stage/
rm -rf target/Daub

arguments=(
    --type "$TYPE"
    --name Daub
    --app-version "$VERSION"
    --input target/stage
    --main-jar daub.jar
    --main-class com.github.davidnewcomb.daub.Daub
    --icon target/icon/daub-256.png
    --dest target
    --vendor "David Newcomb"
    --description "A bitmap painting program"
    --copyright "Copyright (c) 2027 David Newcomb"
)
if [ "$TYPE" != "app-image" ]; then
    arguments+=(
        --linux-package-name daub        # package names are lower case
        --linux-app-category graphics    # deb Section, rpm Group
        --linux-menu-group Graphics
        --linux-shortcut                 # a .desktop entry in the applications menu
    )
fi
if [ "$TYPE" = "deb" ]; then
    arguments+=(--linux-deb-maintainer "$MAINTAINER")
fi

echo "Running jpackage ($TYPE)…"
jpackage "${arguments[@]}"

rm -rf target/stage
find target -maxdepth 1 \( -name 'daub*.deb' -o -name 'daub*.rpm' -o -name 'Daub' \) \
    -exec echo "Built {}" \;
