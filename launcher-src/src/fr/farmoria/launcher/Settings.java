package fr.farmoria.launcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Files;

/** Réglages du joueur (launcher/reglages.json). */
public class Settings {

    public int ramMo = defaultRam();
    public boolean closeOnLaunch = true;
    public boolean joinServer = true;
    /** OptiFine activé par défaut : utilisé dès qu il est trouvé (déjà rangé, dans mods/ ou dans Téléchargements). */
    public boolean useOptifine = true;
    public boolean showConsole = false;
    public boolean fullscreen = false;
    public int width = 1280;
    public int height = 720;
    public String javaArgs = "";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private transient File file;

    static int defaultRam() {
        long total = totalMemoryMo();
        if (total >= 12000) return 4096;
        if (total >= 7000) return 3072;
        return 2048;
    }

    public static long totalMemoryMo() {
        try {
            java.lang.management.OperatingSystemMXBean os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            if (os instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) os).getTotalPhysicalMemorySize() / 1048576L;
            }
        } catch (Throwable ignored) {
        }
        return 8192;
    }

    public static Settings load(File dir) {
        File f = new File(dir, "launcher/reglages.json");
        Settings s = null;
        try {
            if (f.isFile()) s = GSON.fromJson(new String(Files.readAllBytes(f.toPath()), Charset.forName("UTF-8")), Settings.class);
        } catch (Exception ignored) {
        }
        if (s == null) s = new Settings();
        if (s.ramMo < 1024) s.ramMo = 1024;
        if (s.javaArgs == null) s.javaArgs = "";
        s.file = f;
        return s;
    }

    public void save() {
        try {
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), GSON.toJson(this).getBytes(Charset.forName("UTF-8")));
        } catch (Exception ignored) {
        }
    }
}
