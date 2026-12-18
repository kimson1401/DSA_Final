package gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JPanel;
import javax.swing.ToolTipManager;
import model.Asset;

/** Trình xem ảnh: ảnh đang mở ở bên trái, album chứa nó ở bên phải. Bấm ảnh để mở. */
final class GalleryPanel extends JPanel {
    private static final int VIEW_W = 190;
    private static final int GRID_X = VIEW_W + 22;
    private static final int GAP = 6;

    private final CachePanel a;
    private final CachePanel b;
    private List<Asset> album = List.of();
    private Asset current;

    GalleryPanel(CachePanel a, CachePanel b, Consumer<Asset> onOpen) {
        this.a = a;
        this.b = b;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(820, 230));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        ToolTipManager.sharedInstance().registerComponent(this);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                Asset hit = assetAt(e);
                if (hit != null) onOpen.accept(hit);
            }
        });
    }

    void show(List<Asset> album, Asset current) {
        this.album = album;
        this.current = current;
        repaint();
    }

    private int cols() {
        return album.size() <= 8 ? 8 : 10;
    }

    private int cellW() {
        return (getWidth() - GRID_X - 8) / cols();
    }

    private int cellH() {
        int rows = Math.max(2, (album.size() + cols() - 1) / cols());
        return (getHeight() - 12) / rows;
    }

    private Asset assetAt(MouseEvent e) {
        int x = e.getX() - GRID_X;
        int y = e.getY() - 8;
        if (x < 0 || y < 0 || x / cellW() >= cols()) return null;
        int i = y / cellH() * cols() + x / cellW();
        return i < album.size() ? album.get(i) : null;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        Asset x = assetAt(e);
        return x == null ? null : x.name() + ", " + Theme.size(x.sizeBytes()) + ", fetch "
                + Theme.cost(x.fetchCost()) + ". Click to open.";
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = Theme.smooth(g0);
        paintViewer(g);
        int w = cellW() - GAP;
        int h = cellH() - GAP;
        for (int i = 0; i < album.size(); i++) {
            Asset x = album.get(i);
            int px = GRID_X + i % cols() * cellW();
            int py = 8 + i / cols() * cellH();
            Theme.thumbnail(g, x, px, py, w, h - 14);
            g.setColor(Theme.INK);
            g.setFont(Theme.font(Font.PLAIN, 10));
            g.drawString(x.id(), px, py + h - 3);
            pip(g, "A", a.contains(x.id()), px + w - 24, py + h - 12);
            pip(g, "B", b.contains(x.id()), px + w - 11, py + h - 12);
            if (current != null && x.id().equals(current.id())) {
                Theme.outline(g, Theme.INK, 3, px, py, w, h - 14);
            }
        }
        g.dispose();
    }

    private void paintViewer(Graphics2D g) {
        int imgH = getHeight() - 88;
        if (current == null) {
            g.setColor(Theme.PANEL);
            g.fillRect(10, 8, VIEW_W, imgH);
            g.setColor(Theme.MUTED);
            g.setFont(Theme.font(Font.PLAIN, 12));
            Theme.centered(g, "Press Run, or click an image", 10 + VIEW_W / 2.0, 8 + imgH / 2.0);
            return;
        }
        Theme.thumbnail(g, current, 10, 8, VIEW_W, imgH);
        int y = imgH + 24;
        g.setColor(Theme.INK);
        g.setFont(Theme.font(Font.BOLD, 13));
        g.drawString(current.name(), 10, y);
        g.setColor(Theme.MUTED);
        g.setFont(Theme.font(Font.PLAIN, 12));
        g.drawString(Theme.size(current.sizeBytes()) + ", fetch " + Theme.cost(current.fetchCost()),
                10, y + 16);
        outcome(g, "A", a, y + 35);
        outcome(g, "B", b, y + 52);
    }

    private static void outcome(Graphics2D g, String side, CachePanel p, int y) {
        if (p.lastHit() == null) return;
        boolean hit = p.lastHit();
        g.setColor(hit ? Theme.HIT : Theme.MISS);
        g.setFont(Theme.font(Font.BOLD, 12));
        g.drawString(side + "  " + (hit ? "HIT" : "MISS"), 10, y);
        g.setColor(Theme.MUTED);
        g.setFont(Theme.font(Font.PLAIN, 12));
        g.drawString(p.policyName(), 66, y);
    }

    /** Ô nhỏ cho biết asset có nằm trong cache A / B không. */
    private static void pip(Graphics2D g, String s, boolean on, int x, int y) {
        g.setColor(on ? Theme.TEAL : Theme.PANEL);
        g.fillRect(x, y, 11, 11);
        g.setColor(on ? Color.WHITE : new Color(0xA9B6BD));
        g.setFont(Theme.font(Font.BOLD, 9));
        Theme.centered(g, s, x + 5.5, y + 9);
    }
}
