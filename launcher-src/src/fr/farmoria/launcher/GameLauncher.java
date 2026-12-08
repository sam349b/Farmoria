package fr.farmoria.launcher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Construit la commande Java et démarre Minecraft avec Forge. */
public final class GameLauncher {

    public interface Output {
        void line(String s);

        void exited(int code);
    }

    private GameLauncher() {
    }

    public static Process launch(File dir, Installer.Result r, Settings s, String name, String uuid, String token,
                                 final Output out) throws IOException {
        return launch(dir, r, s, name, uuid, token, null, out);
    }

    /** server : adresse à rejoindre directement (null = menu principal). */
    public static Process launch(File dir, Installer.Result r, Settings s, String name, String uuid, String token,
                                 ServerAddress server, final Output out) throws IOException {
        List<String> cmd = new ArrayList<String>();
        cmd.add(r.java.getAbsolutePath());
        cmd.add("-Xmx" + s.ramMo + "M");
        cmd.add("-Xms" + Math.min(1024, s.ramMo) + "M");
        cmd.add("-XX:+UseG1GC");
        cmd.add("-XX:MaxGCPauseMillis=50");
        cmd.add("-Djava.library.path=" + r.nativesDir.getAbsolutePath());
        cmd.add("-Dorg.lwjgl.librarypath=" + r.nativesDir.getAbsolutePath());
        cmd.add("-Dfml.ignoreInvalidMinecraftCertificates=true");
        cmd.add("-Dfml.ignorePatchDiscrepancies=true");
        cmd.add("-Dminecraft.launcher.brand=farmoria");
        cmd.add("-Dminecraft.launcher.version=" + Config.LAUNCHER_VERSION);
        if (Config.osName().equals("windows")) {
            cmd.add("-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump");
        }
        if (Config.osName().equals("osx")) {
            cmd.add("-XstartOnFirstThread");
        }
        if (r.logConfigArg != null) cmd.add(r.logConfigArg);
        for (String a : s.javaArgs.trim().split("\\s+")) if (!a.isEmpty()) cmd.add(a);
        StringBuilder cp = new StringBuilder();
        for (File f : r.classpath) {
            if (cp.length() > 0) cp.append(File.pathSeparatorChar);
            cp.append(f.getAbsolutePath());
        }
        cmd.add("-cp");
        cmd.add(cp.toString());
        cmd.add(r.mainClass);

        String[] args = r.minecraftArguments.split(" ");
        for (String a : args) {
            cmd.add(a.replace("${auth_player_name}", name)
                    .replace("${version_name}", Config.MC_VERSION)
                    .replace("${game_directory}", dir.getAbsolutePath())
                    .replace("${assets_root}", new File(dir, "assets").getAbsolutePath())
                    .replace("${assets_index_name}", r.assetIndex)
                    .replace("${auth_uuid}", uuid)
                    .replace("${auth_access_token}", token)
                    .replace("${user_properties}", "{}")
                    .replace("${user_type}", "mojang"));
        }
        if (server != null) {
            cmd.add("--server");
            cmd.add(server.host);
            cmd.add("--port");
            cmd.add(String.valueOf(server.port));
        }
        if (s.fullscreen) {
            cmd.add("--fullscreen");
        } else {
            cmd.add("--width");
            cmd.add(String.valueOf(s.width));
            cmd.add("--height");
            cmd.add(String.valueOf(s.height));
        }

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(dir);
        pb.redirectErrorStream(true);
        final Process p = pb.start();

        File logs = new File(dir, "logs");
        logs.mkdirs();
        final File log = new File(logs, "launcher-dernier-lancement.log");
        final String hide = token;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                PrintWriter w = null;
                try {
                    w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(log), "UTF-8"));
                    w.println("Farmoria Launcher " + Config.LAUNCHER_VERSION + " - " + new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date()));
                    BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
                    String l;
                    while ((l = br.readLine()) != null) {
                        if (hide.length() > 8) l = l.replace(hide, "<jeton masqué>");
                        w.println(l);
                        w.flush();
                        out.line(l);
                    }
                    out.exited(p.waitFor());
                } catch (Exception e) {
                    out.line("Erreur de lecture du jeu : " + e);
                } finally {
                    if (w != null) w.close();
                }
            }
        }, "farmoria-game-output");
        t.setDaemon(true);
        t.start();
        return p;
    }
}
