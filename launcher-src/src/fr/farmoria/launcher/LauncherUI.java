package fr.farmoria.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;

/** Interface du launcher Farmoria (style Ascendia : panneaux sombres, accents dorés). */
public class LauncherUI extends JPanel {

    static final Color GOLD = new Color(0xE8B440), GOLD_HI = new Color(0xFFD86A), GOLD_DK = new Color(0x9A6A12);
    static final Color PANEL = new Color(0x2C2932), PANEL_DK = new Color(0x1C1A21), LINE = new Color(0x4A4552);
    static final Color TEXT = new Color(0xEDE8F2), DIM = new Color(0xA49CB0), GREEN = new Color(0x4BD36A);
    static final int W = 1100, H = 660;

    BufferedImage helmet, bg, wheat, hammer, sword, hoe;
    BufferedImage[] ingots = new BufferedImage[4];
    String tab = "Accueil";

    LauncherUI() {
        setPreferredSize(new Dimension(W, H));
        bg = img("fond.png"); helmet = img("armor_titane_helmet.png"); wheat = img("golden_wheat.png"); hammer = img("hammer_paladium.png");
        sword = img("sword_endium.png"); hoe = img("hoe_amethyste.png");
        String[] n = {"titane", "amethyste", "paladium", "endium"};
        for (int i = 0; i < 4; i++) ingots[i] = img("ingot_" + n[i] + ".png");
    }

    static BufferedImage img(String n) {
        try {
            InputStream in = LauncherUI.class.getResourceAsStream("/" + n);
            if (in != null) return ImageIO.read(in);
            return ImageIO.read(new File("res/" + n));
        } catch (Exception e) { return null; }
    }

    static Font f(int size, boolean bold) { return new Font("DejaVu Sans", bold ? Font.BOLD : Font.PLAIN, size); }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        // ---- fond : capture du jeu + voiles
        if (bg != null) {
            double s = Math.max((double) W / bg.getWidth(), (double) H / bg.getHeight());
            int bw = (int) (bg.getWidth() * s), bh = (int) (bg.getHeight() * s);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(bg, (W - bw) / 2, (H - bh) / 2, bw, bh, null);
        }
        g.setPaint(new GradientPaint(0, 0, new Color(16, 14, 20, 235), 620, 0, new Color(16, 14, 20, 60)));
        g.fillRect(0, 0, W, H);
        g.setPaint(new GradientPaint(0, H - 220, new Color(16, 14, 20, 0), 0, H, new Color(16, 14, 20, 250)));
        g.fillRect(0, H - 220, W, 220);

        topBar(g);
        hero(g, 48, 110);
        news(g, 48, 330);
        sidePanel(g, W - 330, 78);
        bottomBar(g);
        g.setColor(LINE); g.drawRect(0, 0, W - 1, H - 1);
    }

    // ------------------------------------------------------------ barre du haut
    void topBar(Graphics2D g) {
        g.setColor(new Color(20, 18, 25, 230)); g.fillRect(0, 0, W, 54);
        g.setColor(GOLD_DK); g.fillRect(0, 54, W, 1);
        pix(g, wheat, 18, 11, 32);
        g.setFont(f(20, true)); g.setColor(GOLD); g.drawString("FARMORIA", 60, 35);
        g.setFont(f(11, false)); g.setColor(DIM); g.drawString("LAUNCHER", 66 + g.getFontMetrics(f(20, true)).stringWidth("FARMORIA") + 8, 35);
        String[] tabs = {"Accueil", "News", "Mods", "Paramètres"};
        int x = 300;
        for (String t : tabs) {
            g.setFont(f(14, t.equals(tab)));
            int tw = g.getFontMetrics().stringWidth(t);
            g.setColor(t.equals(tab) ? TEXT : DIM); g.drawString(t, x, 33);
            if (t.equals(tab)) { g.setColor(GOLD); g.fillRect(x, 50, tw, 4); }
            x += tw + 36;
        }
        // boutons fenêtre
        g.setColor(DIM); g.setStroke(new BasicStroke(2f));
        g.drawLine(W - 82, 28, W - 68, 28);
        g.drawLine(W - 38, 21, W - 24, 35); g.drawLine(W - 24, 21, W - 38, 35);
        g.setStroke(new BasicStroke(1f));
    }

    // ------------------------------------------------------------ titre principal
    void hero(Graphics2D g, int x, int y) {
        g.setFont(f(13, true)); g.setColor(GOLD); g.drawString("SERVEUR FARM  ·  MINECRAFT 1.8.9  ·  FORGE", x, y);
        Font big = f(64, true);
        TextLayout(g, "FARMORIA", big, x - 3, y + 72);
        g.setFont(f(16, false)); g.setColor(TEXT);
        g.drawString("Monte tes 3 métiers jusqu'au niveau 100, mine l'azurite,", x, y + 108);
        g.drawString("la rubellite, l'obscurium et la solarite, et forge ton marteau.", x, y + 130);
        // pastilles minerais
        String[] nm = {"Azurite", "Rubellite", "Obscurium", "Solarite"};
        Color[] c = {new Color(0x7393B0), new Color(0x8B44B8), new Color(0xDC6A18), new Color(0x21893D)};
        int px = x;
        for (int i = 0; i < 4; i++) {
            g.setFont(f(12, true)); int tw = g.getFontMetrics().stringWidth(nm[i]);
            RoundRectangle2D r = new RoundRectangle2D.Double(px, y + 150, tw + 40, 28, 14, 14);
            g.setColor(new Color(c[i].getRed(), c[i].getGreen(), c[i].getBlue(), 70)); g.fill(r);
            g.setColor(c[i]); g.draw(r);
            pix(g, ingots[i], px + 6, y + 156, 16);
            g.setColor(TEXT); g.drawString(nm[i], px + 28, y + 169);
            px += tw + 50;
        }
    }

    void TextLayout(Graphics2D g, String s, Font font, int x, int y) {
        Shape sh = font.createGlyphVector(g.getFontRenderContext(), s).getOutline(x, y);
        g.setColor(new Color(0, 0, 0, 120)); g.translate(4, 5); g.fill(sh); g.translate(-4, -5);
        Rectangle b = sh.getBounds();
        g.setPaint(new GradientPaint(0, b.y, GOLD_HI, 0, b.y + b.height, GOLD_DK)); g.fill(sh);
        g.setColor(new Color(0x3A2606)); g.setStroke(new BasicStroke(2f)); g.draw(sh); g.setStroke(new BasicStroke(1f));
        
    }

    // ------------------------------------------------------------ news
    void news(Graphics2D g, int x, int y) {
        g.setFont(f(15, true)); g.setColor(TEXT); g.drawString("Dernières nouveautés", x, y);
        g.setColor(GOLD); g.fillRect(x, y + 8, 40, 3);
        String[][] items = {
                {"Mise à jour 2.0.0", "1 déc.", "Passage en 1.8.9, homes, shop, tiroirs, elevator."},
                {"Armures 3D v2", "Bientôt", "Nouveaux modèles bien plus détaillés pour les 4 sets."},
                {"Serveur 24h/24", "Annonce", "Rejoins-nous à tout moment, le monde tourne en continu."}};
        BufferedImage[] ic = {hammer, sword, wheat};
        int cw = 228, gap = 14;
        for (int i = 0; i < 3; i++) {
            int cx = x + i * (cw + gap), cy = y + 24;
            card(g, cx, cy, cw, 150);
            g.setColor(new Color(0x3A3542)); g.fillRoundRect(cx + 14, cy + 14, 44, 44, 10, 10);
            pix(g, ic[i], cx + 20, cy + 20, 32);
            g.setFont(f(11, true)); g.setColor(GOLD); g.drawString(items[i][1].toUpperCase(), cx + 70, cy + 30);
            g.setFont(f(14, true)); g.setColor(TEXT); g.drawString(items[i][0], cx + 70, cy + 50);
            g.setFont(f(12, false)); g.setColor(DIM);
            wrap(g, items[i][2], cx + 14, cy + 82, cw - 28, 17);
            g.setFont(f(12, true)); g.setColor(GOLD); g.drawString("Lire la suite  →", cx + 14, cy + 136);
        }
    }

    // ------------------------------------------------------------ panneau de droite
    void sidePanel(Graphics2D g, int x, int y) {
        int w = 300;
        // serveur
        card(g, x, y, w, 128);
        g.setFont(f(11, true)); g.setColor(DIM); g.drawString("SERVEUR", x + 18, y + 26);
        g.setColor(GREEN); g.fillOval(x + w - 92, y + 16, 10, 10);
        g.setFont(f(12, true)); g.drawString("En ligne", x + w - 76, y + 26);
        g.setFont(f(17, true)); g.setColor(TEXT); g.drawString("play.farmoria.fr", x + 18, y + 54);
        g.setFont(f(12, false)); g.setColor(DIM); g.drawString("Joueurs", x + 18, y + 82); g.drawString("Ping", x + 180, y + 82);
        g.setFont(f(15, true)); g.setColor(TEXT); g.drawString("12 / 20", x + 18, y + 104); g.drawString("38 ms", x + 180, y + 104);
        bar(g, x + 18, y + 113, 140, 5, 12 / 20.0);
        // compte
        int ay = y + 144;
        card(g, x, ay, w, 104);
        g.setFont(f(11, true)); g.setColor(DIM); g.drawString("COMPTE", x + 18, ay + 26);
        head(g, x + 18, ay + 38, 48);
        g.setFont(f(16, true)); g.setColor(TEXT); g.drawString("TonPseudo", x + 80, ay + 58);
        g.setFont(f(12, false)); g.setColor(DIM); g.drawString("Compte Microsoft", x + 80, ay + 78);
        g.setFont(f(12, true)); g.setColor(GOLD); g.drawString("Changer", x + w - 72, ay + 26);
        // réglages rapides
        int ry = ay + 120;
        card(g, x, ry, w, 138);
        g.setFont(f(11, true)); g.setColor(DIM); g.drawString("RÉGLAGES RAPIDES", x + 18, ry + 26);
        g.setFont(f(13, false)); g.setColor(TEXT); g.drawString("Mémoire allouée", x + 18, ry + 52);
        g.setFont(f(13, true)); g.setColor(GOLD); g.drawString("4 Go", x + w - 56, ry + 52);
        slider(g, x + 18, ry + 64, w - 36, 0.375);
        g.setFont(f(13, false)); g.setColor(TEXT); g.drawString("Plein écran au lancement", x + 18, ry + 122);
        toggle(g, x + w - 62, ry + 107, true);
    }

    // ------------------------------------------------------------ barre du bas
    void bottomBar(Graphics2D g) {
        int y = H - 96;
        g.setColor(new Color(20, 18, 25, 235)); g.fillRect(0, y, W, 96);
        g.setColor(GOLD_DK); g.fillRect(0, y, W, 1);
        g.setFont(f(12, true)); g.setColor(DIM); g.drawString("PRÊT À JOUER", 48, y + 34);
        g.setFont(f(13, false)); g.setColor(TEXT);
        g.drawString("Farmoria 2.0.0  ·  Forge 1.8.9  ·  Tous les fichiers sont à jour", 48, y + 56);
        bar(g, 48, y + 68, 640, 8, 1.0);
        g.setFont(f(11, false)); g.setColor(DIM); g.drawString("100 %", 700, y + 77);
        // bouton JOUER
        int bx = W - 330, bw = 300, bh = 62, by = y + 17;
        g.setColor(new Color(0, 0, 0, 120)); g.fillRoundRect(bx + 3, by + 5, bw, bh, 12, 12);
        g.setPaint(new GradientPaint(0, by, GOLD_HI, 0, by + bh, new Color(0xC98A1C))); g.fillRoundRect(bx, by, bw, bh, 12, 12);
        g.setColor(new Color(0x7A4E0A)); g.setStroke(new BasicStroke(2f)); g.drawRoundRect(bx, by, bw, bh, 12, 12); g.setStroke(new BasicStroke(1f));
        g.setColor(new Color(255, 255, 255, 90)); g.fillRoundRect(bx + 6, by + 4, bw - 12, 8, 6, 6);
        g.setFont(f(24, true)); g.setColor(new Color(0x3A2606));
        String s = "JOUER"; int tw = g.getFontMetrics().stringWidth(s);
        int tx = bx + (bw - tw) / 2 + 12;
        g.drawString(s, tx, by + 41);
        Path2D tri = new Path2D.Double(); tri.moveTo(tx - 30, by + 21); tri.lineTo(tx - 30, by + 43); tri.lineTo(tx - 12, by + 32); tri.closePath(); g.fill(tri);
    }

    // ------------------------------------------------------------ éléments
    void card(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(44, 41, 50, 225)); g.fillRoundRect(x, y, w, h, 12, 12);
        g.setColor(LINE); g.drawRoundRect(x, y, w, h, 12, 12);
        g.setColor(new Color(255, 255, 255, 18)); g.drawLine(x + 8, y + 1, x + w - 8, y + 1);
    }

    void bar(Graphics2D g, int x, int y, int w, int h, double p) {
        g.setColor(PANEL_DK); g.fillRoundRect(x, y, w, h, h, h);
        g.setPaint(new GradientPaint(x, 0, GOLD_DK, x + w, 0, GOLD_HI)); g.fillRoundRect(x, y, (int) (w * p), h, h, h);
    }

    void slider(Graphics2D g, int x, int y, int w, double p) {
        bar(g, x, y + 6, w, 6, p);
        int kx = x + (int) (w * p);
        g.setColor(GOLD_HI); g.fillOval(kx - 8, y + 1, 16, 16); g.setColor(GOLD_DK); g.drawOval(kx - 8, y + 1, 16, 16);
        g.setFont(f(10, false)); g.setColor(DIM);
        String[] l = {"2 Go", "4 Go", "6 Go", "8 Go"};
        for (int i = 0; i < 4; i++) g.drawString(l[i], x + (int) (w * (i / 3.0)) - (i == 3 ? 24 : i == 0 ? 0 : 12), y + 30);
    }

    void toggle(Graphics2D g, int x, int y, boolean on) {
        g.setColor(on ? GOLD : LINE); g.fillRoundRect(x, y, 44, 22, 22, 22);
        g.setColor(Color.WHITE); g.fillOval(on ? x + 24 : x + 2, y + 2, 18, 18);
    }

    /** Avatar : le skin du joueur une fois connecté ; ici un casque du mod. */
    void head(Graphics2D g, int x, int y, int s) {
        g.setColor(new Color(0x3A3542)); g.fillRoundRect(x, y, s, s, 10, 10);
        pix(g, helmet, x + 6, y + 6, s - 12);
        g.setColor(GOLD); g.drawRoundRect(x, y, s, s, 10, 10);
    }

    void pix(Graphics2D g, BufferedImage im, int x, int y, int s) {
        if (im == null) return;
        Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(im, x, y, s, s, null);
        if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
    }

    void wrap(Graphics2D g, String s, int x, int y, int w, int lh) {
        String line = "";
        for (String word : s.split(" ")) {
            String t = line.isEmpty() ? word : line + " " + word;
            if (g.getFontMetrics().stringWidth(t) > w) { g.drawString(line, x, y); y += lh; line = word; } else line = t;
        }
        g.drawString(line, x, y);
    }

    public static void main(String[] a) throws Exception {
        LauncherUI ui = new LauncherUI();
        if (a.length > 1 && a[0].equals("--shot")) {
            ui.setSize(W, H);
            BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics(); ui.paint(g); g.dispose();
            ImageIO.write(out, "png", new File(a[1]));
            return;
        }
        JFrame fr = new JFrame("Farmoria Launcher");
        fr.setUndecorated(true); fr.setContentPane(ui); fr.pack(); fr.setLocationRelativeTo(null);
        fr.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); fr.setVisible(true);
    }
}
