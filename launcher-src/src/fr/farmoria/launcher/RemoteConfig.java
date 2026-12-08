package fr.farmoria.launcher;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Config distante (launcher.json sur le dépôt GitHub) : identifiant Microsoft, liste des mods, actus.
 * Gardée en cache pour pouvoir jouer sans internet.
 */
public class RemoteConfig {

    public static class Mod {
        public String file;
        public String url;
        public String sha1;
        public long size;
    }

    public static class News {
        public String title;
        public String date;
        public String text;
        public String tag;
    }

    private final JsonObject json;
    public final boolean online;

    private RemoteConfig(JsonObject json, boolean online) {
        this.json = json;
        this.online = online;
    }

    public static RemoteConfig load(File dir) {
        File cache = new File(dir, "launcher/launcher-cache.json");
        Charset utf8 = Charset.forName("UTF-8");
        try {
            String local = System.getProperty("farmoria.remoteFile");
            String body = local != null ? new String(Files.readAllBytes(new File(local).toPath()), utf8)
                    : Http.get(Config.REMOTE_CONFIG + "?t=" + System.currentTimeMillis());
            JsonObject j = new JsonParser().parse(body).getAsJsonObject();
            cache.getParentFile().mkdirs();
            Files.write(cache.toPath(), body.getBytes(utf8));
            return new RemoteConfig(j, true);
        } catch (Exception e) {
            try {
                if (cache.isFile()) {
                    return new RemoteConfig(new JsonParser().parse(new String(Files.readAllBytes(cache.toPath()), utf8)).getAsJsonObject(), false);
                }
            } catch (Exception ignored) {
            }
            return new RemoteConfig(new JsonObject(), false);
        }
    }

    public String clientId() {
        String id = System.getProperty("farmoria.clientId");
        if (id != null) return id;
        String s = Installer.str(json, "clientId");
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    public String modVersion() {
        String s = Installer.str(json, "modVersion");
        return s == null ? "?" : s;
    }

    public String launcherVersion() {
        return Installer.str(json, "launcherVersion");
    }

    /** Adresse du serveur Farmoria (ex. farmoria.mine.fun ou ip:port). */
    public String server() {
        String s = Installer.str(json, "server");
        return s == null || s.trim().isEmpty() ? Config.DEFAULT_SERVER : s.trim();
    }

    public String banner() {
        return Installer.str(json, "message");
    }

    public List<Mod> mods() {
        List<Mod> l = new ArrayList<Mod>();
        if (json.has("mods")) {
            for (JsonElement e : json.getAsJsonArray("mods")) {
                JsonObject o = e.getAsJsonObject();
                Mod m = new Mod();
                m.file = Installer.str(o, "file");
                m.url = Installer.str(o, "url");
                m.sha1 = Installer.str(o, "sha1");
                m.size = o.has("size") ? o.get("size").getAsLong() : 0;
                if (m.file != null && m.url != null && !m.file.contains("/") && !m.file.contains("\\")) l.add(m);
            }
        }
        if (l.isEmpty()) {
            Mod m = new Mod();
            m.file = "Farmoria.jar";
            m.url = Config.MOD_URL;
            l.add(m);
        }
        return l;
    }

    public List<News> news() {
        List<News> l = new ArrayList<News>();
        if (json.has("news")) {
            for (JsonElement e : json.getAsJsonArray("news")) {
                JsonObject o = e.getAsJsonObject();
                News n = new News();
                n.title = Installer.str(o, "title");
                n.date = Installer.str(o, "date");
                n.text = Installer.str(o, "text");
                n.tag = Installer.str(o, "tag");
                if (n.title != null) l.add(n);
            }
        }
        return l;
    }
}
