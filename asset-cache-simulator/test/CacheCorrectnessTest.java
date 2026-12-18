import core.CachePolicy;
import core.CapacityValidator;
import core.Policies;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import model.AccessResult;
import model.Asset;
import workload.Workload;
import workload.WorkloadGenerator;

/** Test không cần thư viện ngoài. Chạy main(); thoát với mã 1 nếu có test sai. */
public final class CacheCorrectnessTest {
    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        exampleFromBrief();
        figure20();
        oversizedAsset();
        largeAssetEvictsMany();
        exactFit();
        repeatedAccess();
        greedyDualKeepsExpensive();
        resetClearsEverything();
        workloadShape();
        matchesNaiveModel();
        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    /** Ví dụ trang 2 của đề: 3 đơn vị, A B C A D rồi B. */
    private static void exampleFromBrief() {
        // Khi D đến: LRU thấy B lâu nhất chưa dùng. LFU có A=2, B=1, C=1; B và C hòa nên
        // loại B (lâu chưa dùng hơn). FIFO loại A vì A vào đầu tiên.
        Map<String, String> victim = Map.of("FIFO", "A", "LRU", "B", "LFU", "B",
                "GreedyDual-Size", "B");
        for (String p : Policies.NAMES) {
            CachePolicy c = Policies.create(p, 3);
            AccessResult d = play(c, "A B C A D");
            eq(p + ": A B C A D loại", List.of(victim.get(p)), d.evictedIds());
            eq(p + ": vẫn giữ 3 đơn vị", 3L, c.getUsedBytes());
            AccessResult b = play(c, "B");
            eq(p + ": request B kế tiếp hit?", p.equals("FIFO"), b.hit());
        }
    }

    /** Figure 20 trang 1: A B B B C A D. LRU loại B, LFU loại C. */
    private static void figure20() {
        eq("Figure 20: LRU loại B", List.of("B"),
                play(Policies.create("LRU", 3), "A B B B C A D").evictedIds());
        eq("Figure 20: LFU loại C", List.of("C"),
                play(Policies.create("LFU", 3), "A B B B C A D").evictedIds());
    }

    private static void oversizedAsset() {
        for (String p : Policies.NAMES) {
            CachePolicy c = Policies.create(p, 100);
            c.access(asset("a", 60, 1));
            AccessResult r = c.access(asset("big", 101, 9));
            eq(p + ": asset quá lớn là miss, không loại ai", true,
                    !r.hit() && r.fetchCost() == 9 && r.evictedIds().isEmpty());
            eq(p + ": asset quá lớn không được lưu", 60L, c.getUsedBytes());
            eq(p + ": asset cũ vẫn còn", true, c.access(asset("a", 60, 1)).hit());
        }
    }

    private static void largeAssetEvictsMany() {
        for (String p : Policies.NAMES) {
            CachePolicy c = Policies.create(p, 100);
            for (int i = 0; i < 10; i++) c.access(asset("s" + i, 10, 10));
            AccessResult r = c.access(asset("big", 35, 10));
            eq(p + ": asset 35 đẩy 4 asset cỡ 10", List.of("s0", "s1", "s2", "s3"),
                    r.evictedIds());
            eq(p + ": dùng 95/100", 95L, c.getUsedBytes());
        }
    }

    private static void exactFit() {
        for (String p : Policies.NAMES) {
            CachePolicy c = Policies.create(p, 100);
            c.access(asset("a", 40, 1));
            eq(p + ": vừa khít không loại ai", 0, c.access(asset("b", 60, 1)).evictedIds().size());
            eq(p + ": asset bằng cả cache loại hết", 2,
                    c.access(asset("full", 100, 1)).evictedIds().size());
            eq(p + ": đầy đúng 100", 100L, c.getUsedBytes());
        }
    }

    private static void repeatedAccess() {
        for (String p : Policies.NAMES) {
            CachePolicy c = Policies.create(p, 3);
            int hits = 0;
            for (int i = 0; i < 1000; i++) if (play(c, "A").hit()) hits++;
            eq(p + ": lặp 1000 lần có 999 hit", 999, hits);
            eq(p + ": chỉ chiếm 1 đơn vị", 1L, c.getUsedBytes());
        }
    }

    private static void greedyDualKeepsExpensive() {
        CachePolicy c = Policies.create("GreedyDual-Size", 100);
        c.access(asset("expensive", 50, 500));
        c.access(asset("cheap", 50, 5));
        eq("GDS: loại asset rẻ dù mới hơn", List.of("cheap"),
                c.access(asset("new", 50, 5)).evictedIds());
    }

    private static void resetClearsEverything() {
        for (String p : Policies.NAMES) {
            CachePolicy c = Policies.create(p, 3);
            List<String> first = evictions(c, "A B C A D B E A");
            c.reset();
            eq(p + ": reset về rỗng", true, c.getUsedBytes() == 0 && c.getCachedAssets().isEmpty());
            eq(p + ": chạy lại cho kết quả y hệt", first, evictions(c, "A B C A D B E A"));
        }
    }

    private static void workloadShape() {
        WorkloadGenerator g = new WorkloadGenerator(7);
        eq("có ít nhất 200 asset", true, g.assets().size() >= 200);
        eq("id không trùng", (long) g.assets().size(),
                g.assets().stream().map(Asset::id).distinct().count());
        for (Workload w : Workload.values()) {
            eq(w + ": đủ 10000 request", 10_000, g.trace(w, 10_000).size());
            eq(w + ": cùng seed cho cùng chuỗi", g.trace(w, 10_000),
                    new WorkloadGenerator(7).trace(w, 10_000));
        }
        // 20% asset được mở nhiều nhất phải nhận khoảng 80% truy cập.
        Map<String, Integer> count = new HashMap<>();
        for (Asset a : g.trace(Workload.FAVORITES, 10_000)) count.merge(a.id(), 1, Integer::sum);
        int top = count.values().stream().sorted((x, y) -> y - x).limit(48)
                .mapToInt(Integer::intValue).sum();
        eq("favorites: 20% nóng nhận 75-90% (thực tế " + top / 100.0 + "%)", true,
                top >= 7500 && top <= 9000);
    }

    /** So từng request với bản cài đặt ngây thơ O(N), viết độc lập với phần lõi. */
    private static void matchesNaiveModel() {
        for (String p : Policies.NAMES) {
            boolean same = true;
            for (int seed = 0; seed < 50 && same; seed++) {
                Random rnd = new Random(seed);
                List<Asset> pool = new ArrayList<>();
                for (int i = 0; i < 30; i++) {
                    pool.add(asset("x" + i, 1 + rnd.nextInt(120), rnd.nextInt(50)));
                }
                CachePolicy fast = Policies.create(p, 300);
                if (seed % 2 == 0) fast = Policies.create(p, 100); // có asset lớn hơn cache
                Naive slow = new Naive(p, fast.getCapacityBytes());
                for (int i = 0; i < 3000 && same; i++) {
                    Asset a = pool.get(Math.min(rnd.nextInt(30), rnd.nextInt(30)));
                    AccessResult r = fast.access(a);
                    CapacityValidator.check(fast);
                    same = r.evictedIds().equals(slow.access(a)) && r.hit() == slow.hit;
                }
            }
            eq(p + ": khớp bản ngây thơ trên 150000 request ngẫu nhiên", true, same);
        }
    }

    private static final class Naive {
        private static final class Entry {
            Asset asset;
            long inserted;
            long used;
            long freq;
            double h;
        }

        final String policy;
        final long capacity;
        final List<Entry> entries = new ArrayList<>();
        long clock;
        double inflation;
        boolean hit;

        Naive(String policy, long capacity) {
            this.policy = policy;
            this.capacity = capacity;
        }

        List<String> access(Asset a) {
            clock++;
            List<String> evicted = new ArrayList<>();
            Entry found = null;
            for (Entry e : entries) if (e.asset.id().equals(a.id())) found = e;
            hit = found != null;
            if (!hit) {
                if (a.sizeBytes() > capacity) return evicted;
                while (entries.stream().mapToLong(e -> e.asset.sizeBytes()).sum()
                        + a.sizeBytes() > capacity) {
                    Entry worst = entries.get(0);
                    for (Entry e : entries) if (before(e, worst)) worst = e;
                    entries.remove(worst);
                    inflation = worst.h;
                    evicted.add(worst.asset.id());
                }
                found = new Entry();
                found.asset = a;
                found.inserted = clock;
                entries.add(found);
            }
            found.used = clock;
            found.freq++;
            found.h = inflation + a.fetchCost() / (a.sizeBytes() / (1024.0 * 1024));
            return evicted;
        }

        boolean before(Entry x, Entry y) {
            return switch (policy) {
                case "FIFO" -> x.inserted < y.inserted;
                case "LRU" -> x.used < y.used;
                case "LFU" -> x.freq != y.freq ? x.freq < y.freq : x.used < y.used;
                default -> x.h != y.h ? x.h < y.h : x.used < y.used;
            };
        }
    }

    private static Asset asset(String id, long size, double cost) {
        return new Asset(id, id, size, cost, 0, "#808080");
    }

    /** Chạy cả chuỗi, trả về kết quả của request cuối. */
    private static AccessResult play(CachePolicy c, String trace) {
        AccessResult last = null;
        for (Asset a : WorkloadGenerator.unitTrace(trace)) {
            last = c.access(a);
            CapacityValidator.check(c);
        }
        return last;
    }

    private static List<String> evictions(CachePolicy c, String trace) {
        List<String> out = new ArrayList<>();
        for (Asset a : WorkloadGenerator.unitTrace(trace)) out.addAll(c.access(a).evictedIds());
        return out;
    }

    private static void eq(String name, Object expected, Object actual) {
        if (expected.equals(actual)) {
            passed++;
            System.out.println("PASS  " + name);
        } else {
            failed++;
            System.out.println("FAIL  " + name + ": mong đợi " + expected + ", nhận " + actual);
        }
    }
}
