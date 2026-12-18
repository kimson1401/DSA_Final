package workload;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import model.Asset;

/**
 * Sinh tập asset và chuỗi truy cập. Cùng seed thì luôn ra cùng kết quả,
 * nên mọi thuật toán được so sánh trên đúng một chuỗi như nhau.
 */
public final class WorkloadGenerator {
    public static final int ASSET_COUNT = 240;
    public static final int SCENES = 6;
    public static final int SCENE_SIZE = ASSET_COUNT / SCENES;
    public static final long DEFAULT_SEED = 2026;

    private static final long MIN_SIZE = 100 * 1024;
    private static final long MAX_SIZE = 2560 * 1024;
    private static final double SEEK_MS = 5;
    private static final double MS_PER_MB = 10;
    private static final int PHASES = 5;

    private final List<Asset> assets;
    private final long seed;

    public WorkloadGenerator(long seed) {
        this.seed = seed;
        this.assets = Collections.unmodifiableList(makeAssets(new Random(seed)));
    }

    public List<Asset> assets() {
        return assets;
    }

    /**
     * Kích thước 100 KB - 2.5 MB theo phân bố log-đều (nhiều ảnh nhỏ, ít ảnh lớn).
     * Chi phí = thời gian tìm + thời gian đọc * độ phức tạp giải nén (0.5 - 3 lần),
     * nên hai asset cùng kích thước vẫn có thể có chi phí tải khác nhau.
     */
    private static List<Asset> makeAssets(Random rnd) {
        List<Asset> out = new ArrayList<>();
        for (int i = 0; i < ASSET_COUNT; i++) {
            int scene = i / SCENE_SIZE;
            long size = Math.round(MIN_SIZE
                    * Math.pow((double) MAX_SIZE / MIN_SIZE, rnd.nextDouble()));
            double mb = size / (1024.0 * 1024);
            double decode = 0.5 + 2.5 * rnd.nextDouble();
            double cost = SEEK_MS + mb * MS_PER_MB * decode;
            Color c = Color.getHSBColor(scene / (float) SCENES + 0.55f,
                    0.30f + 0.25f * rnd.nextFloat(), 0.55f + 0.25f * rnd.nextFloat());
            out.add(new Asset(String.format("%c%02d", 'A' + scene, i % SCENE_SIZE + 1),
                    "Album " + (char) ('A' + scene) + " #" + (i % SCENE_SIZE + 1),
                    size, Math.round(cost * 100) / 100.0, scene,
                    String.format("#%06X", c.getRGB() & 0xFFFFFF)));
        }
        return out;
    }

    public List<Asset> trace(Workload workload, int length) {
        Random rnd = new Random(seed * 31 + workload.ordinal());
        return switch (workload) {
            case SEQUENTIAL -> sequential(length);
            case FAVORITES -> favorites(length, rnd);
            case SCENE_CHANGE -> sceneChange(length, rnd);
            case RANDOM_BURSTY -> randomBursty(length, rnd);
        };
    }

    /** Cuộn từ đầu đến cuối thư viện rồi quay lại từ đầu. */
    private List<Asset> sequential(int length) {
        List<Asset> out = new ArrayList<>(length);
        for (int i = 0; i < length; i++) out.add(assets.get(i % ASSET_COUNT));
        return out;
    }

    /** 80% truy cập rơi vào 20% asset nóng; trong nhóm nóng, hạng càng cao càng hay được mở. */
    private List<Asset> favorites(int length, Random rnd) {
        List<Asset> order = new ArrayList<>(assets);
        Collections.shuffle(order, rnd);
        int hot = ASSET_COUNT / 5;
        double[] cdf = zipfCdf(hot);
        List<Asset> out = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            int k = rnd.nextDouble() < 0.8 ? sample(cdf, rnd)
                    : hot + rnd.nextInt(ASSET_COUNT - hot);
            out.add(order.get(k));
        }
        return out;
    }

    /** Chia chuỗi thành 5 đoạn, mỗi đoạn ở một album; hết đoạn thì nhảy hẳn sang album khác. */
    private List<Asset> sceneChange(int length, Random rnd) {
        List<Asset> out = new ArrayList<>(length);
        for (int phase = 0; phase < PHASES; phase++) {
            int end = (int) ((long) length * (phase + 1) / PHASES);
            out.addAll(scene(phase % SCENES, end - out.size(), rnd));
        }
        return out;
    }

    /** Chuỗi truy cập chỉ trong một album; GUI dùng khi người dùng bấm đổi cảnh. */
    public List<Asset> sceneTrace(int scene, int length) {
        return scene(scene, length, new Random(seed * 31 + 100 + scene));
    }

    private List<Asset> scene(int scene, int length, Random rnd) {
        List<Asset> order = new ArrayList<>(
                assets.subList(scene * SCENE_SIZE, (scene + 1) * SCENE_SIZE));
        Collections.shuffle(order, rnd);
        double[] cdf = zipfCdf(SCENE_SIZE);
        List<Asset> out = new ArrayList<>(length);
        for (int i = 0; i < length; i++) out.add(order.get(sample(cdf, rnd)));
        return out;
    }

    /** Truy cập ngẫu nhiên đều, thỉnh thoảng có đợt 20-60 request dồn vào 3-6 asset. */
    private List<Asset> randomBursty(int length, Random rnd) {
        List<Asset> out = new ArrayList<>(length);
        while (out.size() < length) {
            if (rnd.nextDouble() < 0.03) {
                List<Asset> group = new ArrayList<>();
                int groupSize = 3 + rnd.nextInt(4);
                for (int i = 0; i < groupSize; i++) group.add(anyAsset(rnd));
                int burst = 20 + rnd.nextInt(41);
                for (int i = 0; i < burst && out.size() < length; i++) {
                    out.add(group.get(rnd.nextInt(groupSize)));
                }
            } else {
                out.add(anyAsset(rnd));
            }
        }
        return out;
    }

    private Asset anyAsset(Random rnd) {
        return assets.get(rnd.nextInt(ASSET_COUNT));
    }

    /** Xác suất tích lũy của phân bố Zipf: hạng k có trọng số 1/k. */
    private static double[] zipfCdf(int n) {
        double[] cdf = new double[n];
        double sum = 0;
        for (int k = 0; k < n; k++) cdf[k] = sum += 1.0 / (k + 1);
        for (int k = 0; k < n; k++) cdf[k] /= sum;
        return cdf;
    }

    private static int sample(double[] cdf, Random rnd) {
        double u = rnd.nextDouble();
        int k = 0;
        while (k < cdf.length - 1 && cdf[k] < u) k++;
        return k;
    }

    /** Asset 1 đơn vị, dùng cho ví dụ nhỏ trong đề. "A, B, C" hay "A B C" đều được. */
    public static List<Asset> unitTrace(String text) {
        List<Asset> out = new ArrayList<>();
        for (String id : text.trim().toUpperCase().split("[\\s,;]+")) {
            if (id.isEmpty()) continue;
            Color c = Color.getHSBColor((id.hashCode() * 0.137f) % 1f, 0.4f, 0.7f);
            out.add(new Asset(id, "Asset " + id, 1, 10, 0,
                    String.format("#%06X", c.getRGB() & 0xFFFFFF)));
        }
        return out;
    }
}
