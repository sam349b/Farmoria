package fr.farmoria.launcher.ui;

import fr.farmoria.launcher.Config;
import fr.farmoria.launcher.Settings;

import javax.swing.JComponent;
import javax.swing.JTextField;
import java.awt.Graphics;
import java.awt.Graphics2D;

/** Réglages : mémoire, comportement, résolution, options avancées. */
class SettingsOverlay extends Overlay {

    private final LauncherFrame f;
    private final Widgets.RamSlider ram;
    private final Widgets.Toggle close, full, console;
    private Widgets.Toggle joinToggle;
    private final JTextField width, height, args;

    SettingsOverlay(LauncherFrame frame) {
        super("Réglages", 560, 684);
        this.f = frame;
        final Settings s = frame.settings;
        long total = Settings.totalMemoryMo();
        int max = (int) Math.max(2048, Math.min(16384, total - 1536));
        max = max / 512 * 512;

        Labels labels = new Labels();
        labels.setBounds(28, 60, cw - 56, 604);
        card.add(labels);

        ram = new Widgets.RamSlider(1024, max, s.ramMo);
        ram.setBounds(24, 114, cw - 48, 50);
        ram.onChange(new Widgets.Changed() {
            @Override
            public void changed() {
                s.ramMo = ram.value();
                card.repaint();
                f.repaint();
            }
        });
        card.add(ram);

        close = new Widgets.Toggle("Cacher le launcher pendant le jeu", "Il revient tout seul si le jeu plante.", s.closeOnLaunch);
        close.setBounds(28, 238, cw - 56, 42);
        close.onChange(new Widgets.Changed() {
            @Override
            public void changed() {
                s.closeOnLaunch = close.isOn();
            }
        });
        card.add(close);

        console = new Widgets.Toggle("Ouvrir la console au lancement", "Pratique pour voir ce qui se passe au démarrage.", s.showConsole);
        console.setBounds(28, 290, cw - 56, 42);
        console.onChange(new Widgets.Changed() {
            @Override
            public void changed() {
                s.showConsole = console.isOn();
            }
        });
        card.add(console);

        final Widgets.Toggle join = new Widgets.Toggle("Rejoindre le serveur Farmoria au lancement",
                "Sinon, le jeu s'ouvre sur le menu (pour jouer en solo).", s.joinServer);
        join.setBounds(28, 186, cw - 56, 42);
        card.add(join);
        join.onChange(new Widgets.Changed() {
            @Override
            public void changed() {
                s.joinServer = join.isOn();
                f.repaint();
            }
        });
        joinToggle = join;
        final Widgets.Toggle opti = new Widgets.Toggle("OptiFine (plus de FPS, zoom avec C)", optiHint(), s.useOptifine);
        opti.setBounds(28, 342, cw - 56, 42);
        card.add(opti);
        opti.onChange(new Widgets.Changed() {
            @Override
            public void changed() {
                s.useOptifine = opti.isOn();
                if (s.useOptifine && fr.farmoria.launcher.OptiFine.stored(f.dir) == null
                        && fr.farmoria.launcher.OptiFine.importDownloaded(f.dir) == null) {
                    autoThenPage(opti);
                }
                opti.setHint(optiHint());
            }
        });
        full = new Widgets.Toggle("Plein écran", null, s.fullscreen);
        full.setBounds(28, 394, cw - 56, 32);
        full.onChange(new Widgets.Changed() {
            @Override
            public void changed() {
                s.fullscreen = full.isOn();
            }
        });
        card.add(full);

        width = Widgets.field(String.valueOf(s.width));
        height = Widgets.field(String.valueOf(s.height));
        width.setBounds(28 + 210, 442, 80, 32);
        height.setBounds(28 + 314, 442, 80, 32);
        card.add(width);
        card.add(height);

        args = Widgets.field(s.javaArgs);
        args.setBounds(28, 514, cw - 56, 34);
        card.add(args);

        Btn folder = new Btn("Ouvrir le dossier du jeu", Btn.Style.GHOST, new Runnable() {
            @Override
            public void run() {
                LauncherFrame.openFolder(f.dir);
            }
        });
        folder.setBounds(28, 568, 240, 40);
        card.add(folder);
        Btn repair = new Btn("Réparer l'installation", Btn.Style.GHOST, new Runnable() {
            @Override
            public void run() {
                f.requestRepair();
                close();
            }
        });
        repair.setBounds(cw - 28 - 240, 568, 240, 40);
        card.add(repair);

        Btn ok = new Btn("Enregistrer", Btn.Style.PRIMARY, new Runnable() {
            @Override
            public void run() {
                close();
            }
        });
        ok.setBounds(cw - 28 - 160, 624, 160, 42);
        card.add(ok);

        onClosed(new Runnable() {
            @Override
            public void run() {
                save();
            }
        });
    }

    private String optiHint() {
        java.io.File o = fr.farmoria.launcher.OptiFine.stored(f.dir);
        if (o != null) return "Installé : " + fr.farmoria.launcher.OptiFine.label(o) + ".";
        if (downloading) return "Téléchargement d'OptiFine depuis le site officiel…";
        if (watching) return "Clique « Download » sur le site, je le récupère tout seul…";
        return "OptiFine sera téléchargé automatiquement au lancement.";
    }

    private volatile boolean watching;
    private volatile boolean downloading;

    /** Essaie de télécharger OptiFine tout seul ; si ça échoue, ouvre la page officielle. */
    private void autoThenPage(final Widgets.Toggle opti) {
        if (downloading) return;
        downloading = true;
        opti.setHint(optiHint());
        Thread th = new Thread(new Runnable() {
            @Override
            public void run() {
                final java.io.File got = fr.farmoria.launcher.OptiFine.autoDownload(f.dir);
                downloading = false;
                javax.swing.SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        if (got == null) {
                            LauncherFrame.open(fr.farmoria.launcher.OptiFine.PAGE);
                            watchDownload(opti);
                        } else {
                            opti.setHint(optiHint());
                        }
                    }
                });
            }
        }, "optifine-auto");
        th.setDaemon(true);
        th.start();
    }

    /** Attend que le joueur ait téléchargé OptiFine (10 minutes max), puis le range. */
    private void watchDownload(final Widgets.Toggle opti) {
        if (watching) return;
        watching = true;
        Thread th = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    for (int i = 0; i < 300; i++) {
                        Thread.sleep(2000);
                        if (fr.farmoria.launcher.OptiFine.importDownloaded(f.dir) != null) break;
                    }
                } catch (InterruptedException ignored) {
                }
                watching = false;
                javax.swing.SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        opti.setHint(optiHint());
                    }
                });
            }
        }, "optifine-watch");
        th.setDaemon(true);
        th.start();
    }

    private void save() {
        Settings s = f.settings;
        try {
            s.width = Math.max(640, Math.min(7680, Integer.parseInt(width.getText().trim())));
            s.height = Math.max(480, Math.min(4320, Integer.parseInt(height.getText().trim())));
        } catch (NumberFormatException ignored) {
        }
        s.javaArgs = args.getText().trim();
        s.save();
        f.repaint();
    }

    private class Labels extends JComponent {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            Settings s = f.settings;
            g.setFont(Theme.medium(13.5f));
            Theme.text(g, "Mémoire allouée au jeu", 0, 26, Theme.TEXT);
            String v = (s.ramMo % 1024 == 0 ? String.valueOf(s.ramMo / 1024) : String.format("%.1f", s.ramMo / 1024.0)) + " Go";
            g.setFont(Theme.bold(15f));
            g.setColor(Theme.GOLD);
            g.drawString(v, getWidth() - g.getFontMetrics().stringWidth(v), 26);
            g.setFont(Theme.regular(11.5f));
            g.setColor(Theme.TEXT_FAINT);
            g.drawString("3 à 4 Go conseillés. Ton PC a " + Math.round(Settings.totalMemoryMo() / 1024.0) + " Go.", 0, 46);
            g.setFont(Theme.medium(13.5f));
            Theme.text(g, "Taille de la fenêtre", 0, 403, Theme.TEXT);
            g.setColor(Theme.TEXT_DIM);
            g.drawString("×", 296, 403);
            g.setFont(Theme.medium(13.5f));
            Theme.text(g, "Arguments Java (avancé)", 0, 444, Theme.TEXT);
            g.setFont(Theme.regular(11.5f));
            g.setColor(Theme.TEXT_FAINT);
            String foot = "Launcher " + Config.LAUNCHER_VERSION + " · Minecraft " + Config.MC_VERSION + " · Forge 11.15.1.2318";
            g.drawString(foot, 0, 590);
            g.dispose();
        }
    }
}
