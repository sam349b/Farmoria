package fr.farmoria.launcher.ui;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;

/**
 * Journal du jeu. Minecraft 1.8.9 écrit ses logs en XML (log4j) : on les remet en lignes lisibles
 * « [heure] [niveau] message ».
 */
class ConsoleView {

    interface Listener {
        void appended(String line);

        void cleared();
    }

    private final List<String> lines = new ArrayList<String>();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private StringBuilder cdata;
    private String level = "INFO", time = "";

    synchronized List<String> snapshot() {
        return new ArrayList<String>(lines);
    }

    synchronized void addListener(Listener l) {
        listeners.add(l);
    }

    synchronized void removeListener(Listener l) {
        listeners.remove(l);
    }

    void clear() {
        final List<Listener> ls;
        synchronized (this) {
            lines.clear();
            ls = new ArrayList<Listener>(listeners);
        }
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                for (Listener l : ls) l.cleared();
            }
        });
    }

    void append(final String s) {
        final List<Listener> ls;
        synchronized (this) {
            lines.add(s);
            if (lines.size() > 5000) lines.remove(0);
            ls = new ArrayList<Listener>(listeners);
        }
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                for (Listener l : ls) l.appended(s);
            }
        });
    }

    /** Reçoit une ligne brute du jeu. */
    void feed(String raw) {
        String s = raw;
        if (cdata != null) {
            int end = s.indexOf("]]>");
            if (end >= 0) {
                cdata.append('\n').append(s.substring(0, end));
                emit(cdata.toString());
                cdata = null;
            } else {
                cdata.append('\n').append(s);
            }
            return;
        }
        String t = s.trim();
        if (t.startsWith("<log4j:Event")) {
            level = attr(t, "level", "INFO");
            String ts = attr(t, "timestamp", null);
            if (ts != null) {
                try {
                    time = new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date(Long.parseLong(ts)));
                } catch (NumberFormatException e) {
                    time = "";
                }
            }
            return;
        }
        int start = t.indexOf("<![CDATA[");
        if (start >= 0) {
            String rest = t.substring(start + 9);
            int end = rest.indexOf("]]>");
            if (end >= 0) {
                emit(rest.substring(0, end));
            } else {
                cdata = new StringBuilder(rest);
            }
            return;
        }
        if (t.startsWith("<") && t.endsWith(">")) return;   // balises XML
        if (!t.isEmpty()) append(s);
    }

    private void emit(String msg) {
        for (String l : msg.split("\n")) {
            if (l.trim().isEmpty()) continue;
            append("[" + time + "] [" + level + "] " + l);
        }
    }

    private static String attr(String tag, String name, String def) {
        int i = tag.indexOf(name + "=\"");
        if (i < 0) return def;
        int s = i + name.length() + 2;
        int e = tag.indexOf('"', s);
        return e < 0 ? def : tag.substring(s, e);
    }
}
