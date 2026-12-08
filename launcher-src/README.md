# Farmoria Launcher — code source

Launcher Minecraft 1.8.9 développé en Java (Swing).

## Modifier
Édite les fichiers Java dans `src/fr/farmoria/launcher/` directement sur GitHub
(bouton crayon ✏️ en haut à droite d'un fichier), ou clone le dépôt.

## Compiler (il faut un JDK 8)
```
bash build.sh
```
Produit `out/Farmoria-Launcher.jar`.

## Fichiers principaux
- `Main.java` — point d'entrée
- `LauncherUI.java` / `ui/` — interface (Swing)
- `MicrosoftAuth.java` — connexion compte Microsoft
- `OptiFine.java` — téléchargement/installation d'OptiFine
- `Installer.java`, `GameLauncher.java` — mise à jour des mods et lancement
- `Config.java` — version du launcher, URLs
