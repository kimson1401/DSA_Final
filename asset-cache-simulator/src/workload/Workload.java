package workload;

/** Các kịch bản truy cập mà người dùng có thể chọn. */
public enum Workload {
    SEQUENTIAL("Sequential scrolling"),
    FAVORITES("Repeated favorites (80/20)"),
    SCENE_CHANGE("Sudden scene change"),
    RANDOM_BURSTY("Random + bursts");

    private final String label;

    Workload(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
