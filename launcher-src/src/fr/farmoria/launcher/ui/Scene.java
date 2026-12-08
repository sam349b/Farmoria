package fr.farmoria.launcher.ui;

import javax.swing.JComponent;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.Transparency;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Random;

/**
 * Décor animé : coucher de soleil en pixel-art (4 couches en parallaxe qui suivent la souris),
 * pales du moulin qui tournent et poussières dorées qui s'élèvent du champ de blé.
 */
public class Scene extends JComponent {

    static final int SCALE = 4;
    private static final String[] LAYERS = {"p_ciel.png", "p_loin.png", "p_milieu.png", "p_ble.png"};
    private static final float[] DEPTH = {6f, 14f, 28f, 56f};
    private static final int MILL_X = 210, MILL_Y = 108;

    private final BufferedImage[] layers = new BufferedImage[LAYERS.length];
    private final BufferedImage blades;
    private float mouse, mouseTarget, mouseY, mouseYTarget;
    private double mill;
    private final Mote[] motes = new Mote[70];
    private final Random rnd = new Random();
    private int frame;

    private static class Mote {
        float x, y, vy, sway, phase, size, life, max;
        boolean firefly;
    }

    public Scene() {
        GraphicsConfiguration gc = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
        for (int i = 0; i < LAYERS.length; i++) layers[i] = upscale(gc, Theme.image(LAYERS[i]), SCALE);
        blades = upscale(gc, Theme.image("p_pales.png"), SCALE);
        for (int i = 0; i < motes.length; i++) {
            motes[i] = new Mote();
            spawn(motes[i], true);
        }
        setOpaque(true);
    }

    private static BufferedImage upscale(GraphicsConfiguration gc, BufferedImage src, int s) {
        BufferedImage out = gc.createCompatibleImage(src.getWidth() * s, src.getHeight() * s, Transparency.TRANSLUCENT);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(src, 0, 0, src.getWidth() * s, src.getHeight() * s, null);
        g.dispose();
        return out;
    }

    private void spawn(Mote m, boolean anywhere) {
        int w = Math.max(1, getWidth() > 0 ? getWidth() : 1200), h = getHeight() > 0 ? getHeight() : 700;
        m.firefly = rnd.nextFloat() < 0.25f;
        m.x = rnd.nextFloat() * w;
        m.y = anywhere ? h * (0.35f + rnd.nextFloat() * 0.65f) : h * (0.78f + rnd.nextFloat() * 0.22f);
        m.vy = m.firefly ? 0.10f + rnd.nextFloat() * 0.15f : 0.25f + rnd.nextFloat() * 0.55f;
        m.sway = 6 + rnd.nextFloat() * 14;
        m.phase = rnd.nextFloat() * 6.28f;
        m.size = m.firefly ? 4 : (rnd.nextFloat() < 0.7f ? 4 : 8);
        m.max = 200 + rnd.nextFloat() * 400;
        m.life = anywhere ? rnd.nextFloat() * m.max : 0;
    }

    /** Position de la souris dans la fenêtre (-1..1), pour la parallaxe. */
    public void look(float nx, float ny) {
        mouseTarget = Math.max(-1, Math.min(1, nx));
        mouseYTarget = Math.max(-1, Math.min(1, ny));
    }

    /** Avance l'animation d'une image (appelé ~30 fois par seconde). */
    public void tick() {
        frame++;
        mouse += (mouseTarget - mouse) * 0.06f;
        mouseY += (mouseYTarget - mouseY) * 0.06f;
        mill += 0.012;
        for (Mote m : motes) {
            m.life += 1;
            m.y -= m.vy;
            m.phase += 0.03f;
            if (m.life > m.max || m.y < getHeight() * 0.15f) spawn(m, false);
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        int w = getWidth(), h = getHeight();
        for (int i = 0; i < layers.length; i++) {
            BufferedImage im = layers[i];
            int base = (w - im.getWidth()) / 2;
            int ox = Math.round(base - mouse * DEPTH[i]);
            int oy = Math.round(-mouseY * DEPTH[i] * 0.25f) + (h - im.getHeight());
            g.drawImage(im, ox, oy, null);
            if (i == 2) {
                // pales du moulin, accrochées à la couche du milieu
                int cx = ox + MILL_X * SCALE + SCALE / 2, cy = oy + MILL_Y * SCALE + SCALE / 2;
                AffineTransform at = new AffineTransform();
                at.translate(cx, cy);
                at.rotate(mill);
                at.translate(-blades.getWidth() / 2.0, -blades.getHeight() / 2.0);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(blades, at, null);
            }
        }
        // poussières dorées et lucioles (carrés pixel-art)
        for (Mote m : motes) {
            float t = m.life / m.max;
            float a = (float) Math.sin(Math.PI * t);
            if (m.firefly) a *= 0.55f + 0.45f * (float) Math.sin(m.phase * 3);
            if (a <= 0.02f) continue;
            int x = Math.round(m.x + (float) Math.sin(m.phase) * m.sway - mouse * 40);
            int y = Math.round(m.y);
            x -= x % 4;
            y -= y % 4;
            int s = (int) m.size;
            if (m.firefly) {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a * 0.25f));
                g.setColor(new Color(255, 236, 140));
                g.fillRect(x - 4, y - 4, s + 8, s + 8);
            }
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, a * 0.9f)));
            g.setColor(m.firefly ? new Color(255, 246, 170) : new Color(255, 205, 110));
            g.fillRect(x, y, s, s);
        }
        g.dispose();
    }
}
