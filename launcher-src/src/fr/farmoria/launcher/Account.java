package fr.farmoria.launcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Un compte Minecraft connecté via Microsoft. */
public class Account {

    public String name;
    public String uuid;
    public String mcToken;
    public long mcExpires;
    public String msRefresh;
    public String skinUrl;
    public boolean offline;   // compte hors-ligne (pseudo seul, sans compte Microsoft)

    public boolean expired() {
        if (offline) return false;          // un compte offline ne se périme jamais
        return mcToken == null || System.currentTimeMillis() > mcExpires - 5 * 60 * 1000L;
    }

    /** Crée un compte hors-ligne à partir d'un simple pseudo (UUID hors-ligne déterministe, comme un serveur offline-mode). */
    public static Account makeOffline(String pseudo) {
        Account a = new Account();
        a.name = pseudo;
        a.offline = true;
        a.mcToken = "0";                    // jeton factice : accepté par un serveur offline-mode
        a.mcExpires = Long.MAX_VALUE;
        a.msRefresh = null;
        a.skinUrl = null;
        java.util.UUID u = java.util.UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + pseudo).getBytes(java.nio.charset.Charset.forName("UTF-8")));
        a.uuid = u.toString();
        return a;
    }

    /** Liste des comptes enregistrés (launcher/comptes.json), le premier est le compte actif. */
    public static class Store {
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        private static final Charset UTF8 = Charset.forName("UTF-8");
        private final File file;
        public List<Account> accounts = new ArrayList<Account>();

        public Store(File dir) {
            this.file = new File(dir, "launcher/comptes.json");
            try {
                if (file.isFile()) {
                    List<Account> l = GSON.fromJson(new String(Files.readAllBytes(file.toPath()), UTF8),
                            new TypeToken<List<Account>>() {
                            }.getType());
                    if (l != null) accounts = l;
                }
            } catch (Exception ignored) {
            }
        }

        public Account active() {
            return accounts.isEmpty() ? null : accounts.get(0);
        }

        public void put(Account a) {
            for (int i = 0; i < accounts.size(); i++) {
                if (accounts.get(i).uuid.equals(a.uuid)) {
                    accounts.remove(i);
                    break;
                }
            }
            accounts.add(0, a);
            save();
        }

        public void remove(Account a) {
            accounts.remove(a);
            save();
        }

        public void select(Account a) {
            accounts.remove(a);
            accounts.add(0, a);
            save();
        }

        public void save() {
            try {
                file.getParentFile().mkdirs();
                Files.write(file.toPath(), GSON.toJson(accounts).getBytes(UTF8));
            } catch (IOException ignored) {
            }
        }
    }
}
