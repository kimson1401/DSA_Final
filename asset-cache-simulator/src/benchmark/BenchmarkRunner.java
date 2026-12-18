package benchmark;

import core.CachePolicy;
import core.CapacityValidator;
import core.Policies;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import model.Asset;
import workload.Workload;
import workload.WorkloadGenerator;

/** Chạy 4 thuật toán trên cùng các chuỗi truy cập và xuất CSV. Không dùng GUI. */
public final class BenchmarkRunner {
    private static final int WARMUP_RUNS = 5;
    private static final int TIMED_RUNS = 5;

    /** Một dòng kết quả: một thuật toán trên một kịch bản. */
    public record Row(Workload workload, String policy, int requests, double hitRate,
                      double fetchCostMs, long evictions, double p95DelayMs,
                      long p95CpuNanos, long peakBytes) {
    }

    private BenchmarkRunner() {
    }

    public static List<Row> runAll(WorkloadGenerator gen, int requests, long capacity) {
        List<Row> rows = new ArrayList<>();
        for (Workload w : Workload.values()) {
            List<Asset> trace = gen.trace(w, requests);
            for (String policy : Policies.NAMES) rows.add(run(w, policy, trace, capacity));
        }
        return rows;
    }

    private static Row run(Workload w, String policy, List<Asset> trace, long capacity) {
        CachePolicy cache = Policies.create(policy, capacity);

        // Lượt 1: kiểm tra bất biến sau MỌI request. Không đo thời gian ở lượt này.
        for (Asset a : trace) {
            cache.access(a);
            CapacityValidator.check(cache);
        }

        // Làm nóng JIT, rồi đo nhiều lượt và lấy trung vị p95 để giảm nhiễu từ máy.
        for (int i = 0; i < WARMUP_RUNS; i++) replay(cache, trace);
        long[] p95 = new long[TIMED_RUNS];
        Metrics m = null;
        for (int i = 0; i < TIMED_RUNS; i++) {
            m = replay(cache, trace);
            p95[i] = m.p95CpuNanos();
        }
        Arrays.sort(p95);
        return new Row(w, policy, m.requests(), m.hitRate(), m.fetchCost(), m.evictions(),
                m.p95DelayMs(), p95[TIMED_RUNS / 2], m.peakBytes());
    }

    private static Metrics replay(CachePolicy cache, List<Asset> trace) {
        cache.reset();
        Metrics m = new Metrics();
        for (Asset a : trace) m.record(cache.access(a));
        return m;
    }

    public static void writeCsv(List<Row> rows, Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("workload,policy,requests,hit_rate_pct,fetch_cost_ms,evictions,"
                + "p95_delay_ms,p95_cpu_ns,peak_bytes");
        for (Row r : rows) {
            lines.add(String.format(Locale.ROOT, "%s,%s,%d,%.2f,%.2f,%d,%.2f,%d,%d",
                    r.workload().name(), r.policy(), r.requests(), r.hitRate(), r.fetchCostMs(),
                    r.evictions(), r.p95DelayMs(), r.p95CpuNanos(), r.peakBytes()));
        }
        write(file, lines);
    }

    /** Lưu lại asset và chuỗi truy cập đã dùng để người khác chạy lại được. */
    private static void writeInputs(WorkloadGenerator gen, int requests, Path dir)
            throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("id,name,size_bytes,fetch_cost_ms,scene");
        for (Asset a : gen.assets()) {
            lines.add(String.format(Locale.ROOT, "%s,%s,%d,%.2f,%d",
                    a.id(), a.name(), a.sizeBytes(), a.fetchCost(), a.sceneGroup()));
        }
        write(dir.resolve("assets.csv"), lines);
        for (Workload w : Workload.values()) {
            lines = new ArrayList<>();
            lines.add("request,asset_id");
            int i = 0;
            for (Asset a : gen.trace(w, requests)) lines.add(++i + "," + a.id());
            write(dir.resolve("trace_" + w.name().toLowerCase(Locale.ROOT) + ".csv"), lines);
        }
    }

    private static void write(Path file, List<String> lines) throws IOException {
        if (file.toAbsolutePath().getParent() != null) {
            Files.createDirectories(file.toAbsolutePath().getParent());
        }
        Files.write(file, lines);
    }

    /** Tham số tùy chọn: số request mỗi kịch bản (mặc định chạy cả 10000 và 50000). */
    public static void main(String[] args) throws IOException {
        int[] sizes = args.length > 0 ? new int[] {Integer.parseInt(args[0])}
                : new int[] {10_000, 50_000};
        WorkloadGenerator gen = new WorkloadGenerator(WorkloadGenerator.DEFAULT_SEED);
        Path dir = Path.of("docs", "results");
        for (int n : sizes) {
            List<Row> rows = runAll(gen, n, CachePolicy.DEFAULT_CAPACITY);
            System.out.printf("%n%d requests, cache 16 MB%n", n);
            System.out.printf("%-28s %-16s %8s %14s %10s %10s %9s %12s%n", "Workload", "Policy",
                    "Hit %", "Fetch (ms)", "Evictions", "p95 (ms)", "p95 (ns)", "Peak bytes");
            for (Row r : rows) {
                System.out.printf(Locale.ROOT, "%-28s %-16s %8.2f %14.1f %10d %10.2f %9d %12d%n",
                        r.workload(), r.policy(), r.hitRate(), r.fetchCostMs(), r.evictions(),
                        r.p95DelayMs(), r.p95CpuNanos(), r.peakBytes());
            }
            writeCsv(rows, dir.resolve("benchmark_" + n + ".csv"));
        }
        writeInputs(gen, sizes[0], dir);
        System.out.println("\nCSV: " + dir);
    }
}
