package fr.farmoria.launcher.ui;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Fenêtre flottante dans le launcher : voile sombre + carte centrée, avec fondu. */
public class Overlay extends JPanel {

    protected final JPanel card;
    protected final int cw, ch;
    private float alpha;
    private boolean closing;
    private Runnable onClosed;
    private final Timer fade;
    private final String title;
    private boolean closeOnScrim = true;

    public Overlay(String title, int cw, int ch) {
        super(null);
        this.title = title;
        this.cw = cw;
        this.ch = ch;
        setOpaque(false);
        card = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = Theme.smooth((Graphics2D) g0.create());
                g.setColor(new Color(0, 0, 0, 90));
                g.fillRoundRect(4, 8, getWidth() - 8, getHeight() - 8, 22, 22);
                g.setColor(Theme.CARD);
                g.fillRoundRect(0, 0, getWidth(), getHeight() - 4, 20, 20);
                g.setColor(new Color(255, 255, 255, 26));
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 5, 20, 20);
                if (Overlay.this.title != null) {
                    g.setPaint(new java.awt.GradientPaint(0, 0, Theme.GOLD, 0, 0 + 60, Theme.alpha(Theme.GOLD, 0)));
                    g.fillRoundRect(0, 0, getWidth(), 3, 3, 3);
                    g.setFont(Theme.bold(20f));
                    Theme.text(g, Overlay.this.title, 28, 44, Theme.TEXT);
                }
                g.dispose();
            }
        };
        card.setOpaque(false);
        add(card);
        Btn close = new Btn(null, Btn.Style.ICON, new Runnable() {
            @Override
            public void run() {
                close();
            }
        }).glyph("✕");
        close.setBounds(cw - 50, 14, 34, 30);
        card.add(close);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (closeOnScrim && !card.getBounds().contains(e.getPoint())) close();
            }
        });
        fade = new Timer(16, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                alpha += closing ? -0.12f : 0.12f;
                if (alpha >= 1f) {
                    alpha = 1f;
                    fade.stop();
                }
                if (alpha <= 0f) {
                    alpha = 0f;
                    fade.stop();
                    if (getParent() != null) {
                        JComponent p = (JComponent) getParent();
                        p.remove(Overlay.this);
                        p.repaint();
                    }
                    if (onClosed != null) onClosed.run();
                    return;
                }
                layoutCard();
                repaint();
            }
        });
    }

    public void setCloseOnScrim(boolean b) {
        closeOnScrim = b;
    }

    public void onClosed(Runnable r) {
        onClosed = r;
    }

    public void open(JComponent parent) {
        setBounds(0, 0, parent.getWidth(), parent.getHeight());
        if (parent instanceof javax.swing.JLayeredPane) {
            ((javax.swing.JLayeredPane) parent).add(this, javax.swing.JLayeredPane.MODAL_LAYER);
        } else {
            parent.add(this, 0);
        }
        alpha = 0;
        closing = false;
        layoutCard();
        fade.start();
    }

    public void close() {
        closing = true;
        fade.start();
    }

    private void layoutCard() {
        float e = 1 - (1 - alpha) * (1 - alpha);
        int y = (getHeight() - ch) / 2 + (int) ((1 - e) * 24);
        card.setBounds((getWidth() - cw) / 2, y, cw, ch);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(new Color(8, 4, 18, (int) (175 * alpha)));
        g.fillRect(0, 0, getWidth(), getHeight());
        g.dispose();
    }

    @Override
    protected void paintChildren(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
        super.paintChildren(g);
        g.dispose();
    }
}
