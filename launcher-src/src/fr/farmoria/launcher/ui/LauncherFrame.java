package fr.farmoria.launcher.ui;

import fr.farmoria.launcher.Account;
import fr.farmoria.launcher.Config;
import fr.farmoria.launcher.GameLauncher;
import fr.farmoria.launcher.Http;
import fr.farmoria.launcher.Installer;
import fr.farmoria.launcher.MicrosoftAuth;
import fr.farmoria.launcher.RemoteConfig;
import fr.farmoria.launcher.Settings;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AWTEvent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.LinearGradientPaint;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** Fenêtre principale du launcher Farmoria (thème « Crépuscule doré »). */
public class LauncherFrame extends JFrame {

    public static final int W = 1200, H = 700;
    static final int RAIL = 76;

    private enum State { LOADING, READY, WORKING, RUNNING }

    final File dir;
    final Settings settings;
    final Account.Store accounts;
    volatile RemoteConfig remote;
    private State state = State.LOADING;
    private boolean repairNext;
    private Process game;

    private final JLayeredPane root;
    private final Scene scene;
    private final Hero hero;
    private final AccountPill pill;
    private final NewsStrip news;
    private final PlayBlock play;
    final ConsoleView console = new ConsoleView();
    private BufferedImage head;
    private final Timer anim;

    public LauncherFrame(File dir) {
        super("Farmoria");
        this.dir = dir;
        this.settings = Settings.load(dir);
        this.accounts = new Account.Store(dir);
        setUndecorated(true);
        setSize(W, H);
        setResizable(false);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        List<java.awt.Image> icons = new ArrayList<java.awt.Image>();
        icons.add(Theme.image("icone.png"));
        icons.add(Theme.image("icone64.png"));
        setIconImages(icons);
        GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
        if (gd.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)) {
            setShape(new RoundRectangle2D.Double(0, 0, W, H, 20, 20));
        }
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                quit();
            }
        });

        root = new JLayeredPane();
        root.setPreferredSize(new Dimension(W, H));
        root.setLayout(null);
        setContentPane(root);

        scene = new Scene();
        scene.setBounds(0, 0, W, H);
        root.add(scene, Integer.valueOf(0));

        Shade shade = new Shade();
        shade.setBounds(0, 0, W, H);
        root.add(shade, Integer.valueOf(1));

        DragBar drag = new DragBar();
        drag.setBounds(0, 0, W - 100, 44);
        root.add(drag, Integer.valueOf(50));

        Rail rail = new Rail();
        rail.setBounds(0, 0, RAIL, H);
        root.add(rail, Integer.valueOf(60));

        Btn min = new Btn(null, Btn.Style.ICON, new Runnable() {
            @Override
            public void run() {
                LauncherFrame.this.setState(JFrame.ICONIFIED);
            }
        }).glyph("—");
        Btn close = new Btn(null, Btn.Style.ICON, new Runnable() {
            @Override
            public void run() {
                quit();
            }
        }).glyph("✕");
        min.setBounds(W - 96, 0, 48, 40);
        close.setBounds(W - 48, 0, 48, 40);
        root.add(min, Integer.valueOf(70));
        root.add(close, Integer.valueOf(70));

        hero = new Hero();
        hero.setBounds(RAIL + 44, 70, 640, 380);
        root.add(hero, Integer.valueOf(40));

        pill = new AccountPill();
        pill.setBounds(W - 300, 52, 270, 48);
        root.add(pill, Integer.valueOf(60));

        news = new NewsStrip();
        news.setBounds(RAIL + 44, 528, 750, 150);
        root.add(news, Integer.valueOf(60));

        play = new PlayBlock();
        play.setBounds(W - 30 - 300, 518, 300, 162);
        root.add(play, Integer.valueOf(60));

        // Entrée = Jouer
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke("ENTER"), "jouer");
        root.getActionMap().put("jouer", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (root.getComponentCountInLayer(JLayeredPane.MODAL_LAYER) == 0) onPlay();
            }
        });

        // parallaxe : suit la souris partout dans la fenêtre
        Toolkit.getDefaultToolkit().addAWTEventListener(new AWTEventListener() {
            @Override
            public void eventDispatched(AWTEvent e) {
                if (!(e instanceof MouseEvent) || !isShowing()) return;
                MouseEvent me = (MouseEvent) e;
                try {
                    Point p = me.getLocationOnScreen();
                    Point o = root.getLocationOnScreen();
                    scene.look((p.x - o.x) / (float) W * 2 - 1, (p.y - o.y) / (float) H * 2 - 1);
                } catch (Exception ignored) {
                }
            }
        }, AWTEvent.MOUSE_MOTION_EVENT_MASK);

        // animation à ~30 i/s, en pause quand la fenêtre est cachée ou réduite
        anim = new Timer(33, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!isShowing() || (getExtendedState() & JFrame.ICONIFIED) != 0) return;
                scene.tick();
                play.tick();
            }
        });
        anim.start();

        play.set("Connexion au serveur Farmoria…", "", -1);
        refreshAccount();
        loadRemote();
    }

    // ================================================================== logique (démarrage, compte, jeu)

    private void loadRemote() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final RemoteConfig rc = RemoteConfig.load(dir);
                remote = rc;
                Account a = accounts.active();
                String cid = rc.clientId();
                if (a != null && a.expired() && cid != null && a.msRefresh != null) {
                    try {
                        Account n = MicrosoftAuth.refresh(cid, a);
                        if (n.skinUrl == null) n.skinUrl = a.skinUrl;
                        accounts.put(n);
                    } catch (Exception ignored) {
                        // on réessaiera en cliquant sur Jouer
                    }
                }
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        news.setNews(rc.news());
                        hero.repaint();
                        refreshAccount();
                        setReady(rc.online ? "Prêt à jouer" : "Hors ligne",
                                rc.online ? "Mod et launcher à jour automatiquement" : "Le jeu se lancera avec les fichiers déjà installés");
                    }
                });
            }
        }, "farmoria-remote").start();
    }

    void refreshAccount() {
        final Account a = accounts.active();
        head = null;
        pill.refresh();
        updatePlay();
        if (a == null) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final BufferedImage h = loadHead(a);
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        if (accounts.active() == a) {
                            head = h;
                            pill.refresh();
                        }
                    }
                });
            }
        }, "farmoria-head").start();
    }

    /** Tête du skin (8x8 + couche du chapeau), gardée en cache. */
    synchronized BufferedImage loadHead(Account a) {
        File cache = new File(dir, "launcher/tetes/" + a.uuid + ".png");
        try {
            if (a.skinUrl != null) {
                File skin = new File(dir, "launcher/tetes/" + a.uuid + "-skin.png");
                try {
                    Http.download(a.skinUrl, skin, null, null);
                } catch (IOException ignored) {
                }
                if (skin.isFile()) {
                    BufferedImage s = ImageIO.read(skin);
                    BufferedImage h = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = h.createGraphics();
                    g.drawImage(s.getSubimage(8, 8, 8, 8), 0, 0, null);
                    if (s.getWidth() >= 48 && hasTransparency(s.getSubimage(32, 0, 32, 16))) {
                        g.drawImage(s.getSubimage(40, 8, 8, 8), 0, 0, null);
                    }
                    g.dispose();
                    cache.getParentFile().mkdirs();
                    ImageIO.write(h, "png", cache);
                    return h;
                }
            }
            if (cache.isFile()) return ImageIO.read(cache);
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean hasTransparency(BufferedImage im) {
        for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++) {
            if ((im.getRGB(x, y) >>> 24) < 128) return true;
        }
        return false;
    }

    private void setReady(String s, String d) {
        state = State.READY;
        play.set(s, d, -1);
        updatePlay();
    }

    private void updatePlay() {
        play.repaint();
    }

    private void onPlay() {
        if (state != State.READY) return;
        if (accounts.active() == null) {
            new LoginOverlay(this).open(root);
            return;
        }
        state = State.WORKING;
        updatePlay();
        final boolean repair = repairNext;
        repairNext = false;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Account a = ensureSession();
                    if (a == null) return;
                    RemoteConfig rc = remote != null ? remote : RemoteConfig.load(dir);
                    Installer.Result r = new Installer(dir, rc, repair, new Installer.Listener() {
                        String st = "";

                        @Override
                        public void status(String text) {
                            st = text;
                            ui(text, "", -1);
                        }

                        @Override
                        public void progress(double value, String detail) {
                            ui(st, detail, value);
                        }
                    }).install();
                    java.io.File opti = null;
                    try {
                        if (settings.useOptifine && fr.farmoria.launcher.OptiFine.stored(dir) == null) {
                            ui("Installation d'OptiFine…", "Téléchargement depuis le site officiel", 1);
                        }
                        opti = fr.farmoria.launcher.OptiFine.apply(dir, settings.useOptifine);
                    } catch (java.io.IOException ignored) {
                    }
                    writeDefaultOptions();
                    String address = rc.server();
                    writeServerList(address);
                    fr.farmoria.launcher.ServerAddress target = null;
                    if (settings.joinServer) {
                        ui("Recherche du serveur Farmoria…", address, 1);
                        target = fr.farmoria.launcher.ServerAddress.resolve(address);
                    }
                    ui("Lancement de Minecraft…", target != null ? "Connexion directe à " + address : "La fenêtre du jeu s'ouvre dans quelques secondes", 1);
                    console.clear();
                    console.append("Lancement de Farmoria pour " + a.name + "…");
                    if (settings.useOptifine) console.append(opti != null ? "OptiFine activé : " + opti.getName()
                            : "OptiFine est activé mais introuvable : télécharge-le depuis les Réglages.");
                    game = GameLauncher.launch(dir, r, settings, a.name, a.uuid, a.mcToken, target, new GameLauncher.Output() {
                        @Override
                        public void line(String s) {
                            console.feed(s);
                        }

                        @Override
                        public void exited(final int code) {
                            SwingUtilities.invokeLater(new Runnable() {
                                @Override
                                public void run() {
                                    gameExited(code);
                                }
                            });
                        }
                    });
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            state = State.RUNNING;
                            play.set("Bon jeu " + accounts.active().name + " !", "Ferme le jeu pour revenir ici", -1);
                            updatePlay();
                            if (settings.showConsole) new ConsoleOverlay(LauncherFrame.this).open(root);
                            if (settings.closeOnLaunch) {
                                new Timer(4000, new ActionListener() {
                                    @Override
                                    public void actionPerformed(ActionEvent e) {
                                        ((Timer) e.getSource()).stop();
                                        if (state == State.RUNNING) setVisible(false);
                                    }
                                }).start();
                            }
                        }
                    });
                } catch (final Exception e) {
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            state = State.READY;
                            play.error(message(e));
                            updatePlay();
                        }
                    });
                }
            }
        }, "farmoria-play").start();
    }

    /** Vérifie que la session Minecraft est valide (la renouvelle si besoin). */
    private Account ensureSession() throws IOException {
        final Account a = accounts.active();
        if (!a.expired()) return a;
        String cid = remote != null ? remote.clientId() : null;
        if (cid == null || a.msRefresh == null) {
            throw new IOException("Session expirée : reconnecte ton compte Microsoft.");
        }
        ui("Connexion à ton compte…", "", -1);
        try {
            Account n = MicrosoftAuth.refresh(cid, a);
            if (n.skinUrl == null) n.skinUrl = a.skinUrl;
            accounts.put(n);
            return n;
        } catch (MicrosoftAuth.AuthException e) {
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    state = State.READY;
                    play.error("Ta session a expiré : reconnecte-toi.");
                    updatePlay();
                    new LoginOverlay(LauncherFrame.this).open(root);
                }
            });
            return null;
        } catch (IOException e) {
            return a;   // pas d'internet : le solo marche quand même
        }
    }

    private void gameExited(int code) {
        game = null;
        state = State.READY;
        updatePlay();
        if (code == 0) {
            if (!isVisible() && settings.closeOnLaunch) {
                quit();
                return;
            }
            play.set("Partie terminée", "À bientôt sur Farmoria !", -1);
        } else {
            play.error("Le jeu s'est fermé sur une erreur (code " + code + ")");
            setVisible(true);
            toFront();
            new ConsoleOverlay(this).open(root);
        }
    }

    /** Ajoute le serveur Farmoria à la liste Multijoueur (si la liste n'existe pas encore). */
    private void writeServerList(String address) {
        File f = new File(dir, "servers.dat");
        if (f.exists()) return;
        try {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream o = new java.io.DataOutputStream(bo);
            o.writeByte(10); o.writeUTF("");
            o.writeByte(9); o.writeUTF("servers"); o.writeByte(10); o.writeInt(1);
            o.writeByte(8); o.writeUTF("name"); o.writeUTF("Farmoria");
            o.writeByte(8); o.writeUTF("ip"); o.writeUTF(address);
            o.writeByte(0);
            o.writeByte(0);
            o.close();
            java.nio.file.Files.write(f.toPath(), bo.toByteArray());
        } catch (IOException ignored) {
        }
    }

    /** Premier lancement : le jeu en français. */
    private void writeDefaultOptions() {
        File o = new File(dir, "options.txt");
        if (o.exists()) return;
        try {
            java.nio.file.Files.write(o.toPath(), "lang:fr_FR\nfancyGraphics:true\nrenderDistance:10\nguiScale:0\n".getBytes("UTF-8"));
        } catch (IOException ignored) {
        }
    }

    static String message(Exception e) {
        String m = e.getMessage();
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException
                || e instanceof java.net.SocketTimeoutException) {
            return "Pas de connexion internet. Vérifie ta connexion puis réessaie.";
        }
        if (m == null || m.isEmpty()) m = e.getClass().getSimpleName();
        return m;
    }

    private void ui(final String s, final String d, final double p) {
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                play.set(s, d, p);
            }
        });
    }

    void quit() {
        settings.save();
        if (game != null && state == State.RUNNING) {
            setVisible(false);
            return;
        }
        anim.stop();
        dispose();
        System.exit(0);
    }

    void accountChanged() {
        refreshAccount();
        if (state == State.READY) setReady("Prêt à jouer", "Connecté en tant que " + accounts.active().name);
    }

    void requestRepair() {
        repairNext = true;
        play.set("Réparation programmée", "Tout sera vérifié au prochain clic sur Jouer", -1);
    }

    static void open(String url) {
        try {
            Desktop.getDesktop().browse(new URI(url));
        } catch (Exception ignored) {
        }
    }

    static void openFolder(File f) {
        try {
            f.mkdirs();
            Desktop.getDesktop().open(f);
        } catch (Exception ignored) {
        }
    }

    JLayeredPane root() {
        return root;
    }

    static void drawHead(Graphics2D g, BufferedImage head, int x, int y, int s) {
        if (head == null) {
            g.setColor(new Color(255, 255, 255, 30));
            g.fillRoundRect(x, y, s, s, 8, 8);
            g.setColor(new Color(255, 255, 255, 110));
            g.fillOval(x + s / 2 - s / 6, y + s / 5, s / 3, s / 3);
            g.fillRoundRect(x + s / 2 - s / 3, y + s * 3 / 5, s * 2 / 3, s / 3, s / 4, s / 4);
            return;
        }
        Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        java.awt.Shape clip = g.getClip();
        g.clip(new RoundRectangle2D.Double(x, y, s, s, 8, 8));
        g.drawImage(head, x, y, s, s, null);
        g.setClip(clip);
        if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
    }

    static String ram(int mo) {
        return (mo % 1024 == 0 ? String.valueOf(mo / 1024) : String.format("%.1f", mo / 1024.0)) + " Go";
    }

    static void spaced(Graphics2D g, String s, int x, int y, float spacing, Color c) {
        FontMetrics fm = g.getFontMetrics();
        for (char ch : s.toCharArray()) {
            String t = String.valueOf(ch);
            g.setColor(new Color(0, 0, 0, 80));
            g.drawString(t, x, y + 1);
            g.setColor(c);
            g.drawString(t, x, y);
            x += fm.charWidth(ch) + spacing;
        }
    }

    // ================================================================== composants

    /** Voiles sombres : lisibilité du texte à gauche et en bas. */
    private class Shade extends JComponent {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setPaint(new LinearGradientPaint(0, 0, 760, 0, new float[]{0f, 0.55f, 1f},
                    new Color[]{new Color(14, 8, 30, 170), new Color(14, 8, 30, 90), new Color(14, 8, 30, 0)}));
            g.fillRect(0, 0, 760, H);
            g.setPaint(new GradientPaint(0, 400, new Color(12, 6, 22, 0), 0, 540, new Color(12, 6, 22, 175)));
            g.fillRect(0, 400, W, 140);
            g.setPaint(new GradientPaint(0, 540, new Color(12, 6, 22, 175), 0, H, new Color(12, 6, 22, 240)));
            g.fillRect(0, 540, W, H - 540);
            g.dispose();
        }
    }

    /** Zone pour déplacer la fenêtre (haut de la fenêtre). */
    private class DragBar extends JComponent {
        private Point grab;

        DragBar() {
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    grab = e.getPoint();
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (grab == null) return;
                    Point p = e.getLocationOnScreen();
                    LauncherFrame.this.setLocation(p.x - grab.x - getX(), p.y - grab.y - getY());
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }
    }

    /** Barre latérale : logo + icônes (accueil, actus, réglages, console, dossier). */
    private class Rail extends JComponent {
        private int hover = -1;
        private Point grab;

        Rail() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int h = index(e.getY());
                    if (h != hover) {
                        hover = h;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = -1;
                    repaint();
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    grab = e.getY() < 80 ? e.getPoint() : null;
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (grab == null) return;
                    Point p = e.getLocationOnScreen();
                    LauncherFrame.this.setLocation(p.x - grab.x, p.y - grab.y);
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    int i = index(e.getY());
                    if (i == 1) new NewsOverlay(LauncherFrame.this).open(root);
                    if (i == 2) new SettingsOverlay(LauncherFrame.this).open(root);
                    if (i == 3) new ConsoleOverlay(LauncherFrame.this).open(root);
                    if (i == 4) openFolder(dir);
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private int index(int y) {
            for (int i = 0; i < 5; i++) {
                int iy = itemY(i);
                if (y >= iy && y < iy + 52) return i;
            }
            return -1;
        }

        private int itemY(int i) {
            return 100 + i * 60;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            g.setColor(new Color(12, 7, 24, 205));
            g.fillRect(0, 0, RAIL, H);
            g.setColor(new Color(255, 255, 255, 18));
            g.fillRect(RAIL - 1, 0, 1, H);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(Theme.image("icone64.png"), (RAIL - 40) / 2, 22, 40, 40, null);
            g.setColor(new Color(255, 255, 255, 18));
            g.fillRect(18, 82, RAIL - 36, 1);
            for (int i = 0; i < 5; i++) {
                int y = itemY(i);
                boolean active = i == 0, over = hover == i;
                if (active || over) {
                    g.setColor(active ? Theme.alpha(Theme.GOLD, 0.16) : new Color(255, 255, 255, 16));
                    g.fillRoundRect(14, y, RAIL - 28, 48, 14, 14);
                }
                if (active) {
                    g.setColor(Theme.GOLD);
                    g.fillRoundRect(0, y + 12, 4, 24, 4, 4);
                }
                Color c = active ? Theme.GOLD : over ? Theme.TEXT : Theme.TEXT_FAINT;
                icon(g, i, RAIL / 2, y + 24, c);
            }
            g.setFont(Theme.medium(10f));
            g.setColor(Theme.TEXT_FAINT);
            String v = "v" + Config.LAUNCHER_VERSION;
            g.drawString(v, (RAIL - g.getFontMetrics().stringWidth(v)) / 2, H - 20);
            g.dispose();
        }

        private void icon(Graphics2D g, int i, int cx, int cy, Color c) {
            g.setColor(c);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (i) {
                case 0: { // maison
                    Path2D p = new Path2D.Float();
                    p.moveTo(cx - 10, cy - 1);
                    p.lineTo(cx, cy - 10);
                    p.lineTo(cx + 10, cy - 1);
                    g.draw(p);
                    g.drawRoundRect(cx - 7, cy - 3, 14, 12, 3, 3);
                    g.fillRect(cx - 2, cy + 3, 4, 6);
                    break;
                }
                case 1: { // actus
                    g.drawRoundRect(cx - 10, cy - 9, 20, 18, 4, 4);
                    g.drawLine(cx - 6, cy - 4, cx + 6, cy - 4);
                    g.drawLine(cx - 6, cy + 1, cx + 6, cy + 1);
                    g.drawLine(cx - 6, cy + 5, cx + 2, cy + 5);
                    break;
                }
                case 2: { // engrenage
                    for (int k = 0; k < 8; k++) {
                        double a = k * Math.PI / 4;
                        g.drawLine(cx + (int) Math.round(Math.cos(a) * 7), cy + (int) Math.round(Math.sin(a) * 7),
                                cx + (int) Math.round(Math.cos(a) * 10), cy + (int) Math.round(Math.sin(a) * 10));
                    }
                    g.drawOval(cx - 7, cy - 7, 14, 14);
                    g.drawOval(cx - 3, cy - 3, 6, 6);
                    break;
                }
                case 3: { // console
                    g.drawRoundRect(cx - 11, cy - 9, 22, 18, 4, 4);
                    g.drawLine(cx - 6, cy - 3, cx - 2, cy);
                    g.drawLine(cx - 2, cy, cx - 6, cy + 3);
                    g.drawLine(cx + 1, cy + 4, cx + 6, cy + 4);
                    break;
                }
                default: { // dossier
                    Path2D p = new Path2D.Float();
                    p.moveTo(cx - 11, cy + 8);
                    p.lineTo(cx - 11, cy - 8);
                    p.lineTo(cx - 4, cy - 8);
                    p.lineTo(cx - 1, cy - 5);
                    p.lineTo(cx + 11, cy - 5);
                    p.lineTo(cx + 11, cy + 8);
                    p.closePath();
                    g.draw(p);
                    break;
                }
            }
        }
    }

    /** Titre : saison, logo, accroche, chiffres clés. */
    private class Hero extends JComponent {
        @Override
        public boolean contains(int x, int y) {
            return false;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            RemoteConfig rc = remote;
            int y = 36;
            g.setColor(Theme.GOLD);
            Path2D d = new Path2D.Float();
            d.moveTo(2, y - 5);
            d.lineTo(7, y - 10);
            d.lineTo(12, y - 5);
            d.lineTo(7, y);
            d.closePath();
            g.fill(d);
            g.setFont(Theme.bold(12.5f));
            spaced(g, "SAISON 1   ·   MOD " + (rc != null ? rc.modVersion() : "…") + "   ·   MINECRAFT 1.8.9", 22, y, 1.6f, Theme.GOLD);
            BufferedImage logo = Theme.image("logo.png");
            int lw = 560, lh = logo.getHeight() * lw / logo.getWidth();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(logo, -10, 52, lw, lh, null);
            int ty = 52 + lh + 40;
            g.setFont(Theme.bold(26f));
            Theme.text(g, "Cultive. Mine. Chasse.", 2, ty, Theme.TEXT);
            g.setFont(Theme.regular(17f));
            Theme.text(g, "Fais grandir ta ferme et deviens une légende de Farmoria.", 2, ty + 30, Theme.TEXT_DIM);
            int sx = 2, sy = ty + 84;
            sx = stat(g, sx, sy, "3", "métiers");
            sx = stat(g, sx, sy, "100", "niveaux");
            stat(g, sx, sy, "500+", "quêtes");
            g.dispose();
        }

        private int stat(Graphics2D g, int x, int y, String big, String small) {
            g.setFont(Theme.black(30f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(new Color(0, 0, 0, 90));
            g.drawString(big, x, y + 2);
            g.setPaint(new GradientPaint(0, y - 26, Theme.GOLD, 0, y, Theme.AMBER));
            g.drawString(big, x, y);
            int bw = fm.stringWidth(big);
            g.setFont(Theme.semibold(14f));
            Theme.text(g, small, x + bw + 8, y - 2, Theme.TEXT);
            int end = x + bw + 8 + g.getFontMetrics().stringWidth(small) + 26;
            g.setColor(new Color(255, 255, 255, 40));
            g.fillRect(end - 14, y - 22, 1, 26);
            return end;
        }
    }

    /** Pastille du compte (en haut à droite). */
    private class AccountPill extends JComponent {
        private boolean over;

        AccountPill() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (accounts.active() == null) new LoginOverlay(LauncherFrame.this).open(root);
                    else new AccountsOverlay(LauncherFrame.this).open(root);
                }
            });
        }

        void refresh() {
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            Account a = accounts.active();
            g.setFont(Theme.semibold(14f));
            FontMetrics fm = g.getFontMetrics();
            String name = a == null ? "Se connecter" : a.name;
            int w = 12 + 30 + 10 + fm.stringWidth(name) + (a == null ? 16 : 34);
            int x = getWidth() - w, h = getHeight();
            g.setColor(new Color(16, 10, 32, over ? 230 : 190));
            g.fillRoundRect(x, 0, w, h, h, h);
            g.setColor(over ? Theme.alpha(Theme.GOLD, 0.7) : new Color(255, 255, 255, 40));
            g.drawRoundRect(x, 0, w - 1, h - 1, h, h);
            int ix = x + 9, iy = (h - 30) / 2;
            if (a == null) {
                int s = 6;
                g.setColor(new Color(0xF25022));
                g.fillRect(ix + 3, iy + 3, s * 2 - 1, s * 2 - 1);
                g.setColor(new Color(0x7FBA00));
                g.fillRect(ix + 3 + s * 2 + 1, iy + 3, s * 2 - 1, s * 2 - 1);
                g.setColor(new Color(0x00A4EF));
                g.fillRect(ix + 3, iy + 3 + s * 2 + 1, s * 2 - 1, s * 2 - 1);
                g.setColor(new Color(0xFFB900));
                g.fillRect(ix + 3 + s * 2 + 1, iy + 3 + s * 2 + 1, s * 2 - 1, s * 2 - 1);
            } else {
                drawHead(g, head, ix, iy, 30);
                g.setColor(new Color(0x7BE36A));
                g.fillOval(ix + 23, iy + 22, 9, 9);
                g.setColor(new Color(16, 10, 32));
                g.drawOval(ix + 23, iy + 22, 9, 9);
            }
            Theme.text(g, name, ix + 40, (h + fm.getAscent() - fm.getDescent()) / 2, a == null ? Theme.GOLD : Theme.TEXT);
            if (a != null) {
                int cx = x + w - 20, cy = h / 2;
                g.setColor(Theme.TEXT_DIM);
                g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(cx - 4, cy - 2, cx, cy + 2);
                g.drawLine(cx, cy + 2, cx + 4, cy - 2);
            }
            g.dispose();
        }
    }

    /** Les 3 dernières actus, en cartes. */
    private class NewsStrip extends JComponent {
        private List<RemoteConfig.News> items = new ArrayList<RemoteConfig.News>();
        private int hover = -1;
        static final int CW = 226, CH = 112, GAP = 14, TOP = 28;

        NewsStrip() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int h = at(e.getX(), e.getY());
                    if (h != hover) {
                        hover = h;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = -1;
                    repaint();
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (at(e.getX(), e.getY()) >= 0 || e.getY() < TOP) new NewsOverlay(LauncherFrame.this).open(root);
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private int at(int x, int y) {
            if (y < TOP || y > TOP + CH) return -1;
            int i = x / (CW + GAP);
            return i < Math.min(3, items.size()) && x - i * (CW + GAP) < CW ? i : -1;
        }

        void setNews(List<RemoteConfig.News> n) {
            items = n;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            g.setFont(Theme.bold(12f));
            spaced(g, "À LA UNE", 0, 14, 1.6f, Theme.GOLD);
            g.setFont(Theme.medium(12f));
            g.setColor(Theme.TEXT_DIM);
            String all = "Toutes les nouveautés  →";
            g.drawString(all, 3 * CW + 2 * GAP - g.getFontMetrics().stringWidth(all), 14);
            for (int i = 0; i < Math.min(3, items.size()); i++) {
                RemoteConfig.News n = items.get(i);
                int x = i * (CW + GAP), y = TOP - (hover == i ? 3 : 0);
                g.setColor(new Color(24, 14, 44, hover == i ? 235 : 205));
                g.fillRoundRect(x, y, CW, CH, 16, 16);
                g.setColor(hover == i ? Theme.alpha(Theme.GOLD, 0.65) : new Color(255, 255, 255, 30));
                g.drawRoundRect(x, y, CW - 1, CH - 1, 16, 16);
                g.setColor(Theme.alpha(Theme.GOLD, 0.12));
                g.fillRoundRect(x + 14, y + 14, 40, 40, 10, 10);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(Theme.image(NewsOverlay.iconFor(n.tag)), x + 18, y + 18, 32, 32, null);
                g.setFont(Theme.medium(11.5f));
                g.setColor(Theme.TEXT_FAINT);
                g.drawString(n.date == null ? "" : n.date, x + 66, y + 28);
                g.setFont(Theme.semibold(14f));
                List<String> lines = Theme.wrap(n.title, g.getFontMetrics(), CW - 80);
                int ly = y + 47;
                for (int k = 0; k < Math.min(2, lines.size()); k++) {
                    Theme.text(g, lines.get(k), x + 66, ly, Theme.TEXT);
                    ly += 18;
                }
                if (n.text != null) {
                    g.setFont(Theme.regular(12f));
                    List<String> t = Theme.wrap(n.text, g.getFontMetrics(), CW - 28);
                    g.setColor(Theme.TEXT_DIM);
                    String l0 = t.isEmpty() ? "" : t.get(0);
                    if (t.size() > 1) l0 = l0.replaceAll("[ ,.;:]*$", "") + "…";
                    g.drawString(l0, x + 14, y + CH - 16);
                }
            }
            g.dispose();
        }
    }

    /** Bloc Jouer : état + gros bouton doré qui sert aussi de barre de progression. */
    private class PlayBlock extends JComponent {
        private String text = "", detail = "";
        private double target = -1, shown;
        private boolean error, over, down;
        private float shine = -1f, hoverA;
        private int t;

        PlayBlock() {
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    boolean o = inButton(e.getPoint());
                    if (o != over) {
                        over = o;
                        setCursor(Cursor.getPredefinedCursor(o && state == State.READY ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    down = false;
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    down = inButton(e.getPoint());
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (down && inButton(e.getPoint())) onPlay();
                    down = false;
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private boolean inButton(Point p) {
            return p.y >= 54 && p.y <= 54 + 92;
        }

        void tick() {
            t++;
            hoverA += ((over && state == State.READY ? 1 : 0) - hoverA) * 0.25f;
            if (target >= 0) shown += (target - shown) * 0.15;
            if (shine >= 0) {
                shine += 0.035f;
                if (shine > 1.4f) shine = -1f;
            } else if (state == State.READY && t % 120 == 0) {
                shine = 0f;
            }
            repaint();
        }

        void set(String s, String d, double p) {
            text = s == null ? "" : s;
            detail = d == null ? "" : d;
            error = false;
            if (p < 0) {
                target = -1;
            } else {
                if (target < 0 || p < target - 0.3) shown = p * 0.5;
                target = p;
            }
            repaint();
        }

        void error(String s) {
            set(s, "", -1);
            error = true;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            int w = getWidth();
            g.setFont(Theme.semibold(13.5f));
            FontMetrics fm = g.getFontMetrics();
            String s = text;
            while (fm.stringWidth(s) > w - 18 && s.length() > 4) s = s.substring(0, s.length() - 2);
            if (!s.equals(text)) s += "…";
            boolean dot = !error && state == State.READY;
            if (dot) {
                g.setColor(new Color(0x7BE36A));
                g.fillOval(0, 9, 8, 8);
            }
            Theme.text(g, s, dot ? 14 : 0, 18, error ? Theme.RED : Theme.TEXT);
            g.setFont(Theme.regular(12f));
            String d = detail;
            fm = g.getFontMetrics();
            while (fm.stringWidth(d) > w - 4 && d.length() > 4) d = d.substring(0, d.length() - 2);
            Theme.text(g, d, 0, 38, Theme.TEXT_DIM);

            int by = 54 + (down && state == State.READY ? 2 : 0), bh = 92, r = 20;
            boolean ready = state == State.READY;
            boolean working = state == State.WORKING;
            if (ready) {
                float glow = 0.22f + 0.18f * hoverA + 0.06f * (float) Math.sin(t * 0.08);
                for (int k = 6; k >= 1; k--) {
                    g.setColor(Theme.alpha(Theme.AMBER, glow / k));
                    g.fillRoundRect(-k * 2, by - k * 2 + 4, w + k * 4, bh + k * 4, r + k * 4, r + k * 4);
                }
            }
            g.setColor(ready ? new Color(0x8A3E0E) : new Color(40, 28, 60));
            g.fillRoundRect(0, by + 5, w, bh, r, r);
            if (!ready) {
                g.setColor(new Color(36, 24, 58));
                g.fillRoundRect(0, by, w, bh, r, r);
                java.awt.Shape clip = g.getClip();
                g.clip(new RoundRectangle2D.Double(0, by, w, bh, r, r));
                if (working && target >= 0) {
                    int pw = (int) (w * Math.max(0.03, Math.min(1, shown)));
                    g.setPaint(new GradientPaint(0, by, Theme.GOLD, 0, by + bh, Theme.AMBER));
                    g.fillRect(0, by, pw, bh);
                    int sx = (int) ((t % 45) / 45.0 * (pw + 120)) - 60;
                    g.setPaint(new GradientPaint(sx - 60, 0, new Color(255, 255, 255, 0), sx, 0, new Color(255, 255, 255, 90), true));
                    g.fillRect(0, by, pw, bh);
                } else if (working || state == State.LOADING) {
                    int sx = (int) ((t % 50) / 50.0 * (w + 200)) - 100;
                    g.setPaint(new GradientPaint(sx - 100, 0, new Color(255, 196, 77, 0), sx, 0, new Color(255, 196, 77, 110), true));
                    g.fillRect(0, by, w, bh);
                }
                g.setClip(clip);
                g.setColor(new Color(255, 255, 255, 34));
                g.drawRoundRect(0, by, w - 1, bh - 1, r, r);
            } else {
                Color top = Theme.mix(new Color(0xFFD86B), Color.WHITE, hoverA * 0.15);
                Color bot = Theme.mix(new Color(0xFF8E3C), new Color(0xFFA24A), hoverA);
                g.setPaint(new GradientPaint(0, by, top, 0, by + bh, bot));
                g.fillRoundRect(0, by, w, bh, r, r);
                g.setPaint(new GradientPaint(0, by, new Color(255, 255, 255, 110), 0, by + bh / 2, new Color(255, 255, 255, 0)));
                g.fillRoundRect(3, by + 3, w - 6, bh / 2, r - 4, r - 4);
                if (shine >= 0) {
                    java.awt.Shape clip = g.getClip();
                    g.clip(new RoundRectangle2D.Double(0, by, w, bh, r, r));
                    int sx = (int) (shine * (w + 200)) - 100;
                    Path2D band = new Path2D.Float();
                    band.moveTo(sx, by);
                    band.lineTo(sx + 50, by);
                    band.lineTo(sx + 10, by + bh);
                    band.lineTo(sx - 40, by + bh);
                    band.closePath();
                    g.setColor(new Color(255, 255, 255, 90));
                    g.fill(band);
                    g.setClip(clip);
                }
                g.setColor(new Color(255, 255, 255, 120));
                g.drawRoundRect(0, by, w - 1, bh - 1, r, r);
            }
            String big, small;
            Color bigC, smallC;
            if (ready) {
                Account a = accounts.active();
                big = "JOUER";
                small = a == null ? "Connecte-toi pour commencer"
                        : settings.joinServer ? "Serveur " + (remote != null ? remote.server() : Config.DEFAULT_SERVER) : "Solo  ·  Farmoria " + (remote != null ? remote.modVersion() : "");
                bigC = Theme.INK;
                smallC = new Color(80, 36, 8);
            } else if (working) {
                big = target >= 0 ? (int) Math.round(Math.min(1, shown) * 100) + " %" : "PATIENTE…";
                small = "Installation en cours";
                boolean onGold = target >= 0 && shown > 0.5;
                bigC = onGold ? Theme.INK : Theme.TEXT;
                smallC = onGold ? new Color(80, 36, 8) : Theme.TEXT_DIM;
            } else if (state == State.RUNNING) {
                big = "EN JEU";
                small = "Minecraft est ouvert";
                bigC = Theme.TEXT;
                smallC = Theme.TEXT_DIM;
            } else {
                big = "CHARGEMENT";
                small = "";
                bigC = Theme.TEXT_DIM;
                smallC = Theme.TEXT_DIM;
            }
            g.setFont(Theme.black(34f));
            fm = g.getFontMetrics();
            int tx = (w - fm.stringWidth(big)) / 2, ty = by + 48;
            g.setColor(bigC == Theme.INK ? new Color(255, 255, 255, 90) : new Color(0, 0, 0, 100));
            g.drawString(big, tx, ty + (bigC == Theme.INK ? 1 : 2));
            g.setColor(bigC);
            g.drawString(big, tx, ty);
            g.setFont(Theme.semibold(12f));
            fm = g.getFontMetrics();
            g.setColor(smallC);
            g.drawString(small, (w - fm.stringWidth(small)) / 2, by + 72);
            g.dispose();
        }
    }
}
