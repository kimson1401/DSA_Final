package gui;

import core.Policies;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.Locale;
import java.util.Random;
import model.Asset;

/** Màu, phông chữ, định dạng số và hàm vẽ thumbnail dùng chung. */
final class Theme {
    static final Color INK = new Color(0x12303F);
    static final Color MUTED = new Color(0x5D707B);
    static final Color LINE = new Color(0xD5DEE3);
    static final Color PANEL = new Color(0xF3F6F9);
    static final Color TEAL = new Color(0x0B7A75);
    static final Color HIT = new Color(0x1B8A4B);
    static final Color MISS = new Color(0xD98200);
    static final Color EVICT = new Color(0xC93434);

    /** Màu đi theo thuật toán, theo thứ tự của Policies.NAMES. */
    private static final Color[] SERIES = {
        new Color(0x257DE0), new Color(0xF47230), new Color(0x00B894), new Color(0xF2A600)};

    private Theme() {
    }

    static Color policyColor(String policy) {
        return SERIES[Policies.NAMES.indexOf(policy)];
    }

    static Font font(int style, int size) {
        return new Font("Segoe UI", style, size);
    }

    static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g2;
    }

    static void centered(Graphics2D g, String s, double cx, double baseline) {
        g.drawString(s, (float) (cx - g.getFontMetrics().stringWidth(s) / 2.0), (float) baseline);
    }

    /** Số nhỏ là "đơn vị" trong ví dụ mẫu; còn lại là byte. */
    static String size(long n) {
        if (n < 1024) return n + (n == 1 ? " unit" : " units");
        if (n < 1024 * 1024) return String.format(Locale.ROOT, "%.0f KB", n / 1024.0);
        // Cắt bớt thay vì làm tròn, để 15.999 MB không hiện thành 16.00 MB.
        return String.format(Locale.ROOT, "%.2f MB", Math.floor(n * 100 / (1024.0 * 1024)) / 100);
    }

    static String cost(double ms) {
        return ms >= 10_000 ? String.format(Locale.ROOT, "%.1f s", ms / 1000)
                : String.format(Locale.ROOT, "%.1f ms", ms);
    }

    /** Vẽ ảnh phong cảnh sinh từ id, nên dự án không cần kèm file ảnh. */
    static void thumbnail(Graphics2D g0, Asset a, int x, int y, int w, int h) {
        Graphics2D g = (Graphics2D) g0.create(x, y, w, h);
        Color base = Color.decode(a.colorHex());
        Random rnd = new Random(a.id().hashCode() * 7919L);
        g.setPaint(new GradientPaint(0, 0, mix(base, Color.WHITE, 0.35),
                0, h, mix(base, Color.WHITE, 0.8)));
        g.fillRect(0, 0, w, h);
        double r = h * (0.10 + 0.08 * rnd.nextDouble());
        g.setColor(new Color(255, 250, 225));
        g.fill(new Ellipse2D.Double(w * (0.15 + 0.7 * rnd.nextDouble()) - r, h * 0.2 - r,
                2 * r, 2 * r));
        for (int layer = 0; layer < 3; layer++) {
            g.setColor(mix(base, Color.BLACK, 0.12 + 0.2 * layer));
            Path2D p = new Path2D.Double();
            p.moveTo(0, h);
            for (int i = 0; i <= 4; i++) {
                p.lineTo(w * i / 4.0, h * (0.42 + 0.17 * layer + 0.22 * rnd.nextDouble()));
            }
            p.lineTo(w, h);
            p.closePath();
            g.fill(p);
        }
        g.dispose();
    }

    static void outline(Graphics2D g, Color c, int width, int x, int y, int w, int h) {
        g.setColor(c);
        g.setStroke(new BasicStroke(width));
        g.drawRect(x, y, w, h);
        g.setStroke(new BasicStroke(1));
    }

    static Color mix(Color a, Color b, double t) {
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    static Color alpha(Color c, double a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(),
                (int) (255 * Math.max(0, Math.min(1, a))));
    }
}
