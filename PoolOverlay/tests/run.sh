#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
sources=(app/src/main/java/io/pooloverlay/app/{Geometry,LineFinder}.java tests/Test.java)
if command -v javac >/dev/null; then
  javac -d "$T" "${sources[@]}"
else
  # The compiler module may be installed even if the javac launcher isn't.
  cat > "$T/Compile.java" <<'JAVA'
class Compile {
    public static void main(String[] args) {
        var compiler=javax.tools.ToolProvider.getSystemJavaCompiler();
        if (compiler==null) throw new IllegalStateException("Java compiler required");
        System.exit(compiler.run(null,null,null,args));
    }
}
JAVA
  java "$T/Compile.java" -d "$T" "${sources[@]}"
fi
java -cp "$T" io.pooloverlay.app.Test "$@"
