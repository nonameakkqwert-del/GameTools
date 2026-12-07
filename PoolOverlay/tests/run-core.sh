#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
D=$(mktemp -d)
trap 'rm -rf "$D"' EXIT
base=app/src/main/java/io/pooloverlay
javac -d "$D" "$base"/physics/*.java replaycheck/PlannerGateTest.java tests/ShotEngineTest.java
java -cp "$D" io.pooloverlay.app.PlannerGateTest
java -cp "$D" io.pooloverlay.physics.ShotEngineTest
