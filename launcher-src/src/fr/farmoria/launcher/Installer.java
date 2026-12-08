package fr.farmoria.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Installe et vérifie tout ce qu'il faut pour jouer : Java 8, Minecraft 1.8.9, Forge, les ressources et les mods.
 * Tout est rangé dans le dossier du launcher (jamais dans .minecraft).
 */
public class Installer {

    public interface Listener {
        void status(String text);

        void progress(double value, String detail);
    }

    /** Résultat : tout ce qu'il faut pour lancer le jeu. */
    public static class Result {
        public File java;
        public List<File> classpath = new ArrayList<File>();
        public File nativesDir;
        public String mainClass;
        public String minecraftArguments;
        public String assetIndex;
        public String logConfigArg;
        public String modVersion;
    }

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final File dir;
    private final Listener listener;
    private final boolean repair;
    private final RemoteConfig remote;

    public Installer(File dir, RemoteConfig remote, boolean repair, Listener listener) {
        this.dir = dir;
        this.remote = remote;
        this.repair = repair;
        this.listener = listener;
    }

    // ------------------------------------------------------------------ téléchargements groupés

    private static class Job {
        final String[] urls;
        final File file;
        final String sha1;
        final long size;

        Job(String[] urls, File file, String sha1, long size) {
            this.urls = urls;
            this.file = file;
            this.sha1 = sha1;
            this.size = size;
        }
    }

    private boolean needs(File f, String sha1, long size) throws IOException {
        if (!f.isFile() || f.length() == 0) return true;
        if (size > 0 && f.length() != size) return true;
        return repair && sha1 != null && !sha1.equalsIgnoreCase(Http.sha1(f));
    }

    /** Télécharge une liste de fichiers en parallèle (8 à la fois) en affichant la progression. */
    private void runJobs(String label, final List<Job> jobs) throws IOException {
        if (jobs.isEmpty()) return;
        long total = 0;
        for (Job j : jobs) total += j.size > 0 ? j.size : 300000;
        final long fTotal = total;
        final AtomicLong done = new AtomicLong();
        final AtomicLong files = new AtomicLong();
        final long start = System.currentTimeMillis();
        listener.status(label);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> fs = new ArrayList<Future<?>>();
        for (final Job j : jobs) {
            fs.add(pool.submit(new java.util.concurrent.Callable<Void>() {
                @Override
                public Void call() throws Exception {
                    IOException last = null;
                    final long[] got = {0};
                    for (String u : j.urls) {
                        try {
                            Http.download(u, j.file, j.sha1, new Http.Progress() {
                                @Override
                                public void bytes(long n) {
                                    got[0] += n;
                                    report(done.addAndGet(n), fTotal, files.get(), jobs.size(), start);
                                }
                            });
                            last = null;
                            break;
                        } catch (IOException e) {
                            done.addAndGet(-got[0]);
                            got[0] = 0;
                            last = e;
                        }
                    }
                    if (last != null) throw last;
                    if (j.size <= 0) done.addAndGet(300000 - got[0]);
                    report(done.get(), fTotal, files.incrementAndGet(), jobs.size(), start);
                    return null;
                }
            }));
        }
        pool.shutdown();
        try {
            for (Future<?> f : fs) {
                try {
                    f.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    pool.shutdownNow();
                    Throwable c = e.getCause();
                    if (c instanceof IOException) throw (IOException) c;
                    throw new IOException(c);
                }
            }
            pool.awaitTermination(1, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            pool.shutdownNow();
            throw new IOException("Installation interrompue");
        }
    }

    private void report(long done, long total, long files, int count, long start) {
        double secs = Math.max(0.5, (System.currentTimeMillis() - start) / 1000.0);
        double speed = done / secs;
        String detail = files + " / " + count + " fichiers  ·  " + size(done) + " / " + size(total) + "  ·  " + size((long) speed) + "/s";
        listener.progress(Math.min(1.0, done / (double) Math.max(1, total)), detail);
    }

    static String size(long b) {
        if (b < 1024 * 1024) return Math.max(0, b / 1024) + " Ko";
        return String.format("%.1f Mo", b / 1048576.0);
    }

    // ------------------------------------------------------------------ installation

    public Result install() throws IOException {
        Result r = new Result();
        dir.mkdirs();

        listener.status("Vérification de Java…");
        listener.progress(0, "");
        r.java = JavaRuntime.ensure(dir, listener);

        // ---- version vanilla
        listener.status("Lecture de Minecraft " + Config.MC_VERSION + "…");
        File vdir = new File(dir, "versions/" + Config.MC_VERSION);
        File vjson = new File(vdir, Config.MC_VERSION + ".json");
        JsonObject version;
        if (vjson.isFile() && !repair) {
            version = readJson(vjson);
        } else {
            JsonObject manifest = Http.getJson(Config.VERSION_MANIFEST);
            String url = null;
            for (JsonElement e : manifest.getAsJsonArray("versions")) {
                if (e.getAsJsonObject().get("id").getAsString().equals(Config.MC_VERSION)) {
                    url = e.getAsJsonObject().get("url").getAsString();
                }
            }
            if (url == null) throw new IOException("Version " + Config.MC_VERSION + " introuvable chez Mojang");
            String body = Http.get(url);
            vdir.mkdirs();
            Files.write(vjson.toPath(), body.getBytes(UTF8));
            version = new JsonParser().parse(body).getAsJsonObject();
        }

        List<Job> jobs = new ArrayList<Job>();
        List<File> natives = new ArrayList<File>();
        List<File> cpVanilla = new ArrayList<File>();

        // client
        JsonObject client = version.getAsJsonObject("downloads").getAsJsonObject("client");
        File clientJar = new File(vdir, Config.MC_VERSION + ".jar");
        if (needs(clientJar, str(client, "sha1"), client.get("size").getAsLong())) {
            jobs.add(new Job(new String[]{str(client, "url")}, clientJar, str(client, "sha1"), client.get("size").getAsLong()));
        }

        // bibliothèques vanilla
        String os = Config.osName();
        for (JsonElement e : version.getAsJsonArray("libraries")) {
            JsonObject lib = e.getAsJsonObject();
            if (!allowed(lib, os)) continue;
            JsonObject dl = lib.getAsJsonObject("downloads");
            if (lib.has("natives")) {
                JsonObject nat = lib.getAsJsonObject("natives");
                if (!nat.has(os)) continue;
                String key = nat.get(os).getAsString().replace("${arch}", Config.is64() ? "64" : "32");
                if (dl == null || !dl.has("classifiers") || !dl.getAsJsonObject("classifiers").has(key)) continue;
                JsonObject a = dl.getAsJsonObject("classifiers").getAsJsonObject(key);
                File f = new File(dir, "libraries/" + str(a, "path"));
                natives.add(f);
                if (needs(f, str(a, "sha1"), a.get("size").getAsLong())) {
                    jobs.add(new Job(new String[]{str(a, "url")}, f, str(a, "sha1"), a.get("size").getAsLong()));
                }
            }
            if (dl != null && dl.has("artifact")) {
                JsonObject a = dl.getAsJsonObject("artifact");
                File f = new File(dir, "libraries/" + str(a, "path"));
                cpVanilla.add(f);
                if (needs(f, str(a, "sha1"), a.get("size").getAsLong())) {
                    jobs.add(new Job(new String[]{str(a, "url")}, f, str(a, "sha1"), a.get("size").getAsLong()));
                }
            }
        }

        // ---- Forge (profil embarqué dans le launcher)
        JsonObject forge = new JsonParser().parse(new InputStreamReader(
                Installer.class.getResourceAsStream("forge-1.8.9.json"), UTF8)).getAsJsonObject();
        List<File> cpForge = new ArrayList<File>();
        for (JsonElement e : forge.getAsJsonArray("libraries")) {
            JsonObject lib = e.getAsJsonObject();
            if (lib.has("clientreq") && !lib.get("clientreq").getAsBoolean()) continue;
            String name = str(lib, "name");
            String path = mavenPath(name);
            File f = new File(dir, "libraries/" + path);
            cpForge.add(f);
            String sha = null;
            if (lib.has("checksums")) sha = lib.getAsJsonArray("checksums").get(0).getAsString();
            if (!needs(f, sha, 0)) continue;
            String[] urls;
            if (name.startsWith("net.minecraftforge:forge:")) {
                urls = new String[]{"https://maven.minecraftforge.net/" + path.replace(".jar", "-universal.jar")};
                sha = null;
            } else if (lib.has("url")) {
                urls = new String[]{Config.LIB_MIRRORS[1] + path, Config.LIB_MIRRORS[2] + path, Config.LIB_MIRRORS[0] + path};
            } else {
                urls = new String[]{Config.LIB_MIRRORS[0] + path, Config.LIB_MIRRORS[2] + path, Config.LIB_MIRRORS[1] + path};
            }
            jobs.add(new Job(urls, f, sha, 0));
        }

        // ---- config log4j sécurisée de Mojang (faille Log4Shell)
        if (version.has("logging") && version.getAsJsonObject("logging").has("client")) {
            JsonObject lc = version.getAsJsonObject("logging").getAsJsonObject("client");
            JsonObject lf = lc.getAsJsonObject("file");
            File f = new File(dir, "assets/log_configs/" + str(lf, "id"));
            if (needs(f, str(lf, "sha1"), lf.get("size").getAsLong())) {
                jobs.add(new Job(new String[]{str(lf, "url")}, f, str(lf, "sha1"), lf.get("size").getAsLong()));
            }
            r.logConfigArg = str(lc, "argument").replace("${path}", f.getAbsolutePath());
        }

        runJobs("Étape 1/3 · Minecraft et Forge…", jobs);

        // ---- ressources (sons, langues…)
        JsonObject ai = version.getAsJsonObject("assetIndex");
        r.assetIndex = str(ai, "id");
        File idx = new File(dir, "assets/indexes/" + r.assetIndex + ".json");
        if (needs(idx, str(ai, "sha1"), ai.get("size").getAsLong())) {
            Http.download(str(ai, "url"), idx, str(ai, "sha1"), null);
        }
        JsonObject objects = readJson(idx).getAsJsonObject("objects");
        List<Job> assets = new ArrayList<Job>();
        listener.status("Vérification des ressources…");
        for (java.util.Map.Entry<String, JsonElement> e : objects.entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            String h = str(o, "hash");
            File f = new File(dir, "assets/objects/" + h.substring(0, 2) + "/" + h);
            long sz = o.get("size").getAsLong();
            if (needs(f, h, sz)) {
                assets.add(new Job(new String[]{Config.RESOURCES + h.substring(0, 2) + "/" + h}, f, h, sz));
            }
        }
        runJobs("Étape 2/3 · Sons et langues…", assets);

        // ---- mods
        r.modVersion = syncMods();

        // ---- natives
        listener.status("Préparation des bibliothèques natives…");
        r.nativesDir = new File(dir, "natives/" + Config.MC_VERSION);
        extractNatives(natives, r.nativesDir);

        // ---- classpath (Forge d'abord, sans doublons)
        Set<String> seen = new HashSet<String>();
        for (File f : cpForge) if (seen.add(f.getName())) r.classpath.add(f);
        for (File f : cpVanilla) if (seen.add(f.getName())) r.classpath.add(f);
        r.classpath.add(clientJar);
        r.mainClass = str(forge, "mainClass");
        r.minecraftArguments = str(forge, "minecraftArguments");
        listener.progress(1, "");
        listener.status("Prêt");
        return r;
    }

    // ------------------------------------------------------------------ mods

    /** Met les mods du dépôt dans le dossier mods (Farmoria + mods ajoutés plus tard). Renvoie la version du mod. */
    private String syncMods() throws IOException {
        listener.status("Mise à jour du mod Farmoria…");
        File mods = new File(dir, "mods");
        mods.mkdirs();
        File managed = new File(dir, "launcher/mods-geres.txt");
        Set<String> before = new LinkedHashSet<String>();
        if (managed.isFile()) for (String l : Files.readAllLines(managed.toPath(), UTF8)) if (!l.trim().isEmpty()) before.add(l.trim());
        Set<String> now = new LinkedHashSet<String>();
        List<Job> jobs = new ArrayList<Job>();
        List<RemoteConfig.Mod> list = remote.mods();
        for (RemoteConfig.Mod m : list) {
            File f = new File(mods, m.file);
            now.add(m.file);
            boolean get;
            if (m.sha1 != null) {
                get = !f.isFile() || !m.sha1.equalsIgnoreCase(Http.sha1(f));
            } else {
                get = true;   // pas d'empreinte connue : on reprend toujours la dernière version
            }
            if (get) {
                String url = m.url + (m.url.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();
                jobs.add(new Job(new String[]{url}, f, m.sha1, m.size));
            }
        }
        try {
            runJobs("Étape 3/3 · Mod Farmoria…", jobs);
        } catch (IOException e) {
            // pas d'internet ou dépôt injoignable : on garde les mods déjà installés
            boolean all = true;
            for (RemoteConfig.Mod m : list) all &= new File(mods, m.file).isFile();
            if (!all) throw e;
        }
        // anciens fichiers gérés par le launcher qui ne sont plus dans la liste
        for (String old : before) {
            if (!now.contains(old)) new File(mods, old).delete();
        }
        // anciennes copies du mod sous un autre nom (Farmoria-2.0.jar…)
        File[] fs = mods.listFiles();
        if (fs != null) for (File f : fs) {
            String n = f.getName();
            if (n.toLowerCase().startsWith("farmoria") && n.endsWith(".jar") && !now.contains(n)) f.delete();
        }
        managed.getParentFile().mkdirs();
        Files.write(managed.toPath(), new ArrayList<String>(now), UTF8);
        return remote.modVersion();
    }

    // ------------------------------------------------------------------ outils

    private void extractNatives(List<File> jars, File out) throws IOException {
        out.mkdirs();
        for (File jar : jars) {
            ZipFile z = new ZipFile(jar);
            try {
                Enumeration<? extends ZipEntry> en = z.entries();
                while (en.hasMoreElements()) {
                    ZipEntry ze = en.nextElement();
                    String n = ze.getName();
                    if (ze.isDirectory() || n.startsWith("META-INF") || n.contains("..")) continue;
                    File f = new File(out, n);
                    if (f.isFile() && f.length() == ze.getSize()) continue;
                    f.getParentFile().mkdirs();
                    InputStream in = z.getInputStream(ze);
                    OutputStream o = new FileOutputStream(f);
                    byte[] b = new byte[16384];
                    int k;
                    while ((k = in.read(b)) > 0) o.write(b, 0, k);
                    o.close();
                    in.close();
                }
            } finally {
                z.close();
            }
        }
    }

    static boolean allowed(JsonObject lib, String os) {
        if (!lib.has("rules")) return true;
        boolean ok = false;
        for (JsonElement e : lib.getAsJsonArray("rules")) {
            JsonObject rule = e.getAsJsonObject();
            boolean match = true;
            if (rule.has("os")) {
                JsonObject o = rule.getAsJsonObject("os");
                if (o.has("name") && !o.get("name").getAsString().equals(os)) match = false;
            }
            if (match) ok = "allow".equals(str(rule, "action"));
        }
        return ok;
    }

    static String mavenPath(String name) {
        String[] p = name.split(":");
        String file = p[1] + "-" + p[2] + (p.length > 3 ? "-" + p[3] : "") + ".jar";
        return p[0].replace('.', '/') + "/" + p[1] + "/" + p[2] + "/" + file;
    }

    static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    static JsonObject readJson(File f) throws IOException {
        return new JsonParser().parse(new String(Files.readAllBytes(f.toPath()), UTF8)).getAsJsonObject();
    }

    static List<String> list(JsonArray a) {
        List<String> l = new ArrayList<String>();
        if (a != null) for (JsonElement e : a) l.add(e.getAsString());
        return Collections.unmodifiableList(l);
    }
}
