#!/usr/bin/env bash
# From the project root. Supply the original 0.19.0 JAR as the first argument.
set -eu
old=${1:-build/MCVTT-0.19.0.jar}
new=dist/MCVTT-0.20.0.jar
lib='build/deps/lib/*'
mkdir -p build/bridge20
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$old:$lib" -proc:none -d build/bridge20 qa/WorldBridge.java qa/RoomBridge.java
for cls in WorldBridge RoomBridge; do
    sample=$(mktemp -d build/bridge20.XXXXX)/sample
    java -cp "build/bridge20:$old:$lib" star.$cls write "$sample"
    java -cp "build/bridge20:$new:$lib" star.$cls read "$sample"
done
