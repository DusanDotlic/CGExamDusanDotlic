package engine;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL20.*;

public class Shader {
    private final int programId;

    public Shader(String vertexSource, String fragmentSource) {
        int vs = compile(GL20.GL_VERTEX_SHADER, vertexSource);
        int fs = compile(GL20.GL_FRAGMENT_SHADER, fragmentSource);

        programId = glCreateProgram();
        glAttachShader(programId, vs);
        glAttachShader(programId, fs);
        glLinkProgram(programId);

        if (glGetProgrami(programId, GL_LINK_STATUS) == 0) {
            throw new RuntimeException("Shader link error: " + glGetProgramInfoLog(programId));
        }

        glDetachShader(programId, vs);
        glDetachShader(programId, fs);
        glDeleteShader(vs);
        glDeleteShader(fs);
    }

    private int compile(int type, String src) {
        int id = glCreateShader(type);
        glShaderSource(id, src);
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) == 0) {
            throw new RuntimeException("Shader compile error (" +
                    (type == GL_VERTEX_SHADER ? "VERTEX" : "FRAGMENT") + "): " + glGetShaderInfoLog(id));
        }
        return id;
    }

    public void bind() { glUseProgram(programId); }
    public void unbind() { glUseProgram(0); }
    public void cleanup() { glDeleteProgram(programId); }

    private int uniformLoc(String name) { return glGetUniformLocation(programId, name); }

    public void set(String name, Matrix4f mat) {
        int loc = uniformLoc(name);
        if (loc < 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer fb = stack.mallocFloat(16);
            mat.get(fb);
            glUniformMatrix4fv(loc, false, fb);
        }
    }

    public void set(String name, Vector3f v) {
        int loc = uniformLoc(name);
        if (loc < 0) return;
        glUniform3f(loc, v.x, v.y, v.z);
    }

    public void set(String name, float f) {
        int loc = uniformLoc(name);
        if (loc < 0) return;
        glUniform1f(loc, f);
    }

    public void set(String name, int i) {
        int loc = uniformLoc(name);
        if (loc < 0) return;
        glUniform1i(loc, i);
    }
}
