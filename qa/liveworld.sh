#!/usr/bin/env bash
# Offline Minecraft TestServer. Uses a fresh disposable level below build/ each time.
set -eu
python qa/runtime.py
version=$(python -c 'import json;print(json.load(open("resources/fabric.mod.json"))["version"])')
mkdir -p build/offline
cd build/offline
r=$(mktemp -d trial.XXXX)
cd "$r"
cp=$(echo ../../deps/{named,fabric,mapped-*}.jar ../../deps/lib/*.jar|tr ' ' :)
mkdir -p classes game/mods
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -d classes -cp "$cp:../../classes" ../../../qa/LiveWorld.java
echo '{"schemaVersion":1,"id":"qa_album_world","version":"1.0.0","name":"QA album local world","environment":"client","entrypoints":{"preLaunch":["star.LiveWorld"]}}' >classes/fabric.mod.json
(cd classes;zip -qr ../qa-dev.jar .)
java -jar ../../deps/remap.jar qa-dev.jar qa-prod.jar ../../deps/yarn.tiny named intermediary ../../deps/named.jar ../../dev.jar ../../deps/mapped*.jar
unzip -jq "../../../dist/MCVTT-$version-Prism-JEI.zip" '.minecraft/mods/*.jar' -d game/mods
cp qa-prod.jar game/mods/
cd game
timeout 100 java -Xmx1800M -XX:ActiveProcessorCount=4 -cp '../../../runtime/*:../../../deps/lib/*:../../../deps/client.jar:../../../deps/fabric.jar:../../../deps/mixin.jar:../../../deps/inter.jar' net.fabricmc.loader.impl.launch.knot.KnotClient --gameDir . --demo
