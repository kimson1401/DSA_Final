package gui;

import benchmark.Metrics;
import core.CachePolicy;
import core.CapacityValidator;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.ToolTipManager;
import model.AccessResult;
import model.Asset;

/**
 * Hiển thị một cache: thanh dung lượng, các asset đang giữ, asset vừa bị loại, dòng thời gian.
 * Panel chỉ đọc kết quả của CachePolicy; mọi phép tính hit/miss nằm trong package core.
 */
final class CachePanel extends JPanel {
    private static final long FADE_NANOS = 1_100_000_000L;
    private static final int PAD = 10;
    private static final int CELL_W = 46;
    private static final int CELL_H = 40;
    private static final int EVENT_W = 30;
    private static final int MAX_EVENTS = 80;
    private static final int MAX_GHOSTS = 20;

    private record Event(int number, Asset asset, AccessResult result) {
    }

    private record Ghost(Asset asset, long time) {
    }

    /** Lần truy cập gần nhất của một asset, để tô viền xanh (hit) hoặc cam (vừa nạp). */
    private record Touch(long time, boolean hit) {
    }

    private final String side;
    private CachePolicy policy;
    private Metrics metrics;
    private Map<String, Asset> catalog = Map.of();
    private final Deque<Event> events = new ArrayDeque<>(); // mới nhất ở đầu
    private final Deque<Ghost> ghosts = new ArrayDeque<>(); // mới nhất ở đầu
    private final Map<String, Touch> touched = new HashMap<>();
    private Set<String> cachedIds = Set.of();
    private String violation;
    private int timelineY;

    CachePanel(String side) {
        this.side = side;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(400, 320));
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    /** Bắt đầu lại với cache rỗng. */
    void start(CachePolicy policy, Map<String, Asset> catalog) {
        this.policy = policy;
        this.catalog = catalog;
        metrics = new Metrics();
        events.clear();
        ghosts.clear();
        touched.clear();
        violation = null;
        refresh();
    }

    AccessResult step(Asset asset) {
        AccessResult r = policy.access(asset);
        metrics.record(r);
        try {
            CapacityValidator.check(policy);
        } catch (IllegalStateException e) {
            violation = e.getMessage();
        }
        long now = System.nanoTime();
        events.addFirst(new Event(metrics.requests(), asset, r));
        if (events.size() > MAX_EVENTS) events.removeLast();
        for (String id : r.evictedIds()) {
            ghosts.addFirst(new Ghost(catalog.get(id), now));
            if (ghosts.size() > MAX_GHOSTS) ghosts.removeLast();
        }
        touched.put(asset.id(), new Touch(now, r.hit()));
        return r;
    }

    /** Đọc lại nội dung cache để vẽ; gọi một lần sau mỗi loạt request. */
    void refresh() {
        Set<String> ids = new HashSet<>();
        for (Asset a : policy.getCachedAssets()) ids.add(a.id());
        cachedIds = ids;
        repaint();
    }

    boolean contains(String id) {
        return cachedIds.contains(id);
    }

    String policyName() {
        return policy.getName();
    }

    Metrics metrics() {
        return metrics;
    }

    /** null nếu chưa từng vi phạm bất biến dung lượng. */
    String violation() {
        return violation;
    }

    /** null nếu chưa có request nào. */
    Boolean lastHit() {
        return events.isEmpty() ? null : events.getFirst().result().hit();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        if (policy == null) return;
        Graphics2D g = Theme.smooth(g0);
        long now = System.nanoTime();
        int w = getWidth() - 2 * PAD;
        List<Asset> cached = policy.getCachedAssets();
        paintTitle(g, w);
        paintOccupancy(g, w, cached, now);

        // Hai vùng dưới neo theo đáy; phần còn lại ở giữa dành cho asset trong cache.
        timelineY = getHeight() - 46;
        int ghostY = timelineY - 60;
        paintCached(g, w, cached, 74, ghostY - 20, now);
        paintGhosts(g, w, ghostY, now);
        paintTimeline(g, w);
        g.dispose();
    }

    private void paintTitle(Graphics2D g, int w) {
        g.setColor(Theme.policyColor(policy.getName()));
        g.fillRoundRect(PAD, 9, 20, 18, 5, 5);
        g.setColor(Theme.INK);
        g.setFont(Theme.font(Font.BOLD, 12));
        Theme.centered(g, side, PAD + 10, 23);
        g.setFont(Theme.font(Font.BOLD, 14));
        g.drawString(policy.getName(), PAD + 27, 23);
        String usage = Theme.size(policy.getUsedBytes()) + " / "
                + Theme.size(policy.getCapacityBytes())
                + "  (" + 100 * policy.getUsedBytes() / policy.getCapacityBytes() + "%)";
        g.setFont(Theme.font(Font.PLAIN, 12));
        g.drawString(usage, PAD + w - g.getFontMetrics().stringWidth(usage), 23);
    }

    /** Thanh dung lượng: mỗi đoạn là một asset, bề rộng tỷ lệ với số byte. */
    private void paintOccupancy(Graphics2D g, int w, List<Asset> cached, long now) {
        int y = 33;
        int h = 20;
        g.setColor(Theme.PANEL);
        g.fillRect(PAD, y, w, h);
        long offset = 0;
        for (Asset a : cached) {
            int x1 = (int) (w * offset / policy.getCapacityBytes());
            offset += a.sizeBytes();
            int x2 = (int) (w * offset / policy.getCapacityBytes());
            Color c = Color.decode(a.colorHex());
            Touch t = touched.get(a.id());
            if (t != null) c = Theme.mix(c, t.hit() ? Theme.HIT : Theme.MISS, fade(t.time(), now));
            g.setColor(c);
            g.fillRect(PAD + x1, y, Math.max(1, x2 - x1 - 1), h);
        }
        Theme.outline(g, Theme.LINE, 1, PAD, y, w, h);
    }

    private void paintCached(Graphics2D g, int w, List<Asset> cached, int top, int bottom,
                             long now) {
        label(g, cached.isEmpty() ? "IN CACHE: empty"
                : "IN CACHE: " + cached.size() + ", first one leaves next", top - 6);
        int cols = Math.max(1, w / CELL_W);
        int rows = Math.max(1, (bottom - top) / CELL_H);
        int visible = Math.min(cached.size(), cols * rows);
        if (visible < cached.size()) visible--; // chừa ô cuối cho "+n"
        for (int i = 0; i < visible; i++) {
            Asset a = cached.get(i);
            int x = PAD + i % cols * CELL_W;
            int y = top + i / cols * CELL_H;
            thumb(g, a, x, y);
            if (i == 0) Theme.outline(g, Theme.EVICT, 2, x, y, CELL_W - 5, CELL_H - 5);
            Touch t = touched.get(a.id());
            double f = t == null ? 0 : fade(t.time(), now);
            if (f > 0) {
                Theme.outline(g, Theme.alpha(t.hit() ? Theme.HIT : Theme.MISS, f), 3,
                        x, y, CELL_W - 5, CELL_H - 5);
            }
        }
        if (visible < cached.size()) {
            g.setColor(Theme.MUTED);
            g.setFont(Theme.font(Font.BOLD, 11));
            g.drawString("+" + (cached.size() - visible), PAD + visible % cols * CELL_W + 8,
                    top + visible / cols * CELL_H + 22);
        }
    }

    /** Asset vừa bị loại: trượt vào rồi mờ đi, để lại viền đỏ nhạt. */
    private void paintGhosts(Graphics2D g, int w, int top, long now) {
        label(g, "JUST EVICTED", top - 5);
        int i = 0;
        for (Ghost ghost : ghosts) {
            if ((i + 1) * CELL_W > w) break;
            double f = fade(ghost.time(), now);
            int x = PAD + i++ * CELL_W + (int) (14 * f);
            int y = top;
            thumb(g, ghost.asset(), x, y);
            g.setColor(Theme.alpha(Color.WHITE, 0.6 * (1 - f)));
            g.fillRect(x, y, CELL_W - 5, CELL_H - 5);
            Theme.outline(g, Theme.alpha(Theme.EVICT, 0.35 + 0.65 * f), 2,
                    x, y, CELL_W - 5, CELL_H - 5);
        }
    }

    private void paintTimeline(Graphics2D g, int w) {
        label(g, "ACCESS TIMELINE, newest at right, -n = assets evicted", timelineY - 5);
        int slot = 0;
        for (Event e : events) {
            if (slot >= w / EVENT_W) break;
            int x = PAD + w - ++slot * EVENT_W;
            double cx = x + EVENT_W / 2.0 - 1;
            boolean hit = e.result().hit();
            Color c = hit ? Theme.HIT : Theme.MISS;
            g.setColor(Theme.mix(c, Color.WHITE, 0.82));
            g.fillRect(x, timelineY, EVENT_W - 2, 40);
            g.setColor(c);
            g.fillRect(x, timelineY, EVENT_W - 2, 4);
            g.setColor(Theme.INK);
            g.setFont(Theme.font(Font.PLAIN, 11));
            Theme.centered(g, e.asset().id(), cx, timelineY + 16);
            g.setFont(Theme.font(Font.BOLD, 9));
            Theme.centered(g, hit ? "HIT" : "MISS", cx, timelineY + 27);
            int n = e.result().evictedIds().size();
            if (n > 0) {
                g.setColor(Theme.EVICT);
                Theme.centered(g, "-" + n, cx, timelineY + 37);
            }
        }
    }

    private static void label(Graphics2D g, String s, int baseline) {
        g.setColor(Theme.MUTED);
        g.setFont(Theme.font(Font.BOLD, 10));
        g.drawString(s, PAD, baseline);
    }

    private static void thumb(Graphics2D g, Asset a, int x, int y) {
        int w = CELL_W - 5;
        int h = CELL_H - 5;
        Theme.thumbnail(g, a, x, y, w, h);
        g.setColor(new Color(255, 255, 255, 215));
        g.fillRect(x, y + h - 13, w, 13);
        g.setColor(Theme.INK);
        g.setFont(Theme.font(Font.BOLD, 10));
        Theme.centered(g, a.id(), x + w / 2.0, y + h - 3);
    }

    /** Bằng 1 ngay sau sự kiện rồi giảm dần về 0. */
    private static double fade(long time, long now) {
        return Math.max(0, Math.min(1, 1 - (now - time) / (double) FADE_NANOS));
    }

    @Override
    public String getToolTipText(MouseEvent m) {
        int w = getWidth() - 2 * PAD;
        int right = PAD + w - m.getX();
        if (m.getY() < timelineY || m.getY() > timelineY + 40 || right < 0) return null;
        int slot = right / EVENT_W;
        if (slot >= events.size() || slot >= w / EVENT_W) return null;
        Event e = new ArrayList<>(events).get(slot);
        AccessResult r = e.result();
        return "<html>#" + e.number() + " " + e.asset().name() + ", "
                + Theme.size(e.asset().sizeBytes()) + "<br>"
                + (r.hit() ? "Hit" : "Miss, fetch " + Theme.cost(r.fetchCost()))
                + (r.evictedIds().isEmpty() ? "" : "<br>Evicted "
                        + String.join(", ", r.evictedIds())) + "</html>";
    }
}
