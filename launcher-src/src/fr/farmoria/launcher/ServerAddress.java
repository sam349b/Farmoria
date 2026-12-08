package fr.farmoria.launcher;

import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.InitialDirContext;
import java.util.Hashtable;

/**
 * Transforme une adresse de serveur Minecraft (ex. farmoria.mine.fun) en hôte + port réels.
 * Minecraft lancé avec --server ne lit pas les enregistrements DNS « SRV » : on le fait ici, comme le menu Multijoueur.
 */
public final class ServerAddress {

    public final String host;
    public final int port;

    private ServerAddress(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public static ServerAddress resolve(String address) {
        String a = address.trim();
        int colon = a.lastIndexOf(':');
        if (colon > 0 && a.indexOf(':') == colon) {
            try {
                return new ServerAddress(a.substring(0, colon), Integer.parseInt(a.substring(colon + 1)));
            } catch (NumberFormatException ignored) {
            }
        }
        try {
            Hashtable<String, String> env = new Hashtable<String, String>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            env.put("java.naming.provider.url", "dns:");
            env.put("com.sun.jndi.dns.timeout.retries", "1");
            Attributes at = new InitialDirContext(env).getAttributes("_minecraft._tcp." + a, new String[]{"SRV"});
            Attribute srv = at.get("srv");
            if (srv != null && srv.size() > 0) {
                String[] p = srv.get(0).toString().split(" ");   // priorité poids port cible
                String host = p[3].endsWith(".") ? p[3].substring(0, p[3].length() - 1) : p[3];
                return new ServerAddress(host, Integer.parseInt(p[2]));
            }
        } catch (Exception ignored) {
        }
        // DNS bloqué ou indisponible : même recherche par HTTPS (Google puis Cloudflare)
        String[] doh = {"https://dns.google/resolve?type=SRV&name=", "https://cloudflare-dns.com/dns-query?type=SRV&name="};
        for (String url : doh) {
            try {
                String body = Http.get(url + "_minecraft._tcp." + a, java.util.Collections.singletonMap("accept", "application/dns-json"));
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"data\"\\s*:\\s*\"\\d+ \\d+ (\\d+) ([^\"]+?)\\.?\"").matcher(body);
                if (m.find()) return new ServerAddress(m.group(2), Integer.parseInt(m.group(1)));
                if (body.contains("\"Status\":0")) break;   // réponse valide mais pas d'enregistrement SRV
            } catch (Exception ignored) {
            }
        }
        return new ServerAddress(a, 25565);
    }

    @Override
    public String toString() {
        return host + ":" + port;
    }
}
