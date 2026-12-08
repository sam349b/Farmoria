package fr.farmoria.launcher.ui;

import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.text.BadLocationException;
import java.awt.Color;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.File;

/** Console : journal du jeu en direct. */
class ConsoleOverlay extends Overlay {

    private final JTextArea area = new JTextArea();
    private final ConsoleView.Listener listener;

    ConsoleOverlay(final LauncherFrame f) {
        super("Console du jeu", 940, 560);
        area.setEditable(false);
        area.setOpaque(true);
        area.setBackground(new Color(0x0E0A1A));
        area.setForeground(new Color(0xC9D4C4));
        area.setCaretColor(Theme.GOLD);
        area.setSelectionColor(Theme.alpha(Theme.AMBER, 0.45));
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setLineWrap(true);
        area.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));
        StringBuilder sb = new StringBuilder();
        for (String l : f.console.snapshot()) sb.append(l).append('\n');
        if (sb.length() == 0) sb.append("Rien pour l'instant : le journal du jeu s'affichera ici quand tu lanceras Farmoria.\n");
        area.setText(sb.toString());
        JScrollPane sp = new JScrollPane(area);
        Widgets.style(sp);
        sp.setBorder(javax.swing.BorderFactory.createLineBorder(new Color(255, 255, 255, 25)));
        sp.setBounds(28, 64, cw - 56, ch - 140);
        card.add(sp);
        area.setCaretPosition(area.getDocument().getLength());

        listener = new ConsoleView.Listener() {
            @Override
            public void appended(String line) {
                try {
                    area.getDocument().insertString(area.getDocument().getLength(), line + "\n", null);
                    if (area.getDocument().getLength() > 600000) area.getDocument().remove(0, 100000);
                } catch (BadLocationException ignored) {
                }
                area.setCaretPosition(area.getDocument().getLength());
            }

            @Override
            public void cleared() {
                area.setText("");
            }
        };
        f.console.addListener(listener);
        onClosed(new Runnable() {
            @Override
            public void run() {
                f.console.removeListener(listener);
            }
        });

        Btn copy = new Btn("Copier tout", Btn.Style.GHOST, new Runnable() {
            @Override
            public void run() {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(area.getText()), null);
            }
        });
        copy.setBounds(28, ch - 62, 150, 40);
        card.add(copy);
        Btn logs = new Btn("Dossier des journaux", Btn.Style.GHOST, new Runnable() {
            @Override
            public void run() {
                LauncherFrame.openFolder(new File(f.dir, "logs"));
            }
        });
        logs.setBounds(188, ch - 62, 200, 40);
        card.add(logs);
        Btn ok = new Btn("Fermer", Btn.Style.PRIMARY, new Runnable() {
            @Override
            public void run() {
                close();
            }
        });
        ok.setBounds(cw - 28 - 140, ch - 62, 140, 40);
        card.add(ok);
    }
}
