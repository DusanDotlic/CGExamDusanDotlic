package engine;

public class Input {
    private final Window window;
    private final boolean[] lastKeys = new boolean[512];

    public Input(Window window) { this.window = window; }

    public void endFrame() {
        for (int i = 0; i < lastKeys.length; i++) {
            lastKeys[i] = window.isKeyPressed(i);
        }
    }

    public boolean pressed(int key) {
        boolean now = window.isKeyPressed(key);
        boolean before = lastKeys[key];
        return now && !before;
    }

    public boolean isDown(int key) { return window.isKeyPressed(key); }
}
