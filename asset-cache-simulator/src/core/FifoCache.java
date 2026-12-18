package core;

import java.util.ArrayList;
import java.util.List;
import model.Asset;

/**
 * FIFO: loại asset được nạp vào sớm nhất.
 * CTDL: HashMap + hàng đợi bằng danh sách liên kết đơn tự viết. Mỗi thao tác O(1).
 */
public final class FifoCache extends AbstractCache<FifoCache.Node> {
    static final class Node {
        final Asset asset;
        Node next;

        Node(Asset asset) {
            this.asset = asset;
        }
    }

    private Node head; // vào sớm nhất, bị loại trước
    private Node tail; // vừa nạp

    public FifoCache(long capacity) {
        super("FIFO", capacity);
    }

    @Override
    void onHit(Node node) {
        // FIFO không quan tâm asset có được dùng lại hay không.
    }

    @Override
    Node insert(Asset asset) {
        Node node = new Node(asset);
        if (tail == null) head = node;
        else tail.next = node;
        tail = node;
        return node;
    }

    @Override
    Asset removeVictim() {
        Asset victim = head.asset;
        head = head.next;
        if (head == null) tail = null;
        return victim;
    }

    @Override
    void clear() {
        head = tail = null;
    }

    @Override
    public List<Asset> getCachedAssets() {
        List<Asset> out = new ArrayList<>();
        for (Node n = head; n != null; n = n.next) out.add(n.asset);
        return out;
    }
}
