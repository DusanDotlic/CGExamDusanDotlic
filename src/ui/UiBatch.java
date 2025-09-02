package ui;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/** Minimal 2D batch: solid rectangles in pixel space. */
public class UiBatch {
    private final int vao, vbo, shader;
    private final int uProjLoc, uColorLoc, uModelLoc;

    public UiBatch() {
        String vs =
                "#version 330 core\n" +
                        "layout(location=0) in vec2 aPos;\n" +
                        "uniform mat4 uProj;\n" +
                        "uniform mat4 uModel;\n" +
                        "void main(){ gl_Position = uProj * uModel * vec4(aPos,0.0,1.0); }\n";
        String fs =
                "#version 330 core\n" +
                        "out vec4 FragColor;\n" +
                        "uniform vec4 uColor;\n" +
                        "void main(){ FragColor = uColor; }\n";
        shader = compile(vs, fs);
        uProjLoc  = glGetUniformLocation(shader, "uProj");
        uModelLoc = glGetUniformLocation(shader, "uModel");
        uColorLoc = glGetUniformLocation(shader, "uColor");

        vao = glGenVertexArrays(); glBindVertexArray(vao);
        vbo = glGenBuffers(); glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, 6 * 2 * Float.BYTES, GL_DYNAMIC_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 2 * Float.BYTES, 0L);
        glBindVertexArray(0);
    }

    public void begin(int W, int H) {
        glDisable(GL_DEPTH_TEST);
        glUseProgram(shader);
        Matrix4f ortho = new Matrix4f().ortho(0, W, 0, H, -1, 1);
        glUniformMatrix4fv(uProjLoc, false, ortho.get(new float[16]));
    }

    public void end() {
        glUseProgram(0);
        glEnable(GL_DEPTH_TEST);
    }

    public void rect(float x, float y, float w, float h, float r, float g, float b, float a) {
        float[] verts = new float[]{
                x,   y,   x+w, y,   x+w, y+h,
                x,   y,   x+w, y+h, x,   y+h
        };
        FloatBuffer fb = MemoryUtil.memAllocFloat(verts.length);
        fb.put(verts).flip();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferSubData(GL_ARRAY_BUFFER, 0, fb);
        MemoryUtil.memFree(fb);

        glUniformMatrix4fv(uModelLoc, false, new Matrix4f().identity().get(new float[16]));
        glUniform4f(uColorLoc, r, g, b, a);
        glDrawArrays(GL_TRIANGLES, 0, 6);
        glBindVertexArray(0);
    }

    private static int compile(String vs, String fs) {
        int v = glCreateShader(GL_VERTEX_SHADER); glShaderSource(v, vs); glCompileShader(v); check(v);
        int f = glCreateShader(GL_FRAGMENT_SHADER); glShaderSource(f, fs); glCompileShader(f); check(f);
        int p = glCreateProgram(); glAttachShader(p, v); glAttachShader(p, f); glLinkProgram(p);
        glDeleteShader(v); glDeleteShader(f);
        return p;
    }
    private static void check(int sh) {
        if (glGetShaderi(sh, GL_COMPILE_STATUS) == GL_FALSE) {
            throw new RuntimeException(glGetShaderInfoLog(sh));
        }
    }
}
