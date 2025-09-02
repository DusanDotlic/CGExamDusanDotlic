package engine;

import org.lwjgl.opengl.GL11;

public class Renderer {
    public void init() { GL11.glEnable(GL11.GL_DEPTH_TEST); }

    public void clear(float r, float g, float b, float a) {
        GL11.glClearColor(r, g, b, a);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    }

    public void cleanup() {}
}
