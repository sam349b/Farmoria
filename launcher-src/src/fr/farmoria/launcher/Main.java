package fr.farmoria.launcher;

import fr.farmoria.launcher.ui.LauncherFrame;
import fr.farmoria.launcher.ui.Theme;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;

/** Point d'entrée du launcher Farmoria. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        // même taille avec tous les Java : les récents suivent sinon l'agrandissement de Windows (125 %, 150 %...)
        System.setProperty("sun.java2d.uiScale.enabled", "false");
        System.setProperty("sun.java2d.uiScale", "1");
        final File dir = Config.gameDir();
        dir.mkdirs();
        // journal du launcher (utile en cas de souci)
        try {
            File log = new File(dir, "logs/launcher.log");
            log.getParentFile().mkdirs();
            final PrintStream ps = new PrintStream(new FileOutputStream(log), true, "UTF-8");
            System.setErr(ps);
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread t, Throwable e) {
                    e.printStackTrace(ps);
                }
            });
        } catch (Exception ignored) {
        }
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        Theme.init();
        // garde l'icône du raccourci à jour (app/farmoria.ico)
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File ico = new File(dir, "app/farmoria.ico");
                    if (ico.getParentFile().isDirectory()) {
                        File tmp = new File(dir, "app/farmoria.ico.new");
                        Http.download(Config.REPO_RAW + "launcher/farmoria.ico?t=" + System.currentTimeMillis(), tmp, null, null);
                        if (!ico.isFile() || !Http.sha1(ico).equals(Http.sha1(tmp))) {
                            ico.delete();
                            tmp.renameTo(ico);
                            // Windows garde les icônes en cache : on lui demande de les recharger
                            if (Config.osName().equals("windows")) {
                                try {
                                    new ProcessBuilder("ie4uinit.exe", "-show").start();
                                } catch (Exception ignored) {
                                }
                            }
                        } else {
                            tmp.delete();
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }, "farmoria-icone").start();
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                try {
                    LauncherFrame f = new LauncherFrame(dir);
                    f.setVisible(true);
                } catch (Throwable t) {
                    t.printStackTrace();
                    JOptionPane.showMessageDialog(null, "Le launcher Farmoria n'a pas pu démarrer :\n" + t,
                            "Farmoria", JOptionPane.ERROR_MESSAGE);
                    System.exit(1);
                }
            }
        });
    }
}
