#!/usr/bin/env bash
# Launches Minecraft 26.3 + Fabric + Meteor + VolytraFly + THM Highway Bot with HeadlessMC.
# UNTESTED - written from HeadlessMC's docs. Needs Java 25 on the machine (HeadlessMC can also fetch it: `java 25`).
#
# One-time setup, inside the HeadlessMC prompt (java -jar headlessmc-launcher.jar):
#   login                       (Microsoft account that owns Minecraft; follow the link it prints)
#   fabric 26.3                 (installs Fabric Loader for 26.3)
#   download fabric:26.3        (if it asks)
# Then put these jars in the mods folder of the fabric:26.3 install (see `mod list fabric:26.3`):
#   meteor-client 26.3, VolytraFly (main/26.3 build), THM-Highway-Bot-0.1.0.jar, AnarchyMod (26.3 build, needed for 6b6t)
#
# Usage: ./run-headless.sh            -> patched-LWJGL headless (lightest, may crash on Meteor's renderer)
#        MODE=xvfb ./run-headless.sh  -> normal client on a virtual screen (heavier, more compatible)
set -euo pipefail
JAR="${HMC_JAR:-headlessmc-launcher.jar}"
SERVER="${SERVER:-6b6t.org:25565}"
XMX="${XMX:-1500M}"
JVM="-Xmx${XMX} -Xms512M -Djava.awt.headless=true"

if [[ "${MODE:-lwjgl}" == "xvfb" ]]; then
  # software rendering on a virtual display
  exec xvfb-run -a -s "-screen 0 854x480x24" \
    java -jar "$JAR" --command "launch fabric:26.3 --jvm \"${JVM//-Djava.awt.headless=true/}\" --game-args \"--quickPlayMultiplayer ${SERVER}\" -stay"
else
  exec java -jar "$JAR" --command "launch fabric:26.3 -lwjgl -paulscode --jvm \"${JVM}\" --game-args \"--quickPlayMultiplayer ${SERVER}\" -stay"
fi
