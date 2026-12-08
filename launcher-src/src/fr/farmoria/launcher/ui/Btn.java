package fr.farmoria.launcher.ui;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/** Bouton dessiné à la main, avec survol animé. Styles : PLAY, PRIMARY, GHOST, ICON, DANGER, LINK. */
public class Btn extends JComponent {

    public enum Style { PLAY, PRIMARY, GHOST, ICON, DANGER, LINK }

    private String text;
    private String sub;
    private BufferedImage icon;
    private String glyph;
    private final Style style;
    private Runnable action;
    private float hover, press;
    private boolean over, down;
    private float pulse;
    private boolean pulsing;
    private final Timer timer;

    public Btn(String text, Style style, Runnable action) {
        this.text = text;
        this.style = style;
        this.action = action;
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setFocusable(false);
        timer = new Timer(16, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                float th = over && isEnabled() ? 1f : 0f;
                float tp = down && isEnabled() ? 1f : 0f;
                hover += (th - hover) * 0.22f;
                press += (tp - press) * 0.35f;
                if (pulsing) pulse += 0.045f;
                if (!pulsing && Math.abs(th - hover) < 0.01f && Math.abs(tp - press) < 0.01f) {
                    hover = th;
                    press = tp;
                    ((Timer) e.getSource()).stop();
                }
                repaint();
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                over = true;
                timer.start();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                over = false;
                down = false;
                timer.start();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                down = true;
                timer.start();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                boolean click = down && over;
                down = false;
                timer.start();
                if (click && isEnabled() && Btn.this.action != null) Btn.this.action.run();
            }
        });
    }

    public Btn icon(BufferedImage im) {
        this.icon = im;
        repaint();
        return this;
    }

    public Btn glyph(String g) {
        this.glyph = g;
        repaint();
        return this;
    }

    public Btn sub(String s) {
        this.sub = s;
        repaint();
        return this;
    }

    public void setText(String t) {
        this.text = t;
        repaint();
    }

    public String getText() {
        return text;
    }

    public void setAction(Runnable r) {
        this.action = r;
    }

    public void setPulsing(boolean p) {
        pulsing = p;
        if (p) timer.start();
        repaint();
    }

    @Override
    public void setEnabled(boolean b) {
        super.setEnabled(b);
        setCursor(Cursor.getPredefinedCursor(b ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = Theme.smooth((Graphics2D) g0.create());
        int w = getWidth(), h = getHeight();
        boolean en = isEnabled();
        switch (style) {
            case PLAY:
                paintPlay(g, w, h, en);
                break;
            case PRIMARY:
            case DANGER: {
                Color base = style == Style.DANGER ? Theme.RED : Theme.GOLD;
                Color top = en ? Theme.mix(base, Color.WHITE, 0.10 + hover * 0.15) : new Color(80, 70, 92);
                Color bot = en ? Theme.mix(style == Style.DANGER ? base : Theme.AMBER, Color.BLACK, 0.05 - hover * 0.05) : new Color(58, 50, 70);
                int dy = (int) (press * 1.5);
                g.setPaint(new GradientPaint(0, 0, top, 0, h, bot));
                g.fillRoundRect(0, dy, w, h - dy, 12, 12);
                g.setColor(new Color(255, 255, 255, en ? 50 : 15));
                g.drawRoundRect(0, dy, w - 1, h - 1 - dy, 12, 12);
                label(g, w, h + dy, en ? (style == Style.DANGER ? Theme.TEXT : Theme.INK) : Theme.TEXT_FAINT, Theme.bold(14f));
                break;
            }
            case GHOST: {
                g.setColor(new Color(255, 255, 255, (int) (14 + hover * 22 + press * 10)));
                g.fillRoundRect(0, 0, w, h, 12, 12);
                g.setColor(new Color(255, 255, 255, (int) (34 + hover * 40)));
                g.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
                label(g, w, h, en ? Theme.TEXT : Theme.TEXT_FAINT, Theme.medium(13f));
                break;
            }
            case ICON: {
                if (hover > 0.01f) {
                    Color c = "✕".equals(glyph) ? Theme.RED : Color.WHITE;
                    g.setColor(Theme.alpha(c, ("✕".equals(glyph) ? 0.9 : 0.12) * hover));
                    g.fillRect(0, 0, w, h);
                }
                label(g, w, h, Theme.mix(Theme.TEXT_DIM, Color.WHITE, hover), Theme.medium(15f));
                break;
            }
            case LINK: {
                label(g, w, h, Theme.mix(Theme.TEXT_DIM, Theme.GOLD, hover), Theme.medium(12.5f));
                break;
            }
        }
        g.dispose();
    }

    private void label(Graphics2D g, int w, int h, Color c, Font f) {
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        int iw = icon != null ? 18 : 0;
        int gw = glyph != null && !"✕".equals(glyph) && !"—".equals(glyph) ? fm.stringWidth(glyph) : 0;
        String t = text == null ? "" : text;
        int tw = fm.stringWidth(t);
        int gap = (iw > 0 || gw > 0) && tw > 0 ? 8 : 0;
        int total = iw + gw + gap + tw;
        int x = (w - total) / 2;
        int base = (h + fm.getAscent() - fm.getDescent()) / 2;
        if (icon != null) {
            g.drawImage(icon, x, (h - 18) / 2, 18, 18, null);
            x += iw;
        }
        if (glyph != null) {
            g.setColor(c);
            if ("✕".equals(glyph) || "—".equals(glyph)) {
                vector(g, glyph, w / 2, h / 2, c);
            } else {
                g.drawString(glyph, x, base);
            }
            x += gw;
        }
        x += gap;
        if (tw > 0) Theme.text(g, t, x, base, c);
    }

    /** Croix et tiret dessinés (indépendants de la police). */
    static void vector(Graphics2D g, String glyph, int cx, int cy, Color c) {
        g.setColor(c);
        g.setStroke(new java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        if ("✕".equals(glyph)) {
            g.drawLine(cx - 5, cy - 5, cx + 5, cy + 5);
            g.drawLine(cx + 5, cy - 5, cx - 5, cy + 5);
        } else {
            g.drawLine(cx - 6, cy, cx + 6, cy);
        }
    }

    private void paintPlay(Graphics2D g, int w, int h, boolean en) {
        int dy = (int) (press * 2);
        // halo
        if (en) {
            float glow = 0.35f + 0.25f * hover + (pulsing ? 0.15f * (float) Math.sin(pulse) + 0.15f : 0f);
            g.setPaint(new RadialGradientPaint(w / 2f, h / 2f, w * 0.62f,
                    new float[]{0f, 1f}, new Color[]{Theme.alpha(Theme.GREEN_LIGHT, glow), new Color(0, 0, 0, 0)}));
            g.fillRect(0, 0, w, h);
        }
        int m = 6;
        int bw = w - m * 2, bh = h - m * 2 - 4;
        Color top = en ? Theme.mix(new Color(0x76D84A), Color.WHITE, hover * 0.12) : new Color(0x5A625A);
        Color bot = en ? Theme.mix(new Color(0x3C9A25), new Color(0x4DB12F), hover) : new Color(0x3E453E);
        Color edge = en ? new Color(0x1F5C12) : new Color(0x2A302A);
        // épaisseur (bord du bas)
        g.setColor(edge);
        g.fillRoundRect(m, m + 4, bw, bh, 16, 16);
        g.setPaint(new GradientPaint(0, m + dy, top, 0, m + dy + bh, bot));
        g.fillRoundRect(m, m + dy, bw, bh, 16, 16);
        // reflet
        g.setPaint(new GradientPaint(0, m + dy, new Color(255, 255, 255, en ? 70 : 20), 0, m + dy + bh / 2, new Color(255, 255, 255, 0)));
        g.fillRoundRect(m + 2, m + dy + 2, bw - 4, bh / 2, 14, 14);
        g.setColor(new Color(255, 255, 255, en ? 60 : 20));
        g.drawRoundRect(m, m + dy, bw - 1, bh - 1, 16, 16);
        // texte
        g.setFont(Theme.black(sub != null ? 26f : 28f));
        FontMetrics fm = g.getFontMetrics();
        String t = text;
        int tx = m + (bw - fm.stringWidth(t)) / 2;
        int cy = m + dy + bh / 2 - (sub != null ? 7 : 0);
        int ty = cy + (fm.getAscent() - fm.getDescent()) / 2;
        g.setColor(new Color(0, 0, 0, 90));
        g.drawString(t, tx, ty + 2);
        g.setColor(en ? Color.WHITE : Theme.TEXT_FAINT);
        g.drawString(t, tx, ty);
        if (sub != null) {
            g.setFont(Theme.medium(11.5f));
            FontMetrics f2 = g.getFontMetrics();
            g.setColor(en ? new Color(236, 255, 226, 220) : Theme.TEXT_FAINT);
            g.drawString(sub, m + (bw - f2.stringWidth(sub)) / 2, ty + 18);
        }
    }

    public void click() {
        if (isEnabled() && action != null) action.run();
    }

    public static Runnable run(final ActionListener l) {
        return new Runnable() {
            @Override
            public void run() {
                l.actionPerformed(null);
            }
        };
    }
}
