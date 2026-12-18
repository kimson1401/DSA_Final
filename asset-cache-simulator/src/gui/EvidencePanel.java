package gui;

import benchmark.Metrics;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Locale;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** Bảng số liệu của cache A và B, đọc từ Metrics. */
final class EvidencePanel extends JPanel {
    private static final String[] NAMES = {"", "Requests", "Hit rate", "Hits", "Misses",
        "Evictions", "Fetch cost", "p95 delay", "p95 CPU", "Peak cache", "Capacity"};

    private final JLabel[][] cells = new JLabel[NAMES.length][2];
    private final JLabel verdict = new JLabel();

    EvidencePanel() {
        super(new BorderLayout(0, 14));
        setPreferredSize(new Dimension(240, 400));
        setBackground(Theme.PANEL);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        GridBagConstraints at = new GridBagConstraints();
        at.fill = GridBagConstraints.HORIZONTAL;
        at.insets = new Insets(6, 0, 6, 0);
        for (int r = 0; r < NAMES.length; r++) {
            at.gridy = r;
            at.gridx = 0;
            at.weightx = 0;
            JLabel name = new JLabel(NAMES[r]);
            name.setFont(Theme.font(Font.PLAIN, 12));
            name.setForeground(Theme.MUTED);
            grid.add(name, at);
            at.weightx = 1;
            for (int c = 0; c < 2; c++) {
                at.gridx = c + 1;
                JLabel v = new JLabel("", SwingConstants.RIGHT);
                v.setPreferredSize(new Dimension(72, 17));
                v.setFont(Theme.font(Font.BOLD, 12));
                v.setForeground(Theme.INK);
                cells[r][c] = v;
                grid.add(v, at);
            }
        }
        tip(7, "95% of requests finish within this simulated time: fast read, plus fetch on a miss");
        tip(8, "Real CPU time of access(), measured with System.nanoTime()");
        tip(10, "Recounted after every request by CapacityValidator");
        verdict.setFont(Theme.font(Font.PLAIN, 12));
        verdict.setForeground(Theme.INK);
        verdict.setVerticalAlignment(SwingConstants.TOP);
        add(grid, BorderLayout.NORTH);
        add(verdict, BorderLayout.CENTER);
    }

    private void tip(int row, String text) {
        for (JLabel l : cells[row]) l.setToolTipText(text);
    }

    void update(CachePanel a, CachePanel b) {
        cells[0][0].setText("A " + shortName(a));
        cells[0][1].setText("B " + shortName(b));
        row(1, a, b, m -> String.format(Locale.ROOT, "%,d", m.requests()));
        row(2, a, b, m -> String.format(Locale.ROOT, "%.1f%%", m.hitRate()));
        row(3, a, b, m -> String.format(Locale.ROOT, "%,d", m.hits()));
        row(4, a, b, m -> String.format(Locale.ROOT, "%,d", m.requests() - m.hits()));
        row(5, a, b, m -> String.format(Locale.ROOT, "%,d", m.evictions()));
        row(6, a, b, m -> Theme.cost(m.fetchCost()));
        row(7, a, b, m -> Theme.cost(m.p95DelayMs()));
        row(8, a, b, m -> String.format(Locale.ROOT, "%,d ns", m.p95CpuNanos()));
        row(9, a, b, m -> Theme.size(m.peakBytes()));
        CachePanel[] p = {a, b};
        for (int i = 0; i < 2; i++) {
            boolean ok = p[i].violation() == null;
            cells[10][i].setText(ok ? "OK" : "Broken");
            cells[10][i].setForeground(ok ? Theme.HIT : Theme.EVICT);
        }
        verdict.setText("<html>" + compare(a, b) + "</html>");
    }

    private static String shortName(CachePanel p) {
        return p.policyName().equals("GreedyDual-Size") ? "GDS" : p.policyName();
    }

    private void row(int r, CachePanel a, CachePanel b, Function<Metrics, String> f) {
        cells[r][0].setText(f.apply(a.metrics()));
        cells[r][1].setText(f.apply(b.metrics()));
    }

    private static String compare(CachePanel a, CachePanel b) {
        if (a.violation() != null) return a.violation();
        if (b.violation() != null) return b.violation();
        double ca = a.metrics().fetchCost();
        double cb = b.metrics().fetchCost();
        if (ca == 0 && cb == 0) return "No fetches yet.";
        if (Math.abs(ca - cb) < 1e-6) return "Both policies have paid the same fetch cost.";
        return String.format(Locale.ROOT,
                "<b>%s</b> has paid %.1f%% less fetch cost on these requests.",
                (ca < cb ? a : b).policyName(), 100 * Math.abs(ca - cb) / Math.max(ca, cb));
    }
}
