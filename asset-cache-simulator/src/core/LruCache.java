package core;

import java.util.ArrayList;
import java.util.List;
import model.Asset;

/**
 * LRU: loại asset lâu nhất chưa được truy cập.
 * CTDL: HashMap + danh sách liên kết đôi tự viết. Mỗi thao tác O(1).
 *
 * <pre>
 *   head &lt;-&gt; [lâu nhất chưa dùng] &lt;-&gt; ... &lt;-&gt; [vừa dùng] &lt;-&gt; tail
 * </pre>
 * head và tail là hai nút lính canh, nhờ đó thêm/xóa không cần xét trường hợp null.
 */
public final class LruCache extends AbstractCache<LruCache.Node> {
    static final class Node {
        final Asset asset;
        Node prev;
        Node next;

        Node(Asset asset) {
            this.asset = asset;
        }
    }

    private final Node head = new Node(null);
    private final Node tail = new Node(null);

    public LruCache(long capacity) {
        super("LRU", capacity);
        clear();
    }

    @Override
    void onHit(Node node) {
        unlink(node);
        linkLast(node);
    }

    @Override
    Node insert(Asset asset) {
        Node node = new Node(asset);
        linkLast(node);
        return node;
    }

    @Override
    Asset removeVictim() {
        Node victim = head.next;
        unlink(victim);
        return victim.asset;
    }

    @Override
    void clear() {
        head.next = tail;
        tail.prev = head;
    }

    /** Có con trỏ prev nên gỡ nút giữa danh sách chỉ mất O(1), không phải duyệt từ đầu. */
    private static void unlink(Node node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
    }

    private void linkLast(Node node) {
        node.prev = tail.prev;
        node.next = tail;
        tail.prev.next = node;
        tail.prev = node;
    }

    @Override
    public List<Asset> getCachedAssets() {
        List<Asset> out = new ArrayList<>();
        for (Node n = head.next; n != tail; n = n.next) out.add(n.asset);
        return out;
    }
}
