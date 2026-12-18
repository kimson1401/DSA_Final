package gui;

import core.Policies;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.table.DefaultTableModel;
import model.AccessResult;
import model.Asset;
import workload.Workload;
import workload.WorkloadGenerator;

/** Cửa sổ chính: điều khiển mô phỏng và cho hai thuật toán chạy song song trên cùng chuỗi. */
public final class CacheLabFrame extends JFrame {
    private static final int FRAME_MS = 33;
    private static final int LOG_ROWS = 300;
    private static final String GALLERY = "Gallery, 16 MB budget";
    private static final String EXAMPLE = "Small example, 3 units";

    private final WorkloadGenerator gen = new WorkloadGenerator(WorkloadGenerator.DEFAULT_SEED);
    private final CachePanel a = new CachePanel("A");
    private final CachePanel b = new CachePanel("B");
    private final GalleryPanel gallery = new GalleryPanel(a, b, this::open);
    private final EvidencePanel evidence = new EvidencePanel();

    private final JComboBox<String> mode = new JComboBox<>(new String[] {GALLERY, EXAMPLE});
    private final JComboBox<Workload> workload = new JComboBox<>(Workload.values());
    private final JTextField exampleTrace = new JTextField("A B C A D B");
    private final JSpinner requests =
            new JSpinner(new SpinnerNumberModel(10_000, 100, 50_000, 1000));
    private final JSpinner capacityMb = new JSpinner(new SpinnerNumberModel(16, 4, 16, 1));
    private final JComboBox<String> policyA = policyBox("LRU");
    private final JComboBox<String> policyB = policyBox("LFU");
    private final JSlider speed = new JSlider(0, 100, 25);
    private final JLabel speedLabel = new JLabel();
    private final JButton run = new JButton("Run");
    private final JButton step = new JButton("Step");
    private final JButton finish = new JButton("Finish");
    private final JButton reset = new JButton("Reset");
    private final List<JButton> albumButtons = new ArrayList<>();
    private final JLabel status = new JLabel(" ");
    private final DefaultTableModel log = new DefaultTableModel(new Object[] {"#", "Asset", "Size",
        "Fetch cost", "A result", "A evicted", "B result", "B evicted"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };

    private final Timer timer = new Timer(FRAME_MS, e -> tick());
    private List<Asset> trace = List.of();
    private int position;
    private boolean running;
    private double pending; // phần request lẻ còn dư giữa hai khung hình
    private long lastEvent;
    private Asset current;

    public CacheLabFrame() {
        super("Cache Eviction Lab");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout());
        setContentPane(root);
        root.add(header(), BorderLayout.NORTH);
        root.add(controls(), BorderLayout.WEST);
        root.add(tabs(), BorderLayout.CENTER);
        root.add(evidence, BorderLayout.EAST);
        status.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
        root.add(status, BorderLayout.SOUTH);

        workload.setSelectedItem(Workload.FAVORITES);
        wire();
        reset();
        timer.start();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        setMinimumSize(new Dimension(1100, 620));
        setSize(Math.min(1400, screen.width), Math.min(860, screen.height));
        setLocationRelativeTo(null);
    }

    // ---------- Bố cục ----------

    private static JComponent header() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(Theme.INK);
        p.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        JLabel title = new JLabel("Cache Eviction Lab");
        title.setForeground(Color.WHITE);
        title.setFont(Theme.font(Font.BOLD, 15));
        JLabel sub = new JLabel("B05: image and game-asset cache under a memory cap");
        sub.setForeground(new Color(0xBFD0D8));
        p.add(title, BorderLayout.WEST);
        p.add(sub, BorderLayout.EAST);
        return p;
    }

    private JComponent tabs() {
        JPanel viewer = new JPanel(new BorderLayout());
        viewer.setBackground(Color.WHITE);
        viewer.add(albums(), BorderLayout.NORTH);
        viewer.add(gallery, BorderLayout.CENTER);
        JPanel lanes = new JPanel(new GridLayout(1, 2, 1, 0));
        lanes.setBackground(Theme.LINE);
        lanes.add(a);
        lanes.add(b);
        JPanel live = new JPanel(new BorderLayout(0, 1));
        live.setBackground(Theme.LINE);
        live.add(viewer, BorderLayout.NORTH);
        live.add(lanes, BorderLayout.CENTER);

        JTable logTable = new JTable(log);
        logTable.setRowHeight(20);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Live comparison", live);
        tabs.addTab("Trace log", new JScrollPane(logTable));
        tabs.addTab("Benchmark", new BenchmarkPanel(gen, () -> setRunning(false)));
        return tabs;
    }

    private JComponent albums() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 4));
        p.setOpaque(false);
        p.add(new JLabel(" Jump to album:"));
        for (int s = 0; s < WorkloadGenerator.SCENES; s++) {
            int scene = s;
            JButton x = new JButton(String.valueOf((char) ('A' + s)));
            x.setToolTipText("Sudden scene change: the next requests come from this album, "
                    + "both caches keep their content");
            x.addActionListener(e -> jumpTo(scene));
            albumButtons.add(x);
            p.add(x);
        }
        return p;
    }

    private JComponent controls() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(Theme.PANEL);
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));
        field(p, "Mode", mode);
        field(p, "Workload", workload);
        field(p, "Example trace", exampleTrace);
        field(p, "Requests", requests);
        field(p, "Cache budget (MB, max 16)", capacityMb);
        field(p, "Policy A", policyA);
        field(p, "Policy B", policyB);
        speed.setOpaque(false);
        field(p, "Speed", speed);
        speedLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(speedLabel);
        p.add(Box.createVerticalStrut(8));
        JPanel buttons = new JPanel(new GridLayout(2, 2, 6, 6));
        buttons.setOpaque(false);
        for (JButton x : List.of(run, step, finish, reset)) buttons.add(x);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        p.add(buttons);
        p.setPreferredSize(new Dimension(212, 560));
        return p;
    }

    private static void field(JPanel p, String name, JComponent c) {
        JLabel l = new JLabel(name);
        l.setForeground(Theme.MUTED);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setLabelFor(c);
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        p.add(l);
        p.add(Box.createVerticalStrut(2));
        p.add(c);
        p.add(Box.createVerticalStrut(7));
    }

    private static JComboBox<String> policyBox(String selected) {
        JComboBox<String> box = new JComboBox<>(Policies.NAMES.toArray(new String[0]));
        box.setSelectedItem(selected);
        return box;
    }

    private void wire() {
        mode.addActionListener(e -> {
            speed.setValue(exampleMode() ? 0 : 25); // ví dụ nhỏ cần chạy chậm để kịp nhìn
            reset();
        });
        exampleTrace.addActionListener(e -> reset());
        policyA.addActionListener(e -> reset());
        policyB.addActionListener(e -> reset());
        requests.addChangeListener(e -> reset());
        capacityMb.addChangeListener(e -> reset());
        workload.addActionListener(e -> switchWorkload());
        speed.addChangeListener(e -> showSpeed());
        showSpeed();
        run.addActionListener(e -> {
            if (!running && position >= trace.size()) reset();
            setRunning(!running);
        });
        step.addActionListener(e -> {
            setRunning(false);
            advance(1);
        });
        finish.addActionListener(e -> {
            setRunning(false);
            advance(trace.size());
        });
        reset.addActionListener(e -> reset());
    }

    // ---------- Điều khiển mô phỏng ----------

    private boolean exampleMode() {
        return EXAMPLE.equals(mode.getSelectedItem());
    }

    private void reset() {
        setRunning(false);
        boolean ex = exampleMode();
        trace = ex ? WorkloadGenerator.unitTrace(exampleTrace.getText()) : selectedTrace();
        long capacity = ex ? 3 : (Integer) capacityMb.getValue() * 1024L * 1024;
        Map<String, Asset> catalog = new LinkedHashMap<>();
        for (Asset x : ex ? trace : gen.assets()) catalog.put(x.id(), x);
        a.start(Policies.create((String) policyA.getSelectedItem(), capacity), catalog);
        b.start(Policies.create((String) policyB.getSelectedItem(), capacity), catalog);
        position = 0;
        current = null;
        log.setRowCount(0);
        exampleTrace.setEnabled(ex);
        workload.setEnabled(!ex);
        requests.setEnabled(!ex);
        capacityMb.setEnabled(!ex);
        for (JButton x : albumButtons) x.setEnabled(!ex);
        gallery.show(ex ? new ArrayList<>(catalog.values()) : album(0), null);
        evidence.update(a, b);
        status.setText(ex ? "Each asset is 1 unit. Edit the trace and press Enter to load it."
                : "Caches are empty. Press Run.");
    }

    private List<Asset> selectedTrace() {
        return gen.trace((Workload) workload.getSelectedItem(), (Integer) requests.getValue());
    }

    /** Đổi kịch bản giữa chừng: giữ nguyên nội dung cache để thấy thuật toán thích nghi. */
    private void switchWorkload() {
        if (a.metrics().requests() == 0) {
            reset();
            return;
        }
        trace = selectedTrace();
        position = 0;
        status.setText("Switched workload, caches and totals kept. "
                + "Press Reset to start from empty caches.");
    }

    private void jumpTo(int scene) {
        trace = gen.sceneTrace(scene, (Integer) requests.getValue());
        position = 0;
        current = null;
        gallery.show(album(scene), null);
        status.setText("Jumped to album " + (char) ('A' + scene) + ", caches and totals kept.");
    }

    /** Người dùng bấm vào ảnh: thêm một request ngoài chuỗi có sẵn. */
    private void open(Asset asset) {
        request(asset);
        refreshViews();
        status.setText("Opened " + asset.name() + " by hand.");
    }

    private void setRunning(boolean on) {
        running = on;
        pending = 0;
        run.setText(on ? "Pause" : "Run");
    }

    /** Thang log: từ 1 đến 10000 request mỗi giây. */
    private double requestsPerSecond() {
        return Math.pow(10, speed.getValue() / 25.0);
    }

    private void showSpeed() {
        speedLabel.setText(String.format(Locale.ROOT, "%,.0f per second", requestsPerSecond()));
    }

    private void tick() {
        if (running) {
            pending += requestsPerSecond() * FRAME_MS / 1000;
            int n = (int) pending;
            pending -= n;
            if (n > 0) advance(n);
        }
        // Vẽ tiếp cho tới khi hiệu ứng mờ dần kết thúc.
        if (System.nanoTime() - lastEvent < 1_500_000_000L) {
            a.repaint();
            b.repaint();
        }
    }

    /** Chạy tối đa n request kế tiếp rồi mới vẽ lại một lần. */
    private void advance(int n) {
        int end = Math.min(trace.size(), position + n);
        while (position < end) request(trace.get(position++));
        refreshViews();
        if (position >= trace.size()) {
            setRunning(false);
            status.setText("Trace finished. Run replays it from empty caches.");
        } else {
            status.setText(String.format(Locale.ROOT, "Request %,d of %,d",
                    position, trace.size()));
        }
    }

    private void request(Asset asset) {
        AccessResult ra = a.step(asset);
        AccessResult rb = b.step(asset);
        current = asset;
        lastEvent = System.nanoTime();
        log.insertRow(0, new Object[] {a.metrics().requests(), asset.id(),
            Theme.size(asset.sizeBytes()), Theme.cost(asset.fetchCost()),
            ra.hit() ? "HIT" : "MISS", String.join(", ", ra.evictedIds()),
            rb.hit() ? "HIT" : "MISS", String.join(", ", rb.evictedIds())});
        if (log.getRowCount() > LOG_ROWS) log.setRowCount(LOG_ROWS);
    }

    private void refreshViews() {
        a.refresh();
        b.refresh();
        evidence.update(a, b);
        if (current == null) return;
        if (exampleMode()) {
            Map<String, Asset> assets = new LinkedHashMap<>();
            for (Asset x : trace) assets.put(x.id(), x);
            gallery.show(new ArrayList<>(assets.values()), current);
        } else {
            gallery.show(album(current.sceneGroup()), current);
        }
    }

    private List<Asset> album(int scene) {
        int n = WorkloadGenerator.SCENE_SIZE;
        return gen.assets().subList(scene * n, (scene + 1) * n);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException e) {
                System.err.println("Dùng giao diện mặc định của Java: " + e.getMessage());
            }
            new CacheLabFrame().setVisible(true);
        });
    }
}
