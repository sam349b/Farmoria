package fr.farmoria.launcher.ui;

import fr.farmoria.launcher.Account;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Choix du compte actif, ajout et retrait de comptes. */
class AccountsOverlay extends Overlay {

    private final LauncherFrame f;
    private final Map<String, BufferedImage> heads = new HashMap<String, BufferedImage>();

    AccountsOverlay(final LauncherFrame frame) {
        super("Comptes", 440, 206 + Math.min(8, frame.accounts.accounts.size()) * 64);
        this.f = frame;
        final List<Account> list = frame.accounts.accounts;
        int y = 66;
        for (int i = 0; i < Math.min(8, list.size()); i++) {
            final Account a = list.get(i);
            Row r = new Row(a, i == 0);
            r.setBounds(24, y, cw - 48, 56);
            card.add(r);
            y += 64;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final BufferedImage h = f.loadHead(a);
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            heads.put(a.uuid, h);
                            card.repaint();
                        }
                    });
                }
            }).start();
        }
        Btn add = new Btn("+  Ajouter un compte Microsoft", Btn.Style.GHOST, new Runnable() {
            @Override
            public void run() {
                close();
                new LoginOverlay(f).open(f.root());
            }
        });
        add.setBounds(24, y + 6, cw - 48, 44);
        card.add(add);
        Btn off = new Btn("+  Jouer sans compte (pseudo)", Btn.Style.GHOST, new Runnable() {
            @Override
            public void run() {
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
                Account a = Account.makeOffline(pseudo);
                f.accounts.put(a);
                f.refreshAccount();
                f.accountChanged();
                close();
            }
        });
        off.setBounds(24, y + 56, cw - 48, 44);
        card.add(off);
    }

    private class Row extends JComponent {
        private final Account a;
        private final boolean active;
        private boolean over, overX;

        Row(final Account a, boolean active) {
            this.a = a;
            this.active = active;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    overX = false;
                    repaint();
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    boolean x = e.getX() > getWidth() - 44;
                    if (x != overX) {
                        overX = x;
                        repaint();
                    }
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (e.getX() > getWidth() - 44) {
                        f.accounts.remove(a);
                    } else {
                        f.accounts.select(a);
                    }
                    f.refreshAccount();
                    if (f.accounts.active() != null) f.accountChanged();
                    close();
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            int w = getWidth(), h = getHeight();
            g.setColor(new Color(255, 255, 255, active ? 26 : over ? 18 : 8));
            g.fillRoundRect(0, 0, w, h, 14, 14);
            if (active) {
                g.setColor(Theme.alpha(Theme.GOLD, 0.6));
                g.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
            }
            LauncherFrame.drawHead(g, heads.get(a.uuid), 12, 10, 36);
            g.setFont(Theme.semibold(15f));
            Theme.text(g, a.name, 60, 26, Theme.TEXT);
            g.setFont(Theme.regular(12f));
            g.setColor(active ? Theme.GOLD : Theme.TEXT_FAINT);
            g.drawString(active ? "Compte actif" : "Cliquer pour utiliser ce compte", 60, 43);
            Btn.vector(g, "✕", w - 24, h / 2, overX ? Theme.RED : Theme.TEXT_FAINT);
            g.dispose();
        }
    }
}
