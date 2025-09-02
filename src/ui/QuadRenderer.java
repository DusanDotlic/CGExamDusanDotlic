package ui;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

public class QuadRenderer {
    private int vao, vbo;
    private int prog, uProjLoc;

    private final Matrix4f ortho = new Matrix4f();

    public void init(int framebufferW, int framebufferH) {
        // Simple color shader
        prog = compile(
                "#version 330 core\n" +
                        "layout(location=0) in vec2 aPos;\n" +
                        "layout(location=1) in vec4 aColor;\n" +
                        "uniform mat4 uProj;\n" +
                        "out vec4 vColor;\n" +
                        "void main(){ vColor=aColor; gl_Position = uProj * vec4(aPos,0.0,1.0); }\n",
                "#version 330 core\n" +
                        "in vec4 vColor;\n" +
                        "out vec4 FragColor;\n" +
                        "void main(){ FragColor = vColor; }\n"
        );
        uProjLoc = glGetUniformLocation(prog, "uProj");

        vao = glGenVertexArrays();
        glBindVertexArray(vao);
        vbo = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, 1024 * 64, GL_DYNAMIC_DRAW); // 64KB

        int stride = (2 + 4) * Float.BYTES;
        glEnableVertexAttribArray(0); glVertexAttribPointer(0, 2, GL_FLOAT, false, stride, 0L);
        glEnableVertexAttribArray(1); glVertexAttribPointer(1, 4, GL_FLOAT, false, stride, 2L*Float.BYTES);
        glBindVertexArray(0);

        setOrtho(framebufferW, framebufferH);
    }

    public void setOrtho(int w, int h) {
        // Y-down
        ortho.identity().ortho(0, w, h, 0, -1, 1);
    }

    public void fillRect(float x, float y, float w, float h, Vector4f color) {
        FloatBuffer fb = BufferUtils.createFloatBuffer(6 * (2+4));
        // 2 triangles:
        put(fb, x,     y,     color);
        put(fb, x + w, y,     color);
        put(fb, x + w, y + h, color);

        put(fb, x,     y,     color);
        put(fb, x + w, y + h, color);
        put(fb, x,     y + h, color);
        fb.flip();

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDisable(GL_DEPTH_TEST);

        glUseProgram(prog);
        FloatBuffer m = BufferUtils.createFloatBuffer(16);
        ortho.get(m);
        glUniformMatrix4fv(uProjLoc, false, m);

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferSubData(GL_ARRAY_BUFFER, 0, fb);
        glDrawArrays(GL_TRIANGLES, 0, 6);
        glBindVertexArray(0);
        glUseProgram(0);
    }

    private static void put(FloatBuffer fb, float x, float y, Vector4f c) {
        fb.put(x).put(y).put(c.x).put(c.y).put(c.z).put(c.w);
    }

    public void cleanup() {
        if (vao != 0) glDeleteVertexArrays(vao);
        if (vbo != 0) glDeleteBuffers(vbo);
        if (prog != 0) glDeleteProgram(prog);
    }

    private static int compile(String vs, String fs) {
        int v = glCreateShader(GL_VERTEX_SHADER);
        glShaderSource(v, vs); glCompileShader(v);
        if (glGetShaderi(v, GL_COMPILE_STATUS) != GL_TRUE) throw new RuntimeException(glGetShaderInfoLog(v));
        int f = glCreateShader(GL_FRAGMENT_SHADER);
        glShaderSource(f, fs); glCompileShader(f);
        if (glGetShaderi(f, GL_COMPILE_STATUS) != GL_TRUE) throw new RuntimeException(glGetShaderInfoLog(f));
        int p = glCreateProgram();
        glAttachShader(p, v); glAttachShader(p, f);
        glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) != GL_TRUE) throw new RuntimeException(glGetProgramInfoLog(p));
        glDeleteShader(v); glDeleteShader(f);
        return p;
    }
}
