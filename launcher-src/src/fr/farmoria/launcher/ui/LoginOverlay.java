package fr.farmoria.launcher.ui;

import fr.farmoria.launcher.Account;
import fr.farmoria.launcher.MicrosoftAuth;
import fr.farmoria.launcher.RemoteConfig;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;

/**
 * Connexion Microsoft. Par défaut, une vraie page de connexion s'ouvre dans le navigateur et le joueur
 * tape son adresse e-mail directement. En repli (ou s'il préfère), un code à coller sur microsoft.com/link.
 */
class LoginOverlay extends Overlay {

    private final LauncherFrame f;
    private volatile boolean cancelled;
    private volatile int gen;
    private final Body body = new Body();
    private final Btn main;
    private final Btn alt;
    private final Btn alt2;
    private final Widgets.Spinner spinner = new Widgets.Spinner();

    private boolean browserMode = false;  // false = code (microsoft.com/link) par défaut, true = page e-mail
    private String authUrl;               // pour « Rouvrir la page »
    private String code, uri, message, error;
    private boolean done;

    LoginOverlay(LauncherFrame frame) {
        super("Connexion", 500, 444);
        this.f = frame;
        setCloseOnScrim(false);
        body.setBounds(28, 60, cw - 56, 228);
        card.add(body);
        main = new Btn("", Btn.Style.PRIMARY, null);
        main.setBounds(28, 312, cw - 56, 46);
        card.add(main);
        alt = new Btn("", Btn.Style.LINK, new Runnable() {
            @Override
            public void run() {
                browserMode = !browserMode;
                start();
            }
        });
        alt.setBounds(28, 358, cw - 56, 24);
        card.add(alt);
        alt2 = new Btn("Jouer sans compte (pseudo offline)", Btn.Style.LINK, new Runnable() {
            @Override
            public void run() {
                playOffline();
            }
        });
        alt2.setBounds(28, 388, cw - 56, 26);
        card.add(alt2);
        onClosed(new Runnable() {
            @Override
            public void run() {
                cancelled = true;
                gen++;
            }
        });
        start();
    }

    private boolean stale(int myGen) {
        return cancelled || myGen != gen;
    }

    private void start() {
        final int myGen = ++gen;
        error = null;
        code = null;
        done = false;
        authUrl = null;
        card.add(spinner);
        main.setVisible(false);
        alt.setVisible(false);
        final RemoteConfig rc = f.remote;
        final String cid = rc != null ? rc.clientId() : null;
        if (cid == null) {
            card.remove(spinner);
            message = null;
            error = "La connexion Microsoft sera active dès que Mojang aura validé le launcher Farmoria.\n\n"
                    + "En attendant, joue avec l'instance Prism (mise à jour automatique elle aussi).";
            main.setText("Compris");
            main.setAction(new Runnable() {
                @Override
                public void run() {
                    close();
                }
            });
            main.setVisible(true);
            body.repaint();
            return;
        }
        if (browserMode) {
            startBrowser(cid, myGen);
        } else {
            startDevice(cid, myGen);
        }
    }

    // ------------------------------------------------------------------ page e-mail (navigateur)
    private void startBrowser(final String cid, final int myGen) {
        message = "Ouverture de la page de connexion…";
        spinner.setBounds((cw - 34) / 2, 150, 34, 34);
        body.repaint();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final Account a = MicrosoftAuth.loginViaBrowser(cid, new MicrosoftAuth.Cancel() {
                        @Override
                        public boolean cancelled() {
                            return stale(myGen);
                        }
                    }, new MicrosoftAuth.Opener() {
                        @Override
                        public void open(final String url) {
                            authUrl = url;
                            SwingUtilities.invokeLater(new Runnable() {
                                @Override
                                public void run() {
                                    if (stale(myGen)) return;
                                    message = "Connecte-toi dans ton navigateur";
                                    spinner.setBounds(28, 250, 20, 20);
                                    main.setText("Rouvrir la page de connexion");
                                    main.setAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (authUrl != null) LauncherFrame.open(authUrl);
                                        }
                                    });
                                    main.setVisible(true);
                                    alt.setText("Utiliser un code à la place");
                                    alt.setVisible(true);
                                    body.repaint();
                                }
                            });
                            LauncherFrame.open(url);
                        }
                    });
                    if (a == null || stale(myGen)) return;
                    success(a, myGen);
                } catch (final Exception e) {
                    fail(e, myGen);
                }
            }
        }, "farmoria-login-web").start();
    }

    // ------------------------------------------------------------------ code (microsoft.com/link)
    private void startDevice(final String cid, final int myGen) {
        message = "Préparation du code…";
        spinner.setBounds((cw - 34) / 2, 150, 34, 34);
        body.repaint();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final MicrosoftAuth.DeviceCode d = MicrosoftAuth.start(cid);
                    if (stale(myGen)) return;
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            if (stale(myGen)) return;
                            code = d.userCode;
                            uri = d.verificationUri;
                            message = "En attente de ta connexion…";
                            spinner.setBounds(28, 250, 20, 20);
                            main.setText("Copier le code et ouvrir la page");
                            main.setAction(new Runnable() {
                                @Override
                                public void run() {
                                    copyAndOpen();
                                }
                            });
                            main.setVisible(true);
                            alt.setText("Connexion par e-mail (sans code)");
                            alt.setVisible(true);
                            body.repaint();
                            copyAndOpen();
                        }
                    });
                    final Account a = MicrosoftAuth.poll(cid, d, new MicrosoftAuth.Cancel() {
                        @Override
                        public boolean cancelled() {
                            return stale(myGen);
                        }
                    });
                    if (a == null || stale(myGen)) return;
                    success(a, myGen);
                } catch (final Exception e) {
                    fail(e, myGen);
                }
            }
        }, "farmoria-login-code").start();
    }

    private void success(final Account a, final int myGen) {
        f.accounts.put(a);
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                if (stale(myGen)) return;
                done = true;
                card.remove(spinner);
                code = null;
                message = "Bienvenue " + a.name + " !";
                main.setText("Continuer");
                main.setAction(new Runnable() {
                    @Override
                    public void run() {
                        close();
                    }
                });
                main.setVisible(true);
                alt.setVisible(false);
                body.repaint();
                f.accountChanged();
            }
        });
    }

    private void fail(final Exception e, final int myGen) {
        if (stale(myGen)) return;
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                if (stale(myGen)) return;
                card.remove(spinner);
                code = null;
                message = null;
                error = LauncherFrame.message(e);
                main.setText("Réessayer");
                main.setAction(new Runnable() {
                    @Override
                    public void run() {
                        start();
                    }
                });
                main.setVisible(true);
                alt.setText(browserMode ? "Utiliser un code à la place" : "Connexion par e-mail (sans code)");
                alt.setVisible(true);
                body.repaint();
                card.repaint();
            }
        });
    }

    private void copyAndOpen() {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(code), null);
        } catch (Exception ignored) {
        }
        LauncherFrame.open(uri);
    }

    /** Connexion hors-ligne : juste un pseudo, sans compte Microsoft (pour un serveur offline-mode comme Farmoria). */
    private void playOffline() {
        String pseudo = JOptionPane.showInputDialog(card,
                "Choisis ton pseudo (3 à 16 caractères : lettres, chiffres, _) :",
                "Jouer sans compte", JOptionPane.PLAIN_MESSAGE);
        if (pseudo == null) return;
        pseudo = pseudo.trim();
        if (!pseudo.matches("[A-Za-z0-9_]{3,16}")) {
            JOptionPane.showMessageDialog(card,
                    "Pseudo invalide. Utilise 3 à 16 caractères : lettres, chiffres ou _.",
                    "Pseudo invalide", JOptionPane.WARNING_MESSAGE);
            return;
        }
        cancelled = true;
        gen++;                 // stoppe un éventuel login Microsoft en cours
        Account a = Account.makeOffline(pseudo);
        f.accounts.put(a);
        f.accountChanged();
        close();
    }

    private class Body extends JComponent {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            int w = getWidth();
            if (error != null) {
                boolean pending = error.startsWith("La connexion Microsoft sera");
                int y = 30;
                if (pending) {
                    int s = 22, cx = w / 2 - s - 2, top = 14;
                    g.setColor(new Color(0xF25022)); g.fillRect(cx, top, s, s);
                    g.setColor(new Color(0x7FBA00)); g.fillRect(cx + s + 4, top, s, s);
                    g.setColor(new Color(0x00A4EF)); g.fillRect(cx, top + s + 4, s, s);
                    g.setColor(new Color(0xFFB900)); g.fillRect(cx + s + 4, top + s + 4, s, s);
                    g.setFont(Theme.semibold(17f));
                    String t = "Bientôt disponible";
                    Theme.text(g, t, (w - g.getFontMetrics().stringWidth(t)) / 2, 100, Theme.TEXT);
                    y = 134;
                }
                g.setFont(Theme.regular(14f));
                g.setColor(pending ? Theme.TEXT_DIM : Theme.RED);
                for (String l : Theme.wrap(error, g.getFontMetrics(), w)) {
                    g.drawString(l, pending ? (w - g.getFontMetrics().stringWidth(l)) / 2 : 0, y);
                    y += 22;
                }
            } else if (code != null) {
                g.setFont(Theme.regular(14f));
                g.setColor(Theme.TEXT_DIM);
                g.drawString("1. La page microsoft.com/link s'ouvre dans ton navigateur.", 0, 22);
                g.drawString("2. Colle ce code, puis connecte-toi avec ton e-mail :", 0, 46);
                g.setColor(new Color(0, 0, 0, 110));
                g.fillRoundRect(0, 70, w, 92, 16, 16);
                g.setColor(Theme.alpha(Theme.GOLD, 0.55));
                g.drawRoundRect(0, 70, w - 1, 91, 16, 16);
                g.setFont(Theme.black(40f));
                FontMetrics fm = g.getFontMetrics();
                int spacing = 10, tw = 0;
                for (char c : code.toCharArray()) tw += fm.charWidth(c) + spacing;
                tw -= spacing;
                int x = (w - tw) / 2;
                for (char c : code.toCharArray()) {
                    Theme.text(g, String.valueOf(c), x, 131, Color.WHITE);
                    x += fm.charWidth(c) + spacing;
                }
                g.setFont(Theme.regular(13f));
                g.setColor(Theme.TEXT_DIM);
                g.drawString(message, 32, 200);
            } else if (done && message != null) {
                g.setFont(Theme.semibold(17f));
                FontMetrics fm = g.getFontMetrics();
                Theme.text(g, message, (w - fm.stringWidth(message)) / 2, 110, Theme.GOLD);
                g.setFont(Theme.regular(13.5f));
                String s = "Ton compte est enregistré : plus besoin de te reconnecter la prochaine fois.";
                g.setColor(Theme.TEXT_DIM);
                for (String l : Theme.wrap(s, g.getFontMetrics(), w)) {
                    g.drawString(l, (w - g.getFontMetrics().stringWidth(l)) / 2, 140);
                }
            } else {
                // en attente (page e-mail ou préparation)
                int s = 20, cx = w / 2 - s - 2, top = 8;
                g.setColor(new Color(0xF25022)); g.fillRect(cx, top, s, s);
                g.setColor(new Color(0x7FBA00)); g.fillRect(cx + s + 4, top, s, s);
                g.setColor(new Color(0x00A4EF)); g.fillRect(cx, top + s + 4, s, s);
                g.setColor(new Color(0xFFB900)); g.fillRect(cx + s + 4, top + s + 4, s, s);
                if (message != null) {
                    g.setFont(Theme.semibold(17f));
                    Theme.text(g, message, (w - g.getFontMetrics().stringWidth(message)) / 2, 80, Theme.TEXT);
                }
                g.setFont(Theme.regular(13.5f));
                g.setColor(Theme.TEXT_DIM);
                String hint = "Une page Microsoft s'ouvre dans ton navigateur. Connecte-toi avec ton adresse e-mail et ton mot de passe, puis reviens ici.";
                int y = 106;
                for (String l : Theme.wrap(hint, g.getFontMetrics(), w)) {
                    g.drawString(l, 0, y);
                    y += 20;
                }
            }
            g.dispose();
        }
    }
}
