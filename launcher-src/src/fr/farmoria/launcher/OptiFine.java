package fr.farmoria.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * OptiFine en option. La licence d'OptiFine interdit de le redistribuer : le launcher ne l'héberge pas,
 * il ouvre la page officielle, récupère le fichier que le joueur a téléchargé, le garde de côté
 * et le met (ou l'enlève) dans le dossier mods à chaque lancement.
 */
public final class OptiFine {

    public static final String FILE = "OptiFine_1.8.9_HD_U_M5.jar";
    public static final String PAGE = "https://optifine.net/adloadx?f=" + FILE;
    private static final String BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";

    private OptiFine() {
    }

    private static boolean looksLike(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".jar") && (n.startsWith("optifine_1.8.9") || n.startsWith("preview_optifine_1.8.9"));
    }

    /** La copie gardée par le launcher, ou null. */
    public static File stored(File dir) {
        File[] fs = new File(dir, "optifine").listFiles();
        if (fs != null) for (File f : fs) if (looksLike(f.getName()) && f.isFile()) return f;
        return null;
    }

    /** Nom affichable de la version installée (OptiFine 1.8.9 HD U M5). */
    public static String label(File f) {
        String n = f.getName().replace(".jar", "").replace("preview_", "");
        return n.replace('_', ' ');
    }

    /** Cherche un OptiFine 1.8.9 fraîchement téléchargé (Téléchargements, Bureau). */
    public static File findDownloaded() {
        String home = System.getProperty("user.home");
        String[] places = {"Downloads", "Téléchargements", "Desktop", "Bureau", "OneDrive/Desktop", "OneDrive/Bureau"};
        File best = null;
        for (String p : places) {
            File[] fs = new File(home, p).listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                if (!f.isFile() || !looksLike(f.getName()) || f.length() < 100000) continue;
                if (best == null || f.lastModified() > best.lastModified()) best = f;
            }
        }
        return best;
    }

    private static boolean valid(File f) {
        ZipFile z = null;
        try {
            z = new ZipFile(f);
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                if (n.startsWith("optifine/") || n.startsWith("net/optifine/")) return true;
            }
            return false;
        } catch (IOException e) {
            return false;   // encore en cours de téléchargement
        } finally {
            if (z != null) try {
                z.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Range le fichier téléchargé dans le dossier du launcher. Renvoie la copie, ou null s'il n'y en a pas (encore). */
    public static File importDownloaded(File dir) {
        File src = findDownloaded();
        if (src == null) {   // déjà mis à la main dans mods/
            File[] fs = new File(dir, "mods").listFiles();
            if (fs != null) for (File f : fs) if (looksLike(f.getName()) && f.isFile()) src = f;
        }
        if (src == null || !valid(src)) return null;
        try {
            File out = new File(dir, "optifine");
            out.mkdirs();
            File[] old = out.listFiles();
            if (old != null) for (File o : old) if (!o.getName().equals(src.getName())) o.delete();
            File dst = new File(out, src.getName());
            Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return dst;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Télécharge OptiFine automatiquement depuis le site officiel (optifine.net) vers la machine du joueur.
     * On ne redistribue rien : on lit la page officielle, on récupère le vrai lien de téléchargement et on va
     * chercher le fichier directement chez OptiFine. Renvoie la copie rangée, ou null en cas d'échec.
     */
    public static File autoDownload(File dir) {
        try {
            Map<String, String> h = new HashMap<String, String>();
            h.put("User-Agent", BROWSER_UA);
            String page = fr.farmoria.launcher.Http.get(PAGE, h);
            Matcher m = Pattern.compile("downloadx\\?f=[^'\"<> ]+?&(?:amp;)?x=[0-9a-fA-F]+").matcher(page);
            if (!m.find()) return null;
            String rel = m.group().replace("&amp;", "&");
            String url = "https://optifine.net/" + rel;

            File out = new File(dir, "optifine");
            out.mkdirs();
            File dst = new File(out, FILE);

            Map<String, String> dh = new HashMap<String, String>();
            dh.put("User-Agent", BROWSER_UA);
            dh.put("Referer", PAGE);
            fr.farmoria.launcher.Http.download(url, dst, null, null, dh);

            if (valid(dst)) {
                File[] old = out.listFiles();
                if (old != null) for (File o : old) if (!o.getName().equals(dst.getName())) o.delete();
                return dst;
            }
            dst.delete();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Met OptiFine dans mods/ s'il est activé, l'enlève sinon. Renvoie le fichier utilisé, ou null. */
    public static File apply(File dir, boolean on) throws IOException {
        File mods = new File(dir, "mods");
        File have = on ? stored(dir) : null;
        if (on && have == null) have = importDownloaded(dir);
        if (on && have == null) have = autoDownload(dir);
        File[] fs = mods.listFiles();
        if (fs != null) for (File f : fs) {
            if (looksLike(f.getName()) && (have == null || !f.getName().equals(have.getName()))) f.delete();
        }
        if (have == null) return null;
        File dst = new File(mods, have.getName());
        if (!dst.isFile() || dst.length() != have.length()) {
            mods.mkdirs();
            Files.copy(have.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return have;
    }
}
