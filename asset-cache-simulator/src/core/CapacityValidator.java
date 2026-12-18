package core;

import java.util.HashSet;
import java.util.Set;
import model.Asset;

/** Kiểm tra bất biến của cache bằng cách cộng lại từ đầu, không tin vào biến đếm của cache. */
public final class CapacityValidator {
    private CapacityValidator() {
    }

    /** Ném IllegalStateException nếu cache vượt dung lượng, đếm sai byte hoặc chứa asset trùng. */
    public static void check(CachePolicy cache) {
        long sum = 0;
        Set<String> seen = new HashSet<>();
        for (Asset a : cache.getCachedAssets()) {
            if (!seen.add(a.id())) fail(cache, "asset trùng " + a.id());
            sum += a.sizeBytes();
        }
        if (sum != cache.getUsedBytes()) {
            fail(cache, "đếm sai byte: usedBytes=" + cache.getUsedBytes() + ", thực tế=" + sum);
        }
        if (sum > cache.getCapacityBytes()) {
            fail(cache, "vượt dung lượng: " + sum + " > " + cache.getCapacityBytes());
        }
    }

    private static void fail(CachePolicy cache, String why) {
        throw new IllegalStateException(cache.getName() + ": " + why);
    }
}
