package fr.farmoria.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Connexion Microsoft officielle pour Minecraft Java :
 * code de l'appareil (microsoft.com/link) → Xbox Live → XSTS → Minecraft.
 * Le launcher doit avoir un identifiant d'application Azure validé par Mojang (clientId dans launcher.json).
 */
public final class MicrosoftAuth {

    private static final String TENANT = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    private static final String SCOPE = "XboxLive.signin offline_access";

    private MicrosoftAuth() {
    }

    public static class AuthException extends IOException {
        public AuthException(String msg) {
            super(msg);
        }
    }

    /** Étape 1 : code à taper sur microsoft.com/link. */
    public static class DeviceCode {
        public String deviceCode;
        public String userCode;
        public String verificationUri;
        public int interval;
        public long expiresAt;
    }

    public static DeviceCode start(String clientId) throws IOException {
        Map<String, String> f = new LinkedHashMap<String, String>();
        f.put("client_id", clientId);
        f.put("scope", SCOPE);
        JsonObject j = Http.postForm(TENANT + "devicecode", f);
        if (j.has("error")) throw new AuthException(explain(j));
        DeviceCode d = new DeviceCode();
        d.deviceCode = j.get("device_code").getAsString();
        d.userCode = j.get("user_code").getAsString();
        d.verificationUri = j.has("verification_uri") ? j.get("verification_uri").getAsString() : "https://www.microsoft.com/link";
        d.interval = j.has("interval") ? j.get("interval").getAsInt() : 5;
        d.expiresAt = System.currentTimeMillis() + (j.has("expires_in") ? j.get("expires_in").getAsLong() : 900) * 1000L;
        return d;
    }

    public interface Cancel {
        boolean cancelled();
    }

    /** Étape 2 : attend que le joueur ait validé le code, puis termine la connexion. */
    public static Account poll(String clientId, DeviceCode d, Cancel cancel) throws IOException {
        int wait = Math.max(1, d.interval);
        while (System.currentTimeMillis() < d.expiresAt) {
            if (cancel.cancelled()) return null;
            sleep(wait * 1000L);
            if (cancel.cancelled()) return null;
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
            f.put("client_id", clientId);
            f.put("device_code", d.deviceCode);
            JsonObject j = Http.postForm(TENANT + "token", f);
            if (j.has("error")) {
                String err = j.get("error").getAsString();
                if (err.equals("authorization_pending")) continue;
                if (err.equals("slow_down")) {
                    wait += 5;
                    continue;
                }
                if (err.equals("expired_token")) break;
                throw new AuthException(explain(j));
            }
            return finish(j);
        }
        throw new AuthException("Le code a expiré. Recommence la connexion.");
    }

    /** Renouvelle la session avec le jeton enregistré (sans redemander le code). */
    public static Account refresh(String clientId, Account a) throws IOException {
        Map<String, String> f = new LinkedHashMap<String, String>();
        f.put("grant_type", "refresh_token");
        f.put("client_id", clientId);
        f.put("refresh_token", a.msRefresh);
        f.put("scope", SCOPE);
        JsonObject j = Http.postForm(TENANT + "token", f);
        if (j.has("error")) throw new AuthException("Session Microsoft expirée, reconnecte-toi. (" + explain(j) + ")");
        return finish(j);
    }

    private static Account finish(JsonObject token) throws IOException {
        String msAccess = token.get("access_token").getAsString();
        String msRefresh = token.has("refresh_token") ? token.get("refresh_token").getAsString() : null;

        // Xbox Live
        JsonObject props = new JsonObject();
        props.addProperty("AuthMethod", "RPS");
        props.addProperty("SiteName", "user.auth.xboxlive.com");
        props.addProperty("RpsTicket", "d=" + msAccess);
        JsonObject xblReq = new JsonObject();
        xblReq.add("Properties", props);
        xblReq.addProperty("RelyingParty", "http://auth.xboxlive.com");
        xblReq.addProperty("TokenType", "JWT");
        JsonObject xbl = Http.postJson("https://user.auth.xboxlive.com/user/authenticate", xblReq);
        String xblToken = xbl.get("Token").getAsString();
        String uhs = xbl.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();

        // XSTS
        JsonObject xp = new JsonObject();
        xp.addProperty("SandboxId", "RETAIL");
        JsonArray ut = new JsonArray();
        ut.add(new JsonPrimitive(xblToken));
        xp.add("UserTokens", ut);
        JsonObject xstsReq = new JsonObject();
        xstsReq.add("Properties", xp);
        xstsReq.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        xstsReq.addProperty("TokenType", "JWT");
        JsonObject xsts;
        try {
            xsts = Http.postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xstsReq);
        } catch (Http.HttpError e) {
            throw new AuthException(xboxError(e.body));
        }
        String xstsToken = xsts.get("Token").getAsString();

        // Minecraft
        JsonObject mcReq = new JsonObject();
        mcReq.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken);
        JsonObject mc;
        try {
            mc = Http.postJson("https://api.minecraftservices.com/authentication/login_with_xbox", mcReq);
        } catch (Http.HttpError e) {
            if (e.code == 403) {
                throw new AuthException("Ce launcher n'est pas encore autorisé par Mojang. La demande de validation est en cours.");
            }
            throw e;
        }
        String mcToken = mc.get("access_token").getAsString();
        long expires = System.currentTimeMillis() + (mc.has("expires_in") ? mc.get("expires_in").getAsLong() : 86400) * 1000L;

        JsonObject profile;
        try {
            profile = Http.getJson("https://api.minecraftservices.com/minecraft/profile",
                    Collections.singletonMap("Authorization", "Bearer " + mcToken));
        } catch (Http.HttpError e) {
            if (e.code == 404) {
                throw new AuthException("Ce compte Microsoft ne possède pas Minecraft Java Edition.");
            }
            throw e;
        }
        Account a = new Account();
        a.name = profile.get("name").getAsString();
        a.uuid = profile.get("id").getAsString();
        a.mcToken = mcToken;
        a.mcExpires = expires;
        a.msRefresh = msRefresh;
        if (profile.has("skins")) {
            for (com.google.gson.JsonElement e : profile.getAsJsonArray("skins")) {
                JsonObject s = e.getAsJsonObject();
                if (s.has("state") && "ACTIVE".equals(s.get("state").getAsString()) && s.has("url")) {
                    a.skinUrl = s.get("url").getAsString();
                }
            }
        }
        return a;
    }

    // ======================================================================
    // Connexion par navigateur : le joueur tape son e-mail sur la vraie page Microsoft.
    // Flux "authorization code" + PKCE, avec un petit serveur local qui récupère la réponse.
    // ======================================================================

    /** Ouvre une URL dans le navigateur du joueur. */
    public interface Opener {
        void open(String url);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String b64url(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Connexion par navigateur. Renvoie le compte, ou null si annulé. */
    public static Account loginViaBrowser(String clientId, Cancel cancel, Opener opener) throws IOException {
        ServerSocket server = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"));
        server.setSoTimeout(1000);
        try {
            String redirect = "http://localhost:" + server.getLocalPort();
            // PKCE
            byte[] rnd = new byte[64];
            new SecureRandom().nextBytes(rnd);
            String verifier = b64url(rnd);
            String challenge;
            try {
                challenge = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes("US-ASCII")));
            } catch (Exception e) {
                throw new AuthException("Erreur interne (PKCE).");
            }
            byte[] st = new byte[16];
            new SecureRandom().nextBytes(st);
            String state = b64url(st);
            String url = TENANT + "authorize?client_id=" + enc(clientId)
                    + "&response_type=code&redirect_uri=" + enc(redirect)
                    + "&response_mode=query&scope=" + enc(SCOPE)
                    + "&state=" + enc(state)
                    + "&code_challenge=" + enc(challenge) + "&code_challenge_method=S256"
                    + "&prompt=select_account";
            opener.open(url);
            String code = captureCode(server, state, System.currentTimeMillis() + 5 * 60 * 1000L, cancel);
            if (code == null) return null;
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("client_id", clientId);
            f.put("grant_type", "authorization_code");
            f.put("code", code);
            f.put("redirect_uri", redirect);
            f.put("code_verifier", verifier);
            f.put("scope", SCOPE);
            JsonObject j = Http.postForm(TENANT + "token", f);
            if (j.has("error")) throw new AuthException(explain(j));
            return finish(j);
        } finally {
            try {
                server.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Attend la redirection du navigateur et renvoie le "code" (ou null si annulé). Public pour les tests. */
    public static String captureCode(ServerSocket server, String state, long deadline, Cancel cancel) throws IOException {
        while (System.currentTimeMillis() < deadline) {
            if (cancel != null && cancel.cancelled()) return null;
            Socket s;
            try {
                s = server.accept();
            } catch (SocketTimeoutException e) {
                continue;
            }
            try {
                String line = readRequestLine(s.getInputStream());
                Map<String, String> q = parseQuery(line);
                if (q.containsKey("error")) {
                    respond(s, page("Connexion annulée", "Tu peux fermer cette page et réessayer dans le launcher."));
                    String d = q.get("error_description");
                    throw new AuthException(d != null ? d.split("\\r?\\n")[0] : q.get("error"));
                }
                String code = q.get("code");
                if (code == null || (state != null && !state.equals(q.get("state")))) {
                    respond(s, page("Patiente…", "Reviens sur la page de connexion Microsoft."));
                    continue;   // favicon, requête parasite, etc.
                }
                respond(s, page("Connexion réussie", "C'est bon ! Reviens au launcher Farmoria, tu es connecté."));
                return code;
            } finally {
                try {
                    s.close();
                } catch (IOException ignored) {
                }
            }
        }
        throw new AuthException("Temps écoulé. Réessaie la connexion.");
    }

    private static String readRequestLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\r') continue;
            if (c == '\n') break;
            sb.append((char) c);
            if (sb.length() > 8192) break;
        }
        return sb.toString();
    }

    private static Map<String, String> parseQuery(String requestLine) {
        Map<String, String> m = new HashMap<String, String>();
        int sp = requestLine.indexOf(' ');
        int sp2 = sp < 0 ? -1 : requestLine.indexOf(' ', sp + 1);
        String path = (sp >= 0 && sp2 > sp) ? requestLine.substring(sp + 1, sp2) : requestLine;
        int q = path.indexOf('?');
        if (q < 0) return m;
        for (String kv : path.substring(q + 1).split("&")) {
            int eq = kv.indexOf('=');
            if (eq < 0) continue;
            try {
                m.put(URLDecoder.decode(kv.substring(0, eq), "UTF-8"), URLDecoder.decode(kv.substring(eq + 1), "UTF-8"));
            } catch (Exception ignored) {
            }
        }
        return m;
    }

    private static void respond(Socket s, String html) throws IOException {
        byte[] body = html.getBytes("UTF-8");
        OutputStream o = s.getOutputStream();
        o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                + body.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
        o.write(body);
        o.flush();
    }

    private static String page(String title, String text) {
        return "<!doctype html><html lang=fr><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>Farmoria</title></head>"
                + "<body style='margin:0;font-family:Segoe UI,Arial,sans-serif;background:#1c1710;color:#f3ead8;"
                + "display:flex;min-height:100vh;align-items:center;justify-content:center;text-align:center'>"
                + "<div style='padding:40px'><div style='font-size:34px;font-weight:800;color:#e8b440'>&#127807; Farmoria</div>"
                + "<h1 style='font-size:22px;margin:22px 0 10px'>" + title + "</h1>"
                + "<p style='color:#c9bca3;font-size:15px'>" + text + "</p></div></body></html>";
    }

    private static String xboxError(String body) {
        if (body == null) return "Erreur Xbox Live";
        if (body.contains("2148916233")) return "Ce compte n'a pas de profil Xbox. Connecte-toi une fois sur xbox.com pour le créer, puis réessaie.";
        if (body.contains("2148916235")) return "Xbox Live n'est pas disponible dans ton pays.";
        if (body.contains("2148916236") || body.contains("2148916237")) return "Ce compte doit être vérifié comme adulte sur xbox.com.";
        if (body.contains("2148916238")) return "Compte enfant : un adulte doit l'ajouter à une famille Microsoft pour qu'il puisse jouer.";
        return "Erreur Xbox Live : " + body;
    }

    private static String explain(JsonObject j) {
        String d = j.has("error_description") ? j.get("error_description").getAsString() : j.get("error").getAsString();
        if (d.contains("AADSTS700016") || d.contains("unauthorized_client")) {
            return "Identifiant d'application Microsoft invalide (vérifie le clientId dans launcher.json).";
        }
        if (d.contains("AADSTS7000218") || d.contains("client_assertion")) {
            return "Dans Azure, active « Autoriser les flux clients publics » pour l'application.";
        }
        int cut = d.indexOf("\r\n");
        return cut > 0 ? d.substring(0, cut) : d;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
