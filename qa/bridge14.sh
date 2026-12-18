#!/usr/bin/env bash
# From the project root. Supply the original 0.14.0 JAR as the first argument.
set -eu
old=${1:-build/MCVTT-0.14.0.jar}
new=dist/MCVTT-0.15.0.jar
lib='build/deps/lib/*'
mkdir -p build/bridge
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$old:$lib" -proc:none -d build/bridge qa/WorldBridge.java qa/RoomBridge.java
for cls in WorldBridge RoomBridge; do
    home=$(mktemp -d build/bridge.XXXXX)/sample
    java -cp "build/bridge:$old:$lib" star.$cls write "$home"
    java -cp "build/bridge:$new:$lib" star.$cls read "$home"
    java -cp "$new:build/test:$lib" star.LegacyWorldProbe "$home/campaign.json"
done
