#!/usr/bin/env bash
# Run from the project root, optionally passing the original 0.21.1 JAR.
set -eu
old=${1:-dist/MCVTT-0.21.1.jar}
version=$(python -c 'import json;print(json.load(open("resources/fabric.mod.json"))["version"])')
new="dist/MCVTT-$version.jar"
lib='build/deps/lib/*'
mkdir -p build/bridge22
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$old:$lib" -proc:none -d build/bridge22 qa/WorldBridge.java qa/RoomBridge.java
for cls in WorldBridge RoomBridge; do
    sample=$(mktemp -d build/bridge22.XXXXX)/sample
    java -cp "build/bridge22:$old:$lib" star.$cls write "$sample"
    java -cp "build/bridge22:$new:$lib" star.$cls read "$sample"
done
