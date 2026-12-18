package gui;

import benchmark.BenchmarkRunner;
import benchmark.BenchmarkRunner.Row;
import core.CachePolicy;
import core.Policies;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.ToolTipManager;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import workload.Workload;
import workload.WorkloadGenerator;

/** Chạy BenchmarkRunner ở luồng nền rồi vẽ biểu đồ và bảng từ kết quả. */
final class BenchmarkPanel extends JPanel {
    private enum Metric {
        HIT("Hit rate (%), higher is better"),
        COST("Total simulated fetch cost (s), lower is better"),
        EVICT("Evictions, lower is better"),
        DELAY("p95 simulated request delay (ms), lower is better"),
        CPU("p95 CPU time of access() (ns), lower is better"),
        PEAK("Peak cache size (MB), limit 16");

        private final String label;

        Metric(String label) {
            this.label = label;
        }

        double of(Row r) {
            return switch (this) {
                case HIT -> r.hitRate();
                case COST -> r.fetchCostMs() / 1000;
                case EVICT -> r.evictions();
                case DELAY -> r.p95DelayMs();
                case CPU -> r.p95CpuNanos();
                case PEAK -> r.peakBytes() / (1024.0 * 1024);
            };
        }

        String format(Row r) {
            return switch (this) {
                case EVICT, CPU -> String.format(Locale.ROOT, "%,.0f", of(r));
                case PEAK -> String.format(Locale.ROOT, "%.2f", Math.floor(of(r) * 100) / 100);
                default -> String.format(Locale.ROOT, "%.1f", of(r));
            };
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final WorkloadGenerator gen;
    private final JComboBox<Integer> requests =
            new JComboBox<>(new Integer[] {10_000, 20_000, 50_000});
    private final JComboBox<Metric> metric = new JComboBox<>(Metric.values());
    private final JButton run = new JButton("Run benchmark");
    private final JButton export = new JButton("Export CSV");
    private final JLabel status = new JLabel("All 4 policies replay the same 4 traces, cache 16 MB.");
    private final DefaultTableModel table = new DefaultTableModel(new Object[] {"Workload",
        "Policy", "Hit rate", "Fetch cost (ms)", "Evictions", "p95 delay (ms)", "p95 CPU (ns)",
        "Peak bytes"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final Chart chart = new Chart();
    private List<Row> rows = List.of();

    BenchmarkPanel(WorkloadGenerator gen, Runnable beforeRun) {
        super(new BorderLayout());
        this.gen = gen;
        setBackground(Color.WHITE);
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        top.setOpaque(false);
        top.add(new JLabel("Requests per workload"));
        top.add(requests);
        top.add(run);
        top.add(export);
        top.add(new JLabel("   Chart"));
        top.add(metric);
        export.setEnabled(false);
        status.setBorder(BorderFactory.createEmptyBorder(0, 10, 4, 10));
        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(top, BorderLayout.NORTH);
        north.add(status, BorderLayout.SOUTH);

        JTable view = new JTable(table);
        view.setRowHeight(20);
        DefaultTableCellRenderer right = new DefaultTableCellRenderer();
        right.setHorizontalAlignment(DefaultTableCellRenderer.RIGHT);
        for (int c = 2; c < table.getColumnCount(); c++) {
            view.getColumnModel().getColumn(c).setCellRenderer(right);
        }
        view.getColumnModel().getColumn(0).setPreferredWidth(170);
        view.getColumnModel().getColumn(1).setPreferredWidth(110);
        JScrollPane scroll = new JScrollPane(view);
        scroll.setPreferredSize(new Dimension(800, 210));

        add(north, BorderLayout.NORTH);
        add(chart, BorderLayout.CENTER);
        add(scroll, BorderLayout.SOUTH);

        metric.addActionListener(e -> chart.repaint());
        run.addActionListener(e -> {
            beforeRun.run(); // dừng mô phỏng để không làm nhiễu phép đo thời gian
            start();
        });
        export.addActionListener(e -> export());
    }

    private void start() {
        int n = (Integer) requests.getSelectedItem();
        run.setEnabled(false);
        status.setText("Running 4 policies on 4 workloads...");
        new SwingWorker<List<Row>, Void>() {
            @Override
            protected List<Row> doInBackground() {
                return BenchmarkRunner.runAll(gen, n, CachePolicy.DEFAULT_CAPACITY);
            }

            @Override
            protected void done() {
                run.setEnabled(true);
                try {
                    showRows(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    status.setText("Benchmark failed: " + e.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void showRows(List<Row> result) {
        rows = result;
        table.setRowCount(0);
        for (Row r : rows) {
            table.addRow(new Object[] {r.workload(), r.policy(),
                String.format(Locale.ROOT, "%.2f%%", r.hitRate()),
                String.format(Locale.ROOT, "%,.1f", r.fetchCostMs()),
                String.format(Locale.ROOT, "%,d", r.evictions()),
                String.format(Locale.ROOT, "%.2f", r.p95DelayMs()), r.p95CpuNanos(),
                String.format(Locale.ROOT, "%,d", r.peakBytes())});
        }
        status.setText(String.format(Locale.ROOT, "Done: %,d requests per workload. Cache size was "
                + "recounted after every request and never exceeded 16 MB.", rows.get(0).requests()));
        export.setEnabled(true);
        chart.repaint();
    }

    private void export() {
        JFileChooser fc = new JFileChooser(new File("docs/results"));
        fc.setSelectedFile(new File("benchmark.csv"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        if (f.exists() && JOptionPane.showConfirmDialog(this,
                f.getName() + " already exists. Replace it?", "Export CSV",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            BenchmarkRunner.writeCsv(rows, f.toPath());
            status.setText("Saved " + f);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Could not save: " + e.getMessage());
        }
    }

    /** Biểu đồ cột nhóm theo kịch bản; trục tung luôn bắt đầu từ 0. */
    private final class Chart extends JPanel {
        private final List<Rectangle> hitAreas = new ArrayList<>();

        Chart() {
            setBackground(Color.WHITE);
            ToolTipManager.sharedInstance().registerComponent(this);
        }

        private Metric current() {
            return (Metric) metric.getSelectedItem();
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            for (int i = 0; i < hitAreas.size(); i++) {
                if (hitAreas.get(i).contains(e.getPoint())) {
                    Row r = rows.get(i);
                    return r.policy() + ", " + r.workload() + ": " + current().format(r);
                }
            }
            return null;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = Theme.smooth(g0);
            hitAreas.clear();
            if (rows.isEmpty()) {
                g.setColor(Theme.MUTED);
                g.setFont(Theme.font(Font.PLAIN, 13));
                Theme.centered(g, "Press Run benchmark to measure all policies.",
                        getWidth() / 2.0, getHeight() / 2.0);
            } else {
                paintLegend(g);
                paintBars(g);
            }
            g.dispose();
        }

        private void paintLegend(Graphics2D g) {
            g.setFont(Theme.font(Font.BOLD, 13));
            g.setColor(Theme.INK);
            g.drawString(current().label, 14, 20);
            g.setFont(Theme.font(Font.PLAIN, 12));
            int x = 14;
            for (String p : Policies.NAMES) {
                g.setColor(Theme.policyColor(p));
                g.fillRect(x, 32, 11, 11);
                g.setColor(Theme.INK);
                g.drawString(p, x + 16, 42);
                x += 36 + g.getFontMetrics().stringWidth(p);
            }
        }

        private void paintBars(Graphics2D g) {
            double max = rows.stream().mapToDouble(current()::of).max().orElse(0);
            if (max <= 0) max = 1;
            int left = 14;
            int top = 68;
            int base = getHeight() - 28;
            int n = Policies.NAMES.size();
            double groupW = (getWidth() - 2.0 * left) / Workload.values().length;
            double barW = Math.min(44, groupW * 0.8 / n);
            for (int i = 0; i < rows.size(); i++) {
                Row r = rows.get(i);
                double gx = left + r.workload().ordinal() * groupW + (groupW - barW * n) / 2;
                double x = gx + i % n * barW;
                double h = (base - top) * current().of(r) / max;
                g.setColor(Theme.policyColor(r.policy()));
                g.fill(bar(x, base, barW - 2, h));
                g.setColor(Theme.INK);
                g.setFont(Theme.font(Font.PLAIN, 11));
                Theme.centered(g, current().format(r), x + barW / 2 - 1, base - h - 4);
                hitAreas.add(new Rectangle((int) x, top - 16, (int) barW, base - top + 16));
                if (i % n == 0) {
                    g.setFont(Theme.font(Font.PLAIN, 12));
                    Theme.centered(g, r.workload().toString(), gx + barW * n / 2, base + 18);
                }
            }
            g.setColor(Theme.LINE);
            g.drawLine(left, base, getWidth() - left, base);
        }

        /** Cột bo hai góc trên, chân phẳng trên trục. */
        private Path2D bar(double x, double base, double w, double h) {
            double q = Math.min(4, h);
            Path2D p = new Path2D.Double();
            p.moveTo(x, base);
            p.lineTo(x, base - h + q);
            p.quadTo(x, base - h, x + q, base - h);
            p.lineTo(x + w - q, base - h);
            p.quadTo(x + w, base - h, x + w, base - h + q);
            p.lineTo(x + w, base);
            p.closePath();
            return p;
        }
    }
}
