package fr.farmoria.launcher;

import java.io.File;

/** Réglages fixes du launcher Farmoria. */
public final class Config {

    public static final String LAUNCHER_VERSION = "1.4.1";
    public static final String MC_VERSION = "1.8.9";
    public static final String FORGE_VERSION = "1.8.9-11.15.1.2318-1.8.9";
    public static final String FORGE_ID = "1.8.9-forge" + FORGE_VERSION;

    /** Dépôt GitHub qui contient le mod, les actus et la config distante. */
    public static final String REPO_RAW = "https://raw.githubusercontent.com/sam349b/farmoria/main/";
    public static final String REMOTE_CONFIG = REPO_RAW + "launcher.json";
    public static final String MOD_URL = REPO_RAW + "Farmoria.jar";
    public static final String REPO_PAGE = "https://github.com/sam349b/farmoria";

    /** Serveur Farmoria par défaut (modifiable à distance avec "server" dans launcher.json). */
    public static final String DEFAULT_SERVER = "farmoria.mine.fun";

    public static final String VERSION_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    public static final String RESOURCES = "https://resources.download.minecraft.net/";
    public static final String[] LIB_MIRRORS = {
            "https://libraries.minecraft.net/",
            "https://maven.minecraftforge.net/",
            "https://repo1.maven.org/maven2/"
    };

    private Config() {
    }

    /** Dossier du jeu : %APPDATA%\.farmoria (Windows), ~/Library/Application Support/farmoria (Mac), ~/.farmoria (Linux). */
    public static File gameDir() {
        String override = System.getProperty("farmoria.dir");
        if (override != null) {
            return new File(override);
        }
        String os = System.getProperty("os.name").toLowerCase();
        String home = System.getProperty("user.home");
        if (os.contains("win")) {
            String appdata = System.getenv("APPDATA");
            return new File(appdata != null ? appdata : home, ".farmoria");
        }
        if (os.contains("mac")) {
            return new File(home, "Library/Application Support/farmoria");
        }
        return new File(home, ".farmoria");
    }

    public static String osName() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) return "windows";
        if (os.contains("mac")) return "osx";
        return "linux";
    }

    public static boolean is64() {
        String a = System.getProperty("os.arch");
        return a.contains("64");
    }
}
