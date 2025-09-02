package engine;

import org.joml.Vector3f;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/** Minimal GL_LINES mesh with per-vertex color. Format: pos(3), color(3). */
public class LineMesh {
    private final int vaoId;
    private final int vboId;
    private final int eboId;     // optional (used here)
    private final int indexCount;

    private LineMesh(int vaoId, int vboId, int eboId, int indexCount) {
        this.vaoId = vaoId;
        this.vboId = vboId;
        this.eboId = eboId;
        this.indexCount = indexCount;
    }

    public void draw() {
        glBindVertexArray(vaoId);
        glDrawElements(GL_LINES, indexCount, GL_UNSIGNED_INT, 0L);
        glBindVertexArray(0);
    }

    public void cleanup() {
        glDeleteBuffers(vboId);
        glDeleteBuffers(eboId);
        glDeleteVertexArrays(vaoId);
    }

    /** Build a line mesh from arrays. verts format: [x,y,z, r,g,b, ...] */
    public static LineMesh from(float[] verts, int[] indices) {
        int vao = glGenVertexArrays();
        glBindVertexArray(vao);

        int vbo = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        FloatBuffer vbuf = BufferUtils.createFloatBuffer(verts.length);
        vbuf.put(verts).flip();
        glBufferData(GL_ARRAY_BUFFER, vbuf, GL_STATIC_DRAW);

        int ebo = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        IntBuffer ibuf = BufferUtils.createIntBuffer(indices.length);
        ibuf.put(indices).flip();
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, ibuf, GL_STATIC_DRAW);

        int stride = 6 * Float.BYTES;
        long offPos   = 0L;
        long offColor = 3L * Float.BYTES;

        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, offPos);
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 3, GL_FLOAT, false, stride, offColor);

        glBindVertexArray(0);
        return new LineMesh(vao, vbo, ebo, indices.length);
    }

    /** Quick helper to make a uniform-colored vertex (pos + color). */
    public static void put(float[] arr, int base, float x, float y, float z, Vector3f c) {
        arr[base]   = x; arr[base+1] = y; arr[base+2] = z;
        arr[base+3] = c.x; arr[base+4] = c.y; arr[base+5] = c.z;
    }
}
