#!/bin/bash
# Builds if needed, then starts Daub. Any argument is opened as a picture.
set -euo pipefail
cd "$(dirname "$0")"

mvn -q -DskipTests package
exec java -Xdock:name=Daub -jar target/daub.jar "$@"
