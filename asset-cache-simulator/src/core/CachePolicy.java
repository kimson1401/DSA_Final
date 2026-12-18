package core;

import java.util.List;
import model.AccessResult;
import model.Asset;

/** Hợp đồng chung cho mọi thuật toán cache. Không phụ thuộc GUI. */
public interface CachePolicy {
    long DEFAULT_CAPACITY = 16L * 1024 * 1024;

    String getName();

    /** Xử lý một request: hit thì cập nhật thứ tự ưu tiên, miss thì loại bớt rồi nạp. */
    AccessResult access(Asset asset);

    long getUsedBytes();

    long getCapacityBytes();

    /** Các asset trong cache, sắp theo thứ tự sẽ bị loại: phần tử đầu là nạn nhân kế tiếp. */
    List<Asset> getCachedAssets();

    void reset();
}
