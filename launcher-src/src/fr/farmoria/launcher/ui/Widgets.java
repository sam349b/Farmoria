package fr.farmoria.launcher.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;

/** Petits composants : interrupteur, curseur de RAM, champ de texte, barre de défilement, roue d'attente. */
public final class Widgets {

    private Widgets() {
    }

    public interface Changed {
        void changed();
    }

    /** Interrupteur on/off avec libellé. */
    public static class Toggle extends JComponent {
        private boolean on;
        private float anim;
        private final String label;
        private String hint;
        private Changed listener;
        private final Timer t;

        public Toggle(String label, String hint, boolean on) {
            this.label = label;
            this.hint = hint;
            this.on = on;
            this.anim = on ? 1 : 0;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            t = new Timer(16, new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    float target = Toggle.this.on ? 1 : 0;
                    anim += (target - anim) * 0.3f;
                    if (Math.abs(target - anim) < 0.01f) {
                        anim = target;
                        t.stop();
                    }
                    repaint();
                }
            });
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    Toggle.this.on = !Toggle.this.on;
                    t.start();
                    if (listener != null) listener.changed();
                }
            });
        }

        public boolean isOn() {
            return on;
        }

        public void setHint(String h) {
            hint = h;
            repaint();
        }

        public void setOn(boolean v) {
            if (on == v) return;
            on = v;
            t.start();
        }

        public void onChange(Changed c) {
            listener = c;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            int h = getHeight();
            g.setFont(Theme.medium(13.5f));
            FontMetrics fm = g.getFontMetrics();
            int ty = hint != null ? h / 2 - 3 : (h + fm.getAscent() - fm.getDescent()) / 2;
            Theme.text(g, label, 0, ty, Theme.TEXT);
            if (hint != null) {
                g.setFont(Theme.regular(11.5f));
                g.setColor(Theme.TEXT_FAINT);
                g.drawString(hint, 0, ty + 17);
            }
            int sw = 42, sh = 24;
            int sx = getWidth() - sw, sy = (h - sh) / 2;
            g.setColor(Theme.mix(new Color(255, 255, 255, 40), Theme.GOLD, anim));
            g.fillRoundRect(sx, sy, sw, sh, sh, sh);
            int kx = (int) (sx + 3 + anim * (sw - sh));
            g.setColor(new Color(0, 0, 0, 60));
            g.fillOval(kx, sy + 4, sh - 6, sh - 6);
            g.setColor(Color.WHITE);
            g.fillOval(kx, sy + 3, sh - 6, sh - 6);
            g.dispose();
        }
    }

    /** Curseur de mémoire (en Go). */
    public static class RamSlider extends JComponent {
        private final int min, max;
        private int value;
        private Changed listener;
        private boolean drag;

        public RamSlider(int minMo, int maxMo, int valueMo) {
            this.min = minMo;
            this.max = Math.max(minMo + 512, maxMo);
            this.value = Math.max(min, Math.min(this.max, valueMo));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    drag = true;
                    set(e.getX());
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    set(e.getX());
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    drag = false;
                    repaint();
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private void set(int x) {
            int left = 8, right = getWidth() - 8;
            double t = Math.max(0, Math.min(1, (x - left) / (double) (right - left)));
            int v = (int) Math.round((min + t * (max - min)) / 512.0) * 512;
            v = Math.max(min, Math.min(max, v));
            if (v != value) {
                value = v;
                if (listener != null) listener.changed();
            }
            repaint();
        }

        public int value() {
            return value;
        }

        public void onChange(Changed c) {
            listener = c;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            int w = getWidth(), h = getHeight();
            int left = 8, right = w - 8, cy = 21;
            double t = (value - min) / (double) (max - min);
            int kx = (int) (left + t * (right - left));
            g.setColor(new Color(255, 255, 255, 36));
            g.fillRoundRect(left, cy - 3, right - left, 6, 6, 6);
            g.setPaint(new GradientPaint(left, 0, Theme.AMBER, kx, 0, Theme.GOLD));
            g.fillRoundRect(left, cy - 3, Math.max(6, kx - left), 6, 6, 6);
            // graduations en Go
            g.setFont(Theme.regular(10.5f));
            for (int go = (min + 1023) / 1024; go * 1024 <= max; go++) {
                int x = (int) (left + (go * 1024 - min) / (double) (max - min) * (right - left));
                g.setColor(new Color(255, 255, 255, 50));
                g.fillRect(x, cy + 7, 1, 4);
                String s = go + "";
                g.setColor(Theme.TEXT_FAINT);
                g.drawString(s + (go == (min + 1023) / 1024 ? " Go" : ""), x - g.getFontMetrics().stringWidth(s) / 2, cy + 24);
            }
            int r = drag ? 10 : 9;
            g.setColor(new Color(0, 0, 0, 70));
            g.fillOval(kx - r, cy - r + 2, r * 2, r * 2);
            g.setColor(Color.WHITE);
            g.fillOval(kx - r, cy - r, r * 2, r * 2);
            g.setColor(Theme.AMBER);
            g.fillOval(kx - 4, cy - 4, 8, 8);
            g.dispose();
        }
    }

    public static JTextField field(String value) {
        JTextField f = new JTextField(value) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = Theme.smooth((Graphics2D) g0.create());
                g.setColor(new Color(0, 0, 0, 90));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g.setColor(isFocusOwner() ? Theme.alpha(Theme.GOLD, 0.8) : new Color(255, 255, 255, 40));
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g.dispose();
                super.paintComponent(g0);
            }
        };
        f.setOpaque(false);
        f.setForeground(Theme.TEXT);
        f.setCaretColor(Theme.GOLD);
        f.setSelectionColor(Theme.alpha(Theme.AMBER, 0.5));
        f.setFont(Theme.regular(13f));
        f.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        return f;
    }

    /** Barre de défilement fine et discrète. */
    public static void style(JScrollPane sp) {
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getVerticalScrollBar().setUnitIncrement(18);
        sp.getVerticalScrollBar().setOpaque(false);
        sp.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        sp.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
            }

            @Override
            protected void paintThumb(Graphics g0, JComponent c, Rectangle r) {
                if (r.isEmpty()) return;
                Graphics2D g = Theme.smooth((Graphics2D) g0.create());
                g.setColor(new Color(255, 255, 255, isDragging ? 110 : 60));
                g.fillRoundRect(r.x + 1, r.y, r.width - 2, r.height, 6, 6);
                g.dispose();
            }

            @Override
            protected JButton createDecreaseButton(int o) {
                return zero();
            }

            @Override
            protected JButton createIncreaseButton(int o) {
                return zero();
            }

            private JButton zero() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }
        });
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JScrollBar vb = sp.getVerticalScrollBar();
        vb.setBackground(new Color(0, 0, 0, 0));
    }

    /** Roue d'attente animée. */
    public static class Spinner extends JComponent {
        private float a;
        private final Timer t;

        public Spinner() {
            t = new Timer(16, new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    a += 6f;
                    repaint();
                }
            });
        }

        @Override
        public void addNotify() {
            super.addNotify();
            t.start();
        }

        @Override
        public void removeNotify() {
            t.stop();
            super.removeNotify();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            if (!isShowing()) return;
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            int s = Math.min(getWidth(), getHeight()) - 4;
            g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(255, 255, 255, 30));
            g.drawOval(2, 2, s, s);
            g.setColor(Theme.GOLD);
            g.draw(new Arc2D.Double(2, 2, s, s, -a, 100 + 40 * Math.sin(a / 40.0), Arc2D.OPEN));
            g.dispose();
        }
    }
}
