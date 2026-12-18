package core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import model.AccessResult;
import model.Asset;

/**
 * Phần giống nhau của cả 4 thuật toán: tra HashMap, đếm byte và vòng lặp loại bỏ.
 * Mỗi thuật toán con chỉ quyết định một việc: LOẠI AI TRƯỚC.
 *
 * @param <N> kiểu nút mà thuật toán con dùng trong cấu trúc dữ liệu riêng của nó
 */
abstract class AbstractCache<N> implements CachePolicy {
    private final String name;
    private final long capacity;
    private final Map<String, N> index = new HashMap<>();
    private long used;

    AbstractCache(String name, long capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity phải > 0");
        this.name = name;
        this.capacity = capacity;
    }

    /** Asset đã có trong cache và vừa được truy cập lại. */
    abstract void onHit(N node);

    /** Đưa asset mới vào cấu trúc dữ liệu và trả về nút của nó. */
    abstract N insert(Asset asset);

    /** Gỡ nạn nhân khỏi cấu trúc dữ liệu và trả về nó. Chỉ được gọi khi cache không rỗng. */
    abstract Asset removeVictim();

    /** Xóa cấu trúc dữ liệu riêng của thuật toán. */
    abstract void clear();

    @Override
    public final AccessResult access(Asset asset) {
        long start = System.nanoTime();

        N node = index.get(asset.id());
        if (node != null) {
            onHit(node);
            return new AccessResult(true, 0, Collections.emptyList(),
                    System.nanoTime() - start, used);
        }

        List<String> evicted = Collections.emptyList();
        // Asset lớn hơn cả cache: vẫn tải để hiển thị nhưng không lưu,
        // và không loại ai cả (loại hết cũng không đủ chỗ).
        if (asset.sizeBytes() <= capacity) {
            // Dung lượng tính theo byte nên một asset lớn có thể đẩy nhiều asset nhỏ.
            while (used + asset.sizeBytes() > capacity) {
                Asset victim = removeVictim();
                index.remove(victim.id());
                used -= victim.sizeBytes();
                if (evicted.isEmpty()) evicted = new ArrayList<>();
                evicted.add(victim.id());
            }
            index.put(asset.id(), insert(asset));
            used += asset.sizeBytes();
        }
        return new AccessResult(false, asset.fetchCost(), evicted,
                System.nanoTime() - start, used);
    }

    @Override
    public final void reset() {
        index.clear();
        used = 0;
        clear();
    }

    @Override
    public final String getName() {
        return name;
    }

    @Override
    public final long getUsedBytes() {
        return used;
    }

    @Override
    public final long getCapacityBytes() {
        return capacity;
    }
}
