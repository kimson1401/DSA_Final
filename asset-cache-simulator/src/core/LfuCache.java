package core;

import java.util.ArrayList;
import java.util.List;
import model.Asset;

/**
 * LFU: loại asset có số lần truy cập ít nhất; nếu bằng nhau thì loại asset lâu chưa dùng hơn.
 * CTDL: HashMap + danh sách liên kết đôi của các "xô" tần suất. Mỗi thao tác O(1).
 *
 * <pre>
 *   root &lt;-&gt; [freq=1: C, D] &lt;-&gt; [freq=2: A] &lt;-&gt; [freq=5: B] &lt;-&gt; root
 * </pre>
 * Các xô luôn tăng dần theo freq và không có xô rỗng, nên nạn nhân là phần tử đầu của
 * xô đầu tiên. Tần suất bị quên khi asset rời cache (in-cache LFU).
 */
public final class LfuCache extends AbstractCache<LfuCache.Node> {
    static final class Node {
        final Asset asset;
        Bucket bucket;
        Node prev;
        Node next;

        Node(Asset asset) {
            this.asset = asset;
        }
    }

    /** Các asset có cùng tần suất, từ lâu chưa dùng nhất đến vừa dùng. */
    static final class Bucket {
        final long freq;
        Bucket prev;
        Bucket next;
        final Node head = new Node(null);
        final Node tail = new Node(null);

        Bucket(long freq) {
            this.freq = freq;
            head.next = tail;
            tail.prev = head;
        }

        boolean isEmpty() {
            return head.next == tail;
        }

        void addLast(Node node) {
            node.bucket = this;
            node.prev = tail.prev;
            node.next = tail;
            tail.prev.next = node;
            tail.prev = node;
        }
    }

    private final Bucket root = new Bucket(0); // lính canh của danh sách vòng các xô

    public LfuCache(long capacity) {
        super("LFU", capacity);
        clear();
    }

    @Override
    void onHit(Node node) {
        Bucket old = node.bucket;
        Bucket target = bucketAfter(old, old.freq + 1);
        detach(node);
        target.addLast(node);
    }

    @Override
    Node insert(Asset asset) {
        Node node = new Node(asset);
        bucketAfter(root, 1).addLast(node);
        return node;
    }

    @Override
    Asset removeVictim() {
        Node victim = root.next.head.next;
        detach(victim);
        return victim.asset;
    }

    @Override
    void clear() {
        root.next = root.prev = root;
    }

    /** Lấy xô có tần suất freq ngay sau prev; chưa có thì tạo mới. */
    private Bucket bucketAfter(Bucket prev, long freq) {
        if (prev.next != root && prev.next.freq == freq) return prev.next;
        Bucket b = new Bucket(freq);
        b.prev = prev;
        b.next = prev.next;
        prev.next.prev = b;
        prev.next = b;
        return b;
    }

    /** Gỡ nút khỏi xô của nó; xô rỗng thì xóa luôn. */
    private static void detach(Node node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
        Bucket b = node.bucket;
        if (b.isEmpty()) {
            b.prev.next = b.next;
            b.next.prev = b.prev;
        }
    }

    @Override
    public List<Asset> getCachedAssets() {
        List<Asset> out = new ArrayList<>();
        for (Bucket b = root.next; b != root; b = b.next) {
            for (Node n = b.head.next; n != b.tail; n = n.next) out.add(n.asset);
        }
        return out;
    }
}
