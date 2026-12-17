@echo off
cd /d "%~dp0"
title Farmoria Launcher
echo Demarrage du launcher Farmoria...
java -jar Farmoria-Launcher.jar
if errorlevel 1 (
  echo.
  echo [ERREUR] Java 8 est introuvable ou le launcher a plante.
  echo Installe Java 8 : https://adoptium.net  (Temurin 8 - JRE^)
  echo Puis relance ce fichier.
  echo.
  pause
)
