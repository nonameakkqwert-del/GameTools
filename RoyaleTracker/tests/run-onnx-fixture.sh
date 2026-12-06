#!/usr/bin/env bash
# Execute the actual Java model shape validator and YOLO decoder on desktop ONNX Runtime.
set -euo pipefail
fixture=$(realpath "${1:?fixture ZIP required}")
android=$(realpath "${2:?Android SDK android.jar required}")
onnx=$(realpath "${3:?desktop onnxruntime 1.32.0 JAR required}")
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/io/royaletracker/app
javac -cp "$onnx:$android" -d "$tmp" "$src"/{LocalDetector,YoloDecoder}.java tests/OnnxFixtureTest.java
java -cp "$tmp:$onnx:$android" io.royaletracker.app.OnnxFixtureTest "$fixture"
