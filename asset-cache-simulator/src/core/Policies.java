package core;

import java.util.List;

/** Tạo thuật toán theo tên, dùng chung cho GUI, benchmark và test. */
public final class Policies {
    public static final List<String> NAMES = List.of("FIFO", "LRU", "LFU", "GreedyDual-Size");

    private Policies() {
    }

    public static CachePolicy create(String name, long capacity) {
        return switch (name) {
            case "FIFO" -> new FifoCache(capacity);
            case "LRU" -> new LruCache(capacity);
            case "LFU" -> new LfuCache(capacity);
            case "GreedyDual-Size" -> new SizeAwareCache(capacity);
            default -> throw new IllegalArgumentException("Không có thuật toán: " + name);
        };
    }
}
