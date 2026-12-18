#!/usr/bin/env bash
# Run from the project root after build.py, prism.py and qa/verify_release.py.
set -eu
python qa/runtime.py
cd "$(mktemp -d build/probe.XXXXXX)"
cp=$(echo ../deps/{named,fabric,mapped-*}.jar ../deps/lib/*.jar|tr ' ' :)
mkdir -p classes game/mods
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -d classes -cp "$cp:../classes" ../../qa/Check.java ../../qa/MovementCheck.java
echo '{"schemaVersion":1,"id":"qa_mcvtt","version":"1.0.0","name":"QA","environment":"client","entrypoints":{"preLaunch":["qa.Check"]}}' >classes/fabric.mod.json
(cd classes;zip -qr ../qa-dev.jar .)
java -jar ../deps/remap.jar qa-dev.jar qa-prod.jar ../deps/yarn.tiny named intermediary ../deps/named.jar ../dev.jar ../deps/mapped*.jar
version=$(python -c 'import json;print(json.load(open("../../resources/fabric.mod.json"))["version"])')
unzip -jq "../../dist/MCVTT-$version-Prism-JEI.zip" '.minecraft/mods/*.jar' -d game/mods
cp qa-prod.jar game/mods/
cd game
timeout 90 java -Xmx1700M -XX:ActiveProcessorCount=4 -cp '../../runtime/*:../../deps/lib/*:../../deps/client.jar:../../deps/fabric.jar:../../deps/mixin.jar:../../deps/inter.jar' net.fabricmc.loader.impl.launch.knot.KnotClient --username Test --accessToken 0 --version 1.21.1 --gameDir . --assetsDir assets --assetIndex 17 --userType legacy --demo
