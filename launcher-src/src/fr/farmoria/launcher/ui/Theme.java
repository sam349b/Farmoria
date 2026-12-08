package fr.farmoria.launcher.ui;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Couleurs, polices et petites aides de dessin. */
public final class Theme {

    public static final Color BG = new Color(0x120C22);
    public static final Color GLASS = new Color(22, 14, 40, 178);
    public static final Color GLASS_LIGHT = new Color(255, 255, 255, 18);
    public static final Color BORDER = new Color(255, 255, 255, 30);
    public static final Color TEXT = new Color(0xFFF4E2);
    public static final Color TEXT_DIM = new Color(0xD3C2D6);
    public static final Color TEXT_FAINT = new Color(0x9A87A6);
    public static final Color GREEN = new Color(0x5BBF3A);
    public static final Color GREEN_DARK = new Color(0x2F7D1F);
    public static final Color GREEN_LIGHT = new Color(0x8BE35F);
    public static final Color GOLD = new Color(0xFFC44D);
    public static final Color AMBER = new Color(0xFF8E3C);
    public static final Color PINK = new Color(0xF07A6A);
    public static final Color INK = new Color(0x2A1404);
    public static final Color CARD = new Color(0x1B1230);
    public static final Color GOLD_DARK = new Color(0xC7861B);
    public static final Color RED = new Color(0xE5564B);
    public static final Color BLUE = new Color(0x5AA9E6);

    private static Font regular, medium, semibold, bold, black;
    private static final Map<String, BufferedImage> IMAGES = new HashMap<String, BufferedImage>();

    private Theme() {
    }

    public static void init() {
        regular = load("Inter-Regular.otf", new Font("SansSerif", Font.PLAIN, 12));
        medium = load("Inter-Medium.otf", regular);
        semibold = load("Inter-SemiBold.otf", regular.deriveFont(Font.BOLD));
        bold = load("Inter-Bold.otf", semibold);
        black = load("InterDisplay-Black.otf", bold);
    }

    private static Font load(String name, Font fallback) {
        try {
            InputStream in = Theme.class.getResourceAsStream("/fr/farmoria/launcher/fonts/" + name);
            Font f = Font.createFont(Font.TRUETYPE_FONT, in);
            in.close();
            return f;
        } catch (Exception e) {
            return fallback;
        }
    }

    public static Font regular(float size) {
        return regular.deriveFont(size);
    }

    public static Font medium(float size) {
        return medium.deriveFont(size);
    }

    public static Font semibold(float size) {
        return semibold.deriveFont(size);
    }

    public static Font bold(float size) {
        return bold.deriveFont(size);
    }

    public static Font black(float size) {
        return black.deriveFont(size);
    }

    public static synchronized BufferedImage image(String name) {
        BufferedImage im = IMAGES.get(name);
        if (im == null) {
            try {
                InputStream in = Theme.class.getResourceAsStream("/fr/farmoria/launcher/img/" + name);
                im = ImageIO.read(in);
                in.close();
            } catch (Exception e) {
                im = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            }
            IMAGES.put(name, im);
        }
        return im;
    }

    public static Graphics2D smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    public static Color alpha(Color c, double a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.max(0, Math.min(255, c.getAlpha() * a)));
    }

    public static Color mix(Color a, Color b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                (int) (a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    /** Panneau « verre » arrondi avec liseré clair. */
    public static void glass(Graphics2D g, int x, int y, int w, int h, int r) {
        g.setColor(GLASS);
        g.fillRoundRect(x, y, w, h, r, r);
        g.setPaint(new GradientPaint(0, y, new Color(255, 255, 255, 16), 0, y + h, new Color(255, 255, 255, 0)));
        g.fillRoundRect(x, y, w, h, r, r);
        g.setColor(BORDER);
        g.drawRoundRect(x, y, w - 1, h - 1, r, r);
    }

    public static void text(Graphics2D g, String s, int x, int y, Color c) {
        g.setColor(new Color(0, 0, 0, 90));
        g.drawString(s, x, y + 1);
        g.setColor(c);
        g.drawString(s, x, y);
    }

    public static void centered(Graphics2D g, String s, int cx, int cy, Color c) {
        FontMetrics fm = g.getFontMetrics();
        int x = cx - fm.stringWidth(s) / 2;
        int y = cy + (fm.getAscent() - fm.getDescent()) / 2;
        text(g, s, x, y, c);
    }

    public static void image(Graphics2D g, BufferedImage im, int x, int y, int w, int h, float alpha) {
        java.awt.Composite old = g.getComposite();
        if (alpha < 1f) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g.drawImage(im, x, y, w, h, null);
        g.setComposite(old);
    }

    /** Découpe un texte en lignes qui tiennent dans la largeur donnée. */
    public static java.util.List<String> wrap(String s, FontMetrics fm, int width) {
        java.util.List<String> lines = new java.util.ArrayList<String>();
        for (String para : s.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String t = line.length() == 0 ? word : line + " " + word;
                if (fm.stringWidth(t) > width && line.length() > 0) {
                    lines.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(t);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }
}
