package engine;

import org.joml.Vector3f;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

public class Mesh {
    private final int vaoId;
    private final int vboId;
    private final int eboId;
    private final int indexCount;

    // Local-space AABB (computed from positions only)
    private final Vector3f minLocal = new Vector3f();
    private final Vector3f maxLocal = new Vector3f();

    private Mesh(int vaoId, int vboId, int eboId, int indexCount,
                 Vector3f minLocal, Vector3f maxLocal) {
        this.vaoId = vaoId;
        this.vboId = vboId;
        this.eboId = eboId;
        this.indexCount = indexCount;
        this.minLocal.set(minLocal);
        this.maxLocal.set(maxLocal);
    }

    public void draw() {
        glBindVertexArray(vaoId);
        glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0L);
        glBindVertexArray(0);
    }

    public void cleanup() {
        glDeleteBuffers(vboId);
        glDeleteBuffers(eboId);
        glDeleteVertexArrays(vaoId);
    }

    public Vector3f getMinLocal(Vector3f out) { return out.set(minLocal); }
    public Vector3f getMaxLocal(Vector3f out) { return out.set(maxLocal); }

    // ----------------- helpers -----------------

    private static Mesh from(float[] verts, int[] idx) {
        // Compute local AABB from positions (stride=9 floats: pos3,normal3,color3)
        Vector3f min = new Vector3f(+Float.MAX_VALUE, +Float.MAX_VALUE, +Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE);
        for (int i = 0; i < verts.length; i += 9) {
            float x = verts[i], y = verts[i + 1], z = verts[i + 2];
            if (x < min.x) min.x = x; if (y < min.y) min.y = y; if (z < min.z) min.z = z;
            if (x > max.x) max.x = x; if (y > max.y) max.y = y; if (z > max.z) max.z = z;
        }

        int vao = glGenVertexArrays();
        glBindVertexArray(vao);

        int vbo = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        FloatBuffer vbuf = BufferUtils.createFloatBuffer(verts.length);
        vbuf.put(verts).flip();
        glBufferData(GL_ARRAY_BUFFER, vbuf, GL_STATIC_DRAW);

        int ebo = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        IntBuffer ibuf = BufferUtils.createIntBuffer(idx.length);
        ibuf.put(idx).flip();
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, ibuf, GL_STATIC_DRAW);

        int stride = 9 * Float.BYTES;
        long offsetPos    = 0L;
        long offsetNormal = 3L * Float.BYTES;
        long offsetColor  = 6L * Float.BYTES;

        glEnableVertexAttribArray(0); glVertexAttribPointer(0,3,GL_FLOAT,false,stride,offsetPos);
        glEnableVertexAttribArray(1); glVertexAttribPointer(1,3,GL_FLOAT,false,stride,offsetNormal);
        glEnableVertexAttribArray(2); glVertexAttribPointer(2,3,GL_FLOAT,false,stride,offsetColor);

        glBindVertexArray(0);
        return new Mesh(vao, vbo, ebo, idx.length, min, max);
    }

    /** Box centered at origin. */
    public static Mesh createBox(float sx, float sy, float sz, Vector3f color) {
        float hx = sx * 0.5f, hy = sy * 0.5f, hz = sz * 0.5f;
        float r = color.x, g = color.y, b = color.z;

        float[] v = {
                // +X
                +hx,-hy,-hz,  +1,0,0,  r,g,b,
                +hx,+hy,-hz,  +1,0,0,  r,g,b,
                +hx,+hy,+hz,  +1,0,0,  r,g,b,
                +hx,-hy,+hz,  +1,0,0,  r,g,b,
                // -X
                -hx,-hy,+hz,  -1,0,0,  r,g,b,
                -hx,+hy,+hz,  -1,0,0,  r,g,b,
                -hx,+hy,-hz,  -1,0,0,  r,g,b,
                -hx,-hy,-hz,  -1,0,0,  r,g,b,
                // +Y
                -hx,+hy,-hz,  0,+1,0,  r,g,b,
                -hx,+hy,+hz,  0,+1,0,  r,g,b,
                +hx,+hy,+hz,  0,+1,0,  r,g,b,
                +hx,+hy,-hz,  0,+1,0,  r,g,b,
                // -Y
                -hx,-hy,+hz,  0,-1,0,  r,g,b,
                -hx,-hy,-hz,  0,-1,0,  r,g,b,
                +hx,-hy,-hz,  0,-1,0,  r,g,b,
                +hx,-hy,+hz,  0,-1,0,  r,g,b,
                // +Z
                -hx,-hy,+hz,  0,0,+1,  r,g,b,
                +hx,-hy,+hz,  0,0,+1,  r,g,b,
                +hx,+hy,+hz,  0,0,+1,  r,g,b,
                -hx,+hy,+hz,  0,0,+1,  r,g,b,
                // -Z
                +hx,-hy,-hz,  0,0,-1,  r,g,b,
                -hx,-hy,-hz,  0,0,-1,  r,g,b,
                -hx,+hy,-hz,  0,0,-1,  r,g,b,
                +hx,+hy,-hz,  0,0,-1,  r,g,b,
        };

        int[] i = {
                0,1,2, 2,3,0,  4,5,6, 6,7,4,
                8,9,10, 10,11,8,  12,13,14, 14,15,12,
                16,17,18, 18,19,16,  20,21,22, 22,23,20
        };

        return from(v, i);
    }

    /** Plate = thin box. */
    public static Mesh createPlate(float sx, float sy, float sz, Vector3f color) {
        return createBox(sx, sy, sz, color);
    }

    /** Wedge (triangular prism ramp). */
    public static Mesh createWedge(float sx, float sy, float sz, Vector3f color) {
        float hx = sx * 0.5f, hy = sy * 0.5f, hz = sz * 0.5f;
        float r = color.x, g = color.y, b = color.z;

        float[] v = {
                // Bottom
                -hx,-hy,-hz,   0,-1,0,   r,g,b,
                hx,-hy,-hz,   0,-1,0,   r,g,b,
                hx,-hy, hz,   0,-1,0,   r,g,b,
                -hx,-hy, hz,   0,-1,0,   r,g,b,

                // Back
                -hx,+hy,-hz,   0,0,-1,   r,g,b,
                hx,+hy,-hz,   0,0,-1,   r,g,b,
                hx,-hy,-hz,   0,0,-1,   r,g,b,
                -hx,-hy,-hz,   0,0,-1,   r,g,b,

                // Left tri
                -hx,+hy,-hz,  -1,0,+1,   r,g,b,
                -hx,-hy,-hz,  -1,0,+1,   r,g,b,
                -hx,-hy, +hz, -1,0,+1,   r,g,b,

                // Right tri
                hx,+hy,-hz,  +1,0,+1,   r,g,b,
                hx,-hy,-hz,  +1,0,+1,   r,g,b,
                hx,-hy, +hz, +1,0,+1,   r,g,b,

                // Slanted top
                -hx,+hy,-hz,   0,+1,+1,  r,g,b,
                hx,+hy,-hz,   0,+1,+1,  r,g,b,
                hx,-hy, +hz,  0,+1,+1,  r,g,b,
                -hx,-hy, +hz,  0,+1,+1,  r,g,b,
        };

        int[] i = {
                0,1,2, 2,3,0,
                4,5,6, 6,7,4,
                8,9,10,
                11,12,13,
                14,15,16, 16,17,14
        };

        return from(v, i);
    }
}
