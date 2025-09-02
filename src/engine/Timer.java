package engine;

public class Timer {
    private double last;

    public void init() { last = now(); }

    public float getDelta() {
        double t = now();
        float dt = (float)(t - last);
        last = t;
        return dt;
    }

    private double now() { return System.nanoTime() / 1_000_000_000.0; }
}
