#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

OUT=build
JAVAC_FLAGS=(--release 21 -encoding UTF-8 -Xlint:all,-serial -g)

need() {
  command -v "$1" >/dev/null 2>&1 || { echo "error: '$1' not found; install a JDK 21" >&2; exit 1; }
}

compile() {
  need javac
  rm -rf "$OUT/main" "$OUT/test"
  mkdir -p "$OUT/main" "$OUT/test"
  find src/main/java -name '*.java' > "$OUT/main-sources.txt"
  javac "${JAVAC_FLAGS[@]}" -d "$OUT/main" @"$OUT/main-sources.txt"
  find src/test/java -name '*.java' > "$OUT/test-sources.txt"
  javac "${JAVAC_FLAGS[@]}" -cp "$OUT/main" -d "$OUT/test" @"$OUT/test-sources.txt"
}

run_tests() {
  need java
  java -ea -cp "$OUT/main:$OUT/test" turnstile.testkit.TestRunner "$OUT/test" "${1:-}"
}

package() {
  need jar
  printf 'Main-Class: turnstile.Main\n' > "$OUT/manifest.txt"
  jar --create --file "$OUT/turnstile.jar" --manifest "$OUT/manifest.txt" -C "$OUT/main" .
  echo "built $OUT/turnstile.jar"
}

case "${1:-all}" in
  all)     compile; run_tests; package ;;
  compile) compile ;;
  test)    compile; run_tests "${2:-}" ;;
  jar)     compile; package ;;
  clean)   rm -rf "$OUT" ;;
  *)       echo "usage: $0 [all|compile|test [pattern]|jar|clean]" >&2; exit 2 ;;
esac
