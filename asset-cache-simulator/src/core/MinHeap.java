package core;

import java.util.ArrayList;
import java.util.List;

/**
 * Min-heap nhị phân tự viết, có lưu vị trí của từng phần tử.
 * Nhờ biết vị trí nên đổi độ ưu tiên của phần tử bất kỳ chỉ mất O(log N), không phải tìm O(N).
 */
final class MinHeap<T extends MinHeap.Item<T>> {
    abstract static class Item<T> implements Comparable<T> {
        private int pos = -1;
    }

    private final List<T> a = new ArrayList<>();

    boolean isEmpty() {
        return a.isEmpty();
    }

    void add(T item) {
        a.add(item);
        siftUp(item, a.size() - 1);
    }

    T removeMin() {
        T min = a.get(0);
        T last = a.remove(a.size() - 1);
        if (!a.isEmpty()) siftDown(last, 0);
        ((Item<T>) min).pos = -1;
        return min;
    }

    /** Gọi sau khi khóa của item đã thay đổi. */
    void update(T item) {
        siftUp(item, ((Item<T>) item).pos);
        siftDown(item, ((Item<T>) item).pos);
    }

    void clear() {
        a.clear();
    }

    List<T> items() {
        return new ArrayList<>(a);
    }

    private void siftUp(T item, int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (item.compareTo(a.get(parent)) >= 0) break;
            place(a.get(parent), i);
            i = parent;
        }
        place(item, i);
    }

    private void siftDown(T item, int i) {
        while (2 * i + 1 < a.size()) {
            int child = 2 * i + 1;
            if (child + 1 < a.size() && a.get(child + 1).compareTo(a.get(child)) < 0) child++;
            if (item.compareTo(a.get(child)) <= 0) break;
            place(a.get(child), i);
            i = child;
        }
        place(item, i);
    }

    private void place(T item, int i) {
        a.set(i, item);
        ((Item<T>) item).pos = i;
    }
}
