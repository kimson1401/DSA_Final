package benchmark;

import java.util.Arrays;
import model.AccessResult;

/** Cộng dồn số liệu từ các AccessResult. GUI và benchmark dùng chung lớp này. */
public final class Metrics {
    /** Thời gian giả lập để đọc một asset từ bộ nhớ nhanh (ms). */
    public static final double FAST_READ_MS = 0.1;

    private int requests;
    private int hits;
    private long evictions;
    private double fetchCost;
    private long peakBytes;
    private double[] delayMs = new double[1024];
    private long[] cpuNanos = new long[1024];

    public void record(AccessResult r) {
        if (requests == delayMs.length) {
            delayMs = Arrays.copyOf(delayMs, requests * 2);
            cpuNanos = Arrays.copyOf(cpuNanos, requests * 2);
        }
        delayMs[requests] = FAST_READ_MS + r.fetchCost();
        cpuNanos[requests] = r.latencyNanos();
        requests++;
        if (r.hit()) hits++;
        evictions += r.evictedIds().size();
        fetchCost += r.fetchCost();
        peakBytes = Math.max(peakBytes, r.usedBytes());
    }

    public int requests() {
        return requests;
    }

    public int hits() {
        return hits;
    }

    public double hitRate() {
        return requests == 0 ? 0 : 100.0 * hits / requests;
    }

    public long evictions() {
        return evictions;
    }

    /** Tổng chi phí tải giả lập (ms). */
    public double fetchCost() {
        return fetchCost;
    }

    public long peakBytes() {
        return peakBytes;
    }

    /** Độ trễ mà người dùng cảm nhận: đọc nhanh + tải từ bộ nhớ chậm nếu miss (ms). */
    public double p95DelayMs() {
        if (requests == 0) return 0;
        double[] s = Arrays.copyOf(delayMs, requests);
        Arrays.sort(s);
        return s[rank95(requests)];
    }

    /** Thời gian CPU thật của một lần gọi access() (ns). */
    public long p95CpuNanos() {
        if (requests == 0) return 0;
        long[] s = Arrays.copyOf(cpuNanos, requests);
        Arrays.sort(s);
        return s[rank95(requests)];
    }

    /** Phân vị theo nearest-rank: phần tử thứ ceil(0.95 * n). */
    private static int rank95(int n) {
        return (int) Math.ceil(0.95 * n) - 1;
    }
}
