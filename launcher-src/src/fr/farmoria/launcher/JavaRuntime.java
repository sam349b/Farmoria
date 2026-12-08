package fr.farmoria.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Minecraft 1.8.9 + Forge ne marche qu'avec Java 8. Si le launcher ne tourne pas déjà sur Java 8,
 * on télécharge un Java 8 (Eclipse Temurin) dans le dossier du launcher.
 */
public final class JavaRuntime {

    private JavaRuntime() {
    }

    static boolean windows() {
        return Config.osName().equals("windows");
    }

    static File javaIn(File home) {
        File bin = new File(home, "bin");
        if (windows()) {
            File w = new File(bin, "javaw.exe");
            return w.isFile() ? w : new File(bin, "java.exe");
        }
        return new File(bin, "java");
    }

    public static File ensure(File dir, Installer.Listener l) throws IOException {
        String override = System.getProperty("farmoria.java");
        if (override != null) return new File(override);
        if ("1.8".equals(System.getProperty("java.specification.version"))) {
            File j = javaIn(new File(System.getProperty("java.home")));
            if (j.isFile()) return j;
        }
        File rt = new File(dir, "runtime/java8");
        File found = find(rt);
        if (found != null) return found;

        l.status("Téléchargement de Java 8 (une seule fois)…");
        String os = Config.osName().equals("osx") ? "mac" : Config.osName();
        String arch = System.getProperty("os.arch").contains("aarch64") && !os.equals("mac") ? "aarch64" : "x64";
        JsonArray assets = new com.google.gson.JsonParser().parse(Http.get(
                "https://api.adoptium.net/v3/assets/latest/8/hotspot?image_type=jre&os=" + os + "&architecture=" + arch + "&vendor=eclipse"))
                .getAsJsonArray();
        if (assets.size() == 0) throw new IOException("Java 8 introuvable pour ce système");
        JsonObject pkg = assets.get(0).getAsJsonObject().getAsJsonObject("binary").getAsJsonObject("package");
        final String name = pkg.get("name").getAsString();
        final long size = pkg.get("size").getAsLong();
        File archive = new File(dir, "runtime/" + name);
        final long[] got = {0};
        Http.download(pkg.get("link").getAsString(), archive, null, new Http.Progress() {
            @Override
            public void bytes(long n) {
                got[0] += n;
            }
        });
        String sum = pkg.has("checksum") ? pkg.get("checksum").getAsString() : null;
        if (sum != null && !sum.equalsIgnoreCase(Http.hash(archive, "SHA-256"))) {
            archive.delete();
            throw new IOException("Java 8 téléchargé corrompu, réessaie");
        }
        l.status("Installation de Java 8…");
        deleteTree(rt);
        rt.mkdirs();
        if (name.endsWith(".zip")) unzip(archive, rt);
        else untargz(archive, rt);
        archive.delete();
        found = find(rt);
        if (found == null) throw new IOException("Installation de Java 8 ratée");
        found.setExecutable(true);
        return found;
    }

    private static File find(File rt) {
        if (!rt.isDirectory()) return null;
        File direct = javaIn(rt);
        if (direct.isFile()) return direct;
        File[] subs = rt.listFiles();
        if (subs == null) return null;
        for (File s : subs) {
            File j = javaIn(s);
            if (j.isFile()) return j;
            File mac = javaIn(new File(s, "Contents/Home"));
            if (mac.isFile()) return mac;
        }
        return null;
    }

    static void unzip(File zip, File out) throws IOException {
        ZipInputStream in = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)));
        try {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (e.getName().contains("..")) continue;
                File f = new File(out, e.getName());
                if (e.isDirectory()) {
                    f.mkdirs();
                    continue;
                }
                f.getParentFile().mkdirs();
                copy(in, f, -1);
            }
        } finally {
            in.close();
        }
    }

    /** Lecteur tar.gz minimal (ustar + noms longs GNU). */
    static void untargz(File tgz, File out) throws IOException {
        InputStream in = new BufferedInputStream(new GZIPInputStream(new FileInputStream(tgz)));
        try {
            byte[] h = new byte[512];
            String longName = null;
            while (true) {
                if (readFully(in, h) < 512) break;
                boolean empty = true;
                for (byte b : h) if (b != 0) { empty = false; break; }
                if (empty) break;
                String name = cstr(h, 0, 100);
                String prefix = cstr(h, 345, 155);
                if (!prefix.isEmpty()) name = prefix + "/" + name;
                long size = Long.parseLong(cstr(h, 124, 12).trim().isEmpty() ? "0" : cstr(h, 124, 12).trim(), 8);
                int mode = Integer.parseInt(cstr(h, 100, 8).trim().isEmpty() ? "644" : cstr(h, 100, 8).trim(), 8);
                char type = (char) h[156];
                if (type == 'L') {
                    byte[] nb = new byte[(int) size];
                    readFully(in, nb);
                    skip(in, pad(size));
                    longName = cstr(nb, 0, nb.length);
                    continue;
                }
                if (longName != null) {
                    name = longName;
                    longName = null;
                }
                if (name.contains("..")) {
                    skip(in, size + pad(size));
                    continue;
                }
                File f = new File(out, name);
                if (type == '5') {
                    f.mkdirs();
                } else if (type == '0' || type == 0) {
                    f.getParentFile().mkdirs();
                    copy(in, f, size);
                    skip(in, pad(size));
                    if ((mode & 0111) != 0) f.setExecutable(true);
                } else {
                    skip(in, size + pad(size));   // liens : non utiles pour lancer java
                }
            }
        } finally {
            in.close();
        }
    }

    private static long pad(long size) {
        return (512 - size % 512) % 512;
    }

    private static String cstr(byte[] b, int off, int len) {
        int end = off;
        while (end < off + len && b[end] != 0) end++;
        return new String(b, off, end - off, java.nio.charset.Charset.forName("UTF-8"));
    }

    private static int readFully(InputStream in, byte[] b) throws IOException {
        int t = 0;
        while (t < b.length) {
            int n = in.read(b, t, b.length - t);
            if (n < 0) break;
            t += n;
        }
        return t;
    }

    private static void skip(InputStream in, long n) throws IOException {
        while (n > 0) {
            long s = in.skip(n);
            if (s <= 0) {
                if (in.read() < 0) return;
                s = 1;
            }
            n -= s;
        }
    }

    private static void copy(InputStream in, File f, long limit) throws IOException {
        OutputStream o = new FileOutputStream(f);
        byte[] b = new byte[32768];
        try {
            if (limit < 0) {
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
            } else {
                long left = limit;
                while (left > 0) {
                    int n = in.read(b, 0, (int) Math.min(b.length, left));
                    if (n < 0) throw new IOException("Archive tronquée");
                    o.write(b, 0, n);
                    left -= n;
                }
            }
        } finally {
            o.close();
        }
    }

    static void deleteTree(File f) {
        File[] subs = f.listFiles();
        if (subs != null) for (File s : subs) deleteTree(s);
        f.delete();
    }
}
