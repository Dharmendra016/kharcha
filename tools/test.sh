#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/tests
javac -encoding UTF-8 -d build/tests app/src/main/java/com/dharay/kharcha/Engine.java app/src/main/java/com/dharay/kharcha/Ledger.java tests/EngineTest.java
java -cp build/tests com.dharay.kharcha.EngineTest
