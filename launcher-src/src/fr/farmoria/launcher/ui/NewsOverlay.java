package fr.farmoria.launcher.ui;

import fr.farmoria.launcher.RemoteConfig;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;

/** Toutes les nouveautés, en entier. */
class NewsOverlay extends Overlay {

    NewsOverlay(LauncherFrame f) {
        super("Nouveautés", 680, 560);
        java.util.List<RemoteConfig.News> items = f.remote != null ? f.remote.news() : new ArrayList<RemoteConfig.News>();
        Items list = new Items(items, cw - 56);
        JScrollPane sp = new JScrollPane(list);
        Widgets.style(sp);
        sp.setBounds(28, 66, cw - 44, ch - 140);
        card.add(sp);
        Btn ok = new Btn("Fermer", Btn.Style.PRIMARY, new Runnable() {
            @Override
            public void run() {
                close();
            }
        });
        ok.setBounds(cw - 28 - 140, ch - 62, 140, 42);
        card.add(ok);
        Btn gh = new Btn("Voir le projet sur GitHub", Btn.Style.LINK, new Runnable() {
            @Override
            public void run() {
                LauncherFrame.open(fr.farmoria.launcher.Config.REPO_PAGE);
            }
        });
        gh.setBounds(20, ch - 62, 220, 42);
        card.add(gh);
    }

    static String iconFor(String tag) {
        if (tag == null) return "it_guide_book.png";
        if (tag.equals("farm")) return "it_golden_wheat.png";
        if (tag.equals("mine")) return "it_ascendant_pickaxe_t5.png";
        if (tag.equals("outil")) return "it_hammer_endium.png";
        if (tag.equals("monde")) return "it_seed_void_berry.png";
        if (tag.equals("quete")) return "it_crystal_carrot.png";
        return "it_guide_book.png";
    }

    private static class Items extends JComponent {
        private final java.util.List<RemoteConfig.News> items;
        private final int width;

        Items(java.util.List<RemoteConfig.News> items, int width) {
            this.items = items;
            this.width = width;
            setPreferredSize(new Dimension(width, measure()));
        }

        private int measure() {
            Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
            int y = 0;
            for (RemoteConfig.News n : items) y += height(g, n) + 12;
            g.dispose();
            return Math.max(60, y);
        }

        private int height(Graphics2D g, RemoteConfig.News n) {
            g.setFont(Theme.regular(13.5f));
            int lines = n.text == null ? 0 : Theme.wrap(n.text, g.getFontMetrics(), width - 100).size();
            return 64 + lines * 20;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Theme.smooth((Graphics2D) g0.create());
            int y = 0;
            if (items.isEmpty()) {
                g.setFont(Theme.regular(14f));
                g.setColor(Theme.TEXT_DIM);
                g.drawString("Les nouveautés du mod s'afficheront ici à chaque mise à jour.", 0, 30);
            }
            for (RemoteConfig.News n : items) {
                int h = height(g, n);
                g.setColor(new Color(255, 255, 255, 10));
                g.fillRoundRect(0, y, width - 8, h, 16, 16);
                g.setColor(new Color(255, 255, 255, 24));
                g.drawRoundRect(0, y, width - 9, h - 1, 16, 16);
                g.setColor(Theme.alpha(Theme.GOLD, 0.12));
                g.fillRoundRect(16, y + 16, 48, 48, 12, 12);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(Theme.image(iconFor(n.tag)), 24, y + 24, 32, 32, null);
                g.setFont(Theme.medium(12f));
                g.setColor(Theme.GOLD);
                g.drawString(n.date == null ? "" : n.date, 80, y + 30);
                g.setFont(Theme.semibold(16f));
                Theme.text(g, n.title, 80, y + 52, Theme.TEXT);
                if (n.text != null) {
                    g.setFont(Theme.regular(13.5f));
                    g.setColor(Theme.TEXT_DIM);
                    int ly = y + 76;
                    for (String l : Theme.wrap(n.text, g.getFontMetrics(), width - 100)) {
                        g.drawString(l, 80, ly);
                        ly += 20;
                    }
                }
                y += h + 12;
            }
            g.dispose();
        }
    }
}
