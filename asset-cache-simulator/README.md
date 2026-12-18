# Asset Cache Simulator (B05)

Mô phỏng bộ nhớ đệm ảnh / texture với giới hạn cứng 16 MB. Viết bằng Java + Swing, không cần thư viện ngoài (JDK 17 trở lên).

## Chạy trong VS Code

1. Cài **Extension Pack for Java**.
2. `File > Open Folder`, chọn đúng thư mục `asset-cache-simulator` (thư mục chứa `src`).
3. Mở tab **Run and Debug** (`Ctrl+Shift+D`), chọn `1. GUI`, `2. Test` hoặc `3. Benchmark`, rồi bấm `F5`.

Không dùng VS Code: `.\run.bat`, `.\run.bat test`, `.\run.bat benchmark`.

## Cấu trúc

| Thư mục | Nội dung |
|---|---|
| `src/model` | `Asset`, `AccessResult` |
| `src/core` | `CachePolicy` (interface), 4 thuật toán, `MinHeap`, `CapacityValidator` |
| `src/workload` | Sinh 240 asset và 4 kịch bản truy cập theo seed cố định |
| `src/benchmark` | `Metrics` (số liệu), `BenchmarkRunner` (đo và xuất CSV) |
| `src/gui` | Giao diện; chỉ đọc kết quả, không tính hit/miss |
| `test` | `CacheCorrectnessTest` |
| `docs/results` | CSV kết quả, danh sách asset, các chuỗi truy cập đã dùng |
| `docs/screenshots` | Ảnh chụp giao diện |

So với kế hoạch có thêm `AbstractCache`: phần tra HashMap, đếm byte và vòng lặp loại bỏ giống hệt nhau ở cả 4 thuật toán nên chỉ viết một lần. Mỗi thuật toán con chỉ trả lời câu hỏi "loại ai trước".

## Thuật toán

N là số asset trong cache, k là số asset bị loại trong một lần nạp.

| Thuật toán | Cấu trúc dữ liệu tự viết | Loại asset nào | Hit | Miss |
|---|---|---|---|---|
| FIFO | Danh sách liên kết đơn | Vào sớm nhất | O(1) | O(1 + k) |
| LRU | Danh sách liên kết đôi | Lâu nhất chưa dùng | O(1) | O(1 + k) |
| LFU | Danh sách liên kết đôi các xô tần suất | Ít lượt dùng nhất, hòa thì lâu nhất chưa dùng | O(1) | O(1 + k) |
| GreedyDual-Size | Min-heap có lưu vị trí | `H = L + cost / size` nhỏ nhất | O(log N) | O((1 + k) log N) |

HashMap là của Java, nên các chi phí trên là trung bình. Bộ nhớ: O(N). Mỗi asset chỉ bị loại một lần cho mỗi lần được nạp, nên tính khấu hao thì mỗi request loại không quá một asset.

```
access(x):
    nếu x có trong cache: onHit(x); trả về HIT
    nếu size(x) > capacity: trả về MISS, không lưu, không loại ai
    while used + size(x) > capacity:
        v = removeVictim(); used -= size(v)
    insert(x); used += size(x); trả về MISS
```

## Dữ liệu và cách đo

- 240 asset, 6 album, kích thước 100 KB đến 2.5 MB. Chi phí tải = 5 ms + MB x 10 ms x độ phức tạp giải nén (0.5 đến 3).
- `p95_delay_ms`: độ trễ **giả lập** của request (đọc nhanh 0.1 ms, cộng chi phí tải nếu miss).
- `p95_cpu_ns`: thời gian CPU **thật** của `access()`, đo bằng `System.nanoTime()`. Đồng hồ trên Windows nhảy từng 100 ns và số này đổi giữa các lần chạy, nên chỉ dùng để so độ lớn. Các cột khác luôn lặp lại y hệt.
- Benchmark có một lượt riêng gọi `CapacityValidator` sau từng request, rồi mới làm nóng JIT và đo thời gian.

## Kết quả (10.000 request, 16 MB)

Mỗi ô là hit rate / tổng chi phí tải giả lập.

| Kịch bản | FIFO | LRU | LFU | GreedyDual-Size |
|---|---|---|---|---|
| Sequential scrolling | 0% / 192.6 s | 0% / 192.6 s | 0% / 192.6 s | 0% / 192.6 s |
| Repeated favorites | 38.4% / 137.0 s | 43.6% / 125.8 s | **57.9% / 101.2 s** | 40.7% / 127.9 s |
| Sudden scene change | 70.1% / 58.6 s | 74.6% / 48.4 s | 38.0% / 125.0 s | **77.5% / 45.3 s** |
| Random + bursts | 54.3% / 88.3 s | 54.4% / 88.1 s | 42.1% / 118.7 s | **55.2% / 87.2 s** |

- **Cuộn tuần tự:** vòng lặp 240 asset lớn hơn cache nhiều lần, nên asset nào cũng bị loại trước khi được mở lại. Cả bốn đều 0%, không riêng LRU.
- **Mục yêu thích:** LFU thắng vì nhớ được asset nào hay dùng.
- **Đổi cảnh:** LFU tệ nhất. Asset của album cũ có tần suất cao nên chiếm chỗ, asset mới luôn bị loại trước (cache pollution).
- **GreedyDual-Size không phải lúc nào cũng tốt nhất.** Nó không đếm tần suất, nên ở kịch bản favorites thua LFU rõ và thua cả LRU một chút.

## Kịch bản demo 3 phút

1. **Tính đúng.** Mode `Small example, 3 units`, bấm Step 5 lần: cả LRU và LFU loại B, request B kế tiếp bị miss. Sửa trace thành `A B B B C A D`, nhấn Enter, Step 7 lần: LRU loại B, LFU loại C.
2. **Đổi cảnh.** Mode `Gallery`, A = LRU, B = LFU. Bấm album **A**, kéo Speed lên khoảng 1.000, Run vài giây rồi Pause. Giảm Speed, bấm album **B**, Run: timeline của LFU nhiều MISS hơn hẳn và cache vẫn kẹt asset của album A.
3. **Bằng chứng.** Tab `Benchmark`, bấm `Run benchmark`, đổi biểu đồ giữa hit rate và fetch cost.

Bấm vào một ảnh trong gallery cũng tạo ra một request thật.
