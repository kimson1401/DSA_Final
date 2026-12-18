package model;

import java.util.List;

/**
 * Kết quả của một lần truy cập cache.
 *
 * @param hit          true nếu asset đã có sẵn trong cache
 * @param fetchCost    chi phí tải giả lập (ms); bằng 0 khi hit
 * @param evictedIds   các asset bị loại, theo đúng thứ tự bị loại
 * @param latencyNanos thời gian CPU thật của thuật toán (System.nanoTime)
 * @param usedBytes    dung lượng cache đang dùng sau lần truy cập này
 */
public record AccessResult(boolean hit, double fetchCost, List<String> evictedIds,
                           long latencyNanos, long usedBytes) {
}
