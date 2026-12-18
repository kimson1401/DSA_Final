package model;

/**
 * Một tài nguyên (ảnh / texture) nằm trên bộ nhớ chậm. Bất biến.
 *
 * @param sizeBytes  dung lượng chiếm trong cache (byte)
 * @param fetchCost  chi phí tải giả lập từ bộ nhớ chậm (ms)
 * @param sceneGroup album / cảnh chứa tài nguyên, bắt đầu từ 0
 * @param colorHex   màu vẽ thumbnail, dạng "#RRGGBB"
 */
public record Asset(String id, String name, long sizeBytes, double fetchCost,
                    int sceneGroup, String colorHex) {
    public Asset {
        if (sizeBytes <= 0) throw new IllegalArgumentException("sizeBytes phải > 0: " + id);
        if (fetchCost < 0) throw new IllegalArgumentException("fetchCost phải >= 0: " + id);
    }
}
