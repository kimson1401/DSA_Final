package core;

import java.util.ArrayList;
import java.util.List;
import model.Asset;

/**
 * GreedyDual-Size (Cao &amp; Irani, 1997): giữ asset có chi phí tải trên mỗi byte cao.
 *
 * <pre>
 *   H(asset) = L + fetchCost / sizeMB      (tính lại mỗi lần nạp hoặc hit)
 *   Khi loại: chọn H nhỏ nhất, rồi gán L = H của nạn nhân.
 * </pre>
 * L là "tuổi" của cache và chỉ tăng: asset lâu không dùng giữ H cũ, dần trở thành nhỏ nhất.
 * Vì vậy asset đắt nhưng hết được dùng vẫn bị loại sau một thời gian.
 * CTDL: HashMap + Min-Heap tự viết. Hit O(log N), loại mỗi nạn nhân O(log N).
 */
public final class SizeAwareCache extends AbstractCache<SizeAwareCache.Node> {
    private static final double MB = 1024 * 1024;

    static final class Node extends MinHeap.Item<Node> {
        final Asset asset;
        double h;
        long lastUsed; // phá thế hòa: H bằng nhau thì loại asset lâu chưa dùng hơn

        Node(Asset asset) {
            this.asset = asset;
        }

        @Override
        public int compareTo(Node o) {
            int c = Double.compare(h, o.h);
            return c != 0 ? c : Long.compare(lastUsed, o.lastUsed);
        }
    }

    private final MinHeap<Node> heap = new MinHeap<>();
    private double inflation; // giá trị L trong công thức
    private long clock;

    public SizeAwareCache(long capacity) {
        super("GreedyDual-Size", capacity);
    }

    private void refresh(Node node) {
        node.h = inflation + node.asset.fetchCost() / (node.asset.sizeBytes() / MB);
        node.lastUsed = ++clock;
    }

    @Override
    void onHit(Node node) {
        refresh(node);
        heap.update(node);
    }

    @Override
    Node insert(Asset asset) {
        Node node = new Node(asset);
        refresh(node);
        heap.add(node);
        return node;
    }

    @Override
    Asset removeVictim() {
        Node victim = heap.removeMin();
        inflation = victim.h;
        return victim.asset;
    }

    @Override
    void clear() {
        heap.clear();
        inflation = 0;
        clock = 0;
    }

    @Override
    public List<Asset> getCachedAssets() {
        List<Node> nodes = heap.items();
        nodes.sort(null); // chỉ phục vụ hiển thị, không nằm trong access()
        List<Asset> out = new ArrayList<>();
        for (Node n : nodes) out.add(n.asset);
        return out;
    }
}
