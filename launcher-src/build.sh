#!/bin/bash
# Compile le launcher (Java 8) et produit out/Farmoria-Launcher.jar (Gson inclus)
set -e
cd /home/claude/launcher
J8=/root/.gradle/jdks/azul_systems__inc_-8-amd64-linux.2/bin
rm -rf out/classes && mkdir -p out/classes
$J8/javac -encoding UTF-8 -nowarn -d out/classes -cp lib/gson-2.8.8.jar $(find src -name '*.java') 2>&1 | grep -v "^Note:" || true
test -f out/classes/fr/farmoria/launcher/Installer.class
cp -r res/* out/classes/
(cd out/classes && unzip -qo ../../lib/gson-2.8.8.jar 'com/*' -x 'META-INF/*')
printf 'Main-Class: fr.farmoria.launcher.Main\n' > out/manifest.txt
$J8/jar cfm out/Farmoria-Launcher.jar out/manifest.txt -C out/classes .
mkdir -p out/test && $J8/javac -encoding UTF-8 -d out/test -cp out/Farmoria-Launcher.jar test/*.java
echo "build ok $(du -h out/Farmoria-Launcher.jar | cut -f1)"
# petit programme de démarrage (mise à jour du launcher)
rm -rf out/boot && mkdir -p out/boot
$J8/javac -encoding UTF-8 -nowarn -d out/boot boot/fr/farmoria/boot/Boot.java
printf 'Main-Class: fr.farmoria.boot.Boot\n' > out/boot-manifest.txt
$J8/jar cfm out/FarmoriaBoot.jar out/boot-manifest.txt -C out/boot .
echo "boot ok $(du -h out/FarmoriaBoot.jar | cut -f1)"
