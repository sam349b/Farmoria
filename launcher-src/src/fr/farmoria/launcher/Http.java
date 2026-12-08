package fr.farmoria.launcher;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.Map;

/** Petites aides HTTP sans dépendance (Java 8). */
public final class Http {

    public static final String UA = "FarmoriaLauncher/" + Config.LAUNCHER_VERSION;

    private Http() {
    }

    public static class HttpError extends IOException {
        public final int code;
        public final String body;

        HttpError(int code, String body, String url) {
            super("HTTP " + code + " sur " + url);
            this.code = code;
            this.body = body;
        }
    }

    private static HttpURLConnection open(String url, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        return c;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private static String finish(HttpURLConnection c, String url) throws IOException {
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = in == null ? "" : new String(readAll(in), "UTF-8");
        if (code >= 400) throw new HttpError(code, body, url);
        return body;
    }

    public static String get(String url, Map<String, String> headers) throws IOException {
        HttpURLConnection c = open(url, "GET");
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
        return finish(c, url);
    }

    public static String get(String url) throws IOException {
        return get(url, null);
    }

    public static JsonObject getJson(String url) throws IOException {
        return new JsonParser().parse(get(url)).getAsJsonObject();
    }

    public static JsonObject getJson(String url, Map<String, String> headers) throws IOException {
        return new JsonParser().parse(get(url, headers)).getAsJsonObject();
    }

    public static JsonObject postJson(String url, JsonElement body) throws IOException {
        HttpURLConnection c = open(url, "POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json");
        OutputStream o = c.getOutputStream();
        o.write(body.toString().getBytes("UTF-8"));
        o.close();
        return new JsonParser().parse(finish(c, url)).getAsJsonObject();
    }

    public static JsonObject postForm(String url, Map<String, String> form) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : form.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=').append(URLEncoder.encode(e.getValue(), "UTF-8"));
        }
        HttpURLConnection c = open(url, "POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.setRequestProperty("Accept", "application/json");
        OutputStream o = c.getOutputStream();
        o.write(sb.toString().getBytes("UTF-8"));
        o.close();
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = in == null ? "{}" : new String(readAll(in), "UTF-8");
        JsonObject j;
        try {
            j = new JsonParser().parse(body).getAsJsonObject();
        } catch (Exception ex) {
            throw new HttpError(code, body, url);
        }
        if (code >= 400 && !j.has("error")) throw new HttpError(code, body, url);
        return j;
    }

    public interface Progress {
        void bytes(long n);
    }

    /** Télécharge vers un fichier (via .part), vérifie le sha1 s'il est donné, et réessaie 3 fois. */
    public static void download(String url, File dest, String sha1, Progress p) throws IOException {
        download(url, dest, sha1, p, null);
    }

    /** Comme download, avec des en-tetes HTTP en plus (ex. Referer pour OptiFine). */
    public static void download(String url, File dest, String sha1, Progress p, Map<String, String> headers) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            File part = new File(dest.getPath() + ".part");
            long counted = 0;
            try {
                dest.getParentFile().mkdirs();
                HttpURLConnection c = open(url, "GET");
                c.setReadTimeout(60000);
                if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
                int code = c.getResponseCode();
                if (code >= 400) {
                    c.disconnect();
                    throw new HttpError(code, "", url);
                }
                InputStream in = c.getInputStream();
                OutputStream out = new FileOutputStream(part);
                byte[] b = new byte[32768];
                int n;
                try {
                    while ((n = in.read(b)) > 0) {
                        out.write(b, 0, n);
                        counted += n;
                        if (p != null) p.bytes(n);
                    }
                } finally {
                    out.close();
                    in.close();
                }
                if (sha1 != null && !sha1.equalsIgnoreCase(sha1(part))) {
                    throw new IOException("Fichier corrompu : " + dest.getName());
                }
                if (dest.exists() && !dest.delete()) {
                    throw new IOException("Impossible de remplacer " + dest + " (fichier utilisé ?)");
                }
                if (!part.renameTo(dest)) throw new IOException("Impossible d'écrire " + dest);
                return;
            } catch (HttpError e) {
                part.delete();
                if (e.code == 404) throw e;
                last = e;
            } catch (IOException e) {
                part.delete();
                if (p != null && counted > 0) p.bytes(-counted);
                last = e;
            }
            try {
                Thread.sleep(800L * (attempt + 1));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw last != null ? last : new IOException("Échec du téléchargement : " + url);
    }

    public static String sha1(File f) throws IOException {
        return hash(f, "SHA-1");
    }

    public static String hash(File f, String algo) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance(algo);
            InputStream in = new FileInputStream(f);
            byte[] b = new byte[65536];
            int n;
            try {
                while ((n = in.read(b)) > 0) md.update(b, 0, n);
            } finally {
                in.close();
            }
            StringBuilder sb = new StringBuilder();
            for (byte x : md.digest()) sb.append(String.format("%02x", x & 0xFF));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}
