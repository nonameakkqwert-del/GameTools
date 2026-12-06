#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
D=$(mktemp -d); trap 'rm -rf "$D"' EXIT
javac -d "$D" app/src/main/java/io/royaletracker/app/YoloDecoder.java tests/DecoderTest.java
java -cp "$D" io.royaletracker.app.DecoderTest
node tests/manual.mjs
