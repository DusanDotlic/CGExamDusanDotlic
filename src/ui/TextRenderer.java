package ui;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBTTAlignedQuad;
import org.lwjgl.stb.STBTTBakedChar;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.stb.STBTruetype.*;


public class TextRenderer {
    public static final String FONT_PATH = "data/font/Roboto-Regular.ttf";


    private static final int FIRST_CHAR = 32;
    private static final int CHAR_COUNT = 224;
    private static final int ATLAS_W = 1024;
    private static final int ATLAS_H = 1024;

    private int vao, vbo;
    private int texFont;
    private STBTTBakedChar.Buffer cdata;
    private int shaderProg;
    private int uProjLoc;

    private final Matrix4f ortho = new Matrix4f();

    public void init(int framebufferW, int framebufferH, int fontPx) {
        // Load font file into memory
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(Paths.get(FONT_PATH));
        } catch (IOException e) {
            System.err.println("TextRenderer: failed to read font: " + FONT_PATH + " (" + e + ")");
            // Fallback: empty dummy texture to avoid crashes
            bytes = new byte[0];
        }
        ByteBuffer ttf = BufferUtils.createByteBuffer(bytes.length);
        ttf.put(bytes).flip();

        // Bake alpha atlas
        cdata = STBTTBakedChar.malloc(CHAR_COUNT);
        ByteBuffer bitmap = BufferUtils.createByteBuffer(ATLAS_W * ATLAS_H);
        stbtt_BakeFontBitmap(ttf, fontPx, bitmap, ATLAS_W, ATLAS_H, FIRST_CHAR, cdata);

        // Create GL texture (alpha in RED channel)
        texFont = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texFont);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RED, ATLAS_W, ATLAS_H, 0, GL_RED, GL_UNSIGNED_BYTE, bitmap);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glBindTexture(GL_TEXTURE_2D, 0);

        // VAO/VBO for dynamic quads (pos.xy, uv.xy, color.rgba) => 8 floats per vertex
        vao = glGenVertexArrays();
        glBindVertexArray(vao);
        vbo = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, 1024 * 1024, GL_DYNAMIC_DRAW); // 1MB
        int stride = 8 * Float.BYTES;
        glEnableVertexAttribArray(0); glVertexAttribPointer(0, 2, GL_FLOAT, false, stride, 0L);
        glEnableVertexAttribArray(1); glVertexAttribPointer(1, 2, GL_FLOAT, false, stride, 2L*Float.BYTES);
        glEnableVertexAttribArray(2); glVertexAttribPointer(2, 4, GL_FLOAT, false, stride, 4L*Float.BYTES);
        glBindVertexArray(0);

        // Shader
        shaderProg = compile(
                // vertex
                "#version 330 core\n" +
                        "layout(location=0) in vec2 aPos;\n" +
                        "layout(location=1) in vec2 aUV;\n" +
                        "layout(location=2) in vec4 aColor;\n" +
                        "uniform mat4 uProj;\n" +
                        "out vec2 vUV;\n" +
                        "out vec4 vColor;\n" +
                        "void main(){ vUV=aUV; vColor=aColor; gl_Position = uProj * vec4(aPos,0.0,1.0); }\n",
                // fragment
                "#version 330 core\n" +
                        "in vec2 vUV;\n" +
                        "in vec4 vColor;\n" +
                        "out vec4 FragColor;\n" +
                        "uniform sampler2D uFont;\n" +
                        "void main(){ float a = texture(uFont, vUV).r; FragColor = vec4(vColor.rgb, vColor.a * a); }\n"
        );
        uProjLoc = glGetUniformLocation(shaderProg, "uProj");

        setOrtho(framebufferW, framebufferH);
    }

    public void setOrtho(int w, int h) {
        // Y-down ortho: (0,0) top-left, (w,h) bottom-right
        ortho.identity().ortho(0, w, h, 0, -1, 1);
    }

    // Returns advance width in pixels for the given text at the given scale (no rendering).
    public float measure(String text, float scale) {
        if (text == null || text.isEmpty()) return 0f;
        float baseX = 0f, baseY = 0f;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer xb = stack.floats(baseX);
            FloatBuffer yb = stack.floats(baseY);
            STBTTAlignedQuad q = STBTTAlignedQuad.malloc(stack);
            for (int i = 0; i < text.length(); i++) {
                int c = text.charAt(i);
                if (c < FIRST_CHAR || c >= FIRST_CHAR + CHAR_COUNT) c = '?';
                stbtt_GetBakedQuad(cdata, ATLAS_W, ATLAS_H, c - FIRST_CHAR, xb, yb, q, true);
            }
            // xb now holds the pen x after the last glyph
            float adv = xb.get(0) - baseX;
            return adv * scale;
        }
    }

    /** Draws text at (x,y) in screen pixels. Returns advance width in pixels. */
    public float drawText(String text, float x, float y, Vector4f rgba, float scale) {
        if (text == null || text.isEmpty()) return 0f;

        // Build vertex buffer
        final int floatsPerVert = 8;   // pos.xy, uv.xy, color.rgba
        final int vertsPerQuad  = 6;
        FloatBuffer fb = BufferUtils.createFloatBuffer(text.length() * vertsPerQuad * floatsPerVert);

        float baseX = x;
        float baseY = y;

        try (MemoryStack stack = MemoryStack.stackPush()) {
            // Allocate pen once; STB updates these values as it emits each quad
            FloatBuffer xb = stack.floats(baseX);
            FloatBuffer yb = stack.floats(baseY);
            STBTTAlignedQuad q = STBTTAlignedQuad.malloc(stack);

            for (int i = 0; i < text.length(); i++) {
                int ch = text.charAt(i);
                if (ch < FIRST_CHAR || ch >= FIRST_CHAR + CHAR_COUNT) ch = '?';

                stbtt_GetBakedQuad(cdata, ATLAS_W, ATLAS_H, ch - FIRST_CHAR, xb, yb, q, true);

                // STB returns quad coords in screen space relative to the pen.
                // To support arbitrary `scale`, scale the quad around the original (baseX, baseY).
                float qx0 = x + (q.x0() - baseX) * scale;
                float qy0 = y + (q.y0() - baseY) * scale;
                float qx1 = x + (q.x1() - baseX) * scale;
                float qy1 = y + (q.y1() - baseY) * scale;

                float s0 = q.s0(), t0 = q.t0();
                float s1 = q.s1(), t1 = q.t1();

                // two triangles
                put(fb, qx0, qy0, s0, t0, rgba);
                put(fb, qx1, qy0, s1, t0, rgba);
                put(fb, qx1, qy1, s1, t1, rgba);

                put(fb, qx0, qy0, s0, t0, rgba);
                put(fb, qx1, qy1, s1, t1, rgba);
                put(fb, qx0, qy1, s0, t1, rgba);
            }

            // Advance width after last glyph (apply the same scale)
            float advance = (xb.get(0) - baseX) * scale;

            fb.flip();

            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glDisable(GL_DEPTH_TEST);

            glUseProgram(shaderProg);
            FloatBuffer m = BufferUtils.createFloatBuffer(16);
            ortho.get(m);
            glUniformMatrix4fv(uProjLoc, false, m);

            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, texFont);

            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferSubData(GL_ARRAY_BUFFER, 0, fb);
            glDrawArrays(GL_TRIANGLES, 0, fb.remaining() / floatsPerVert);

            glBindVertexArray(0);
            glBindTexture(GL_TEXTURE_2D, 0);
            glUseProgram(0);

            return advance;
        }
    }


    private static void put(FloatBuffer fb, float x, float y, float s, float t, Vector4f c) {
        fb.put(x).put(y).put(s).put(t).put(c.x).put(c.y).put(c.z).put(c.w);
    }

    public void cleanup() {
        if (vao != 0) glDeleteVertexArrays(vao);
        if (vbo != 0) glDeleteBuffers(vbo);
        if (texFont != 0) glDeleteTextures(texFont);
        if (shaderProg != 0) glDeleteProgram(shaderProg);
        if (cdata != null) cdata.free();
    }

    // ---- util shader ----
    private static int compile(String vs, String fs) {
        int v = glCreateShader(GL_VERTEX_SHADER);
        glShaderSource(v, vs); glCompileShader(v);
        check(v, "vertex");

        int f = glCreateShader(GL_FRAGMENT_SHADER);
        glShaderSource(f, fs); glCompileShader(f);
        check(f, "fragment");

        int p = glCreateProgram();
        glAttachShader(p, v); glAttachShader(p, f);
        glLinkProgram(p);
        glDeleteShader(v); glDeleteShader(f);
        IntBuffer ok = BufferUtils.createIntBuffer(1);
        glGetProgramiv(p, GL_LINK_STATUS, ok);
        if (ok.get(0) != GL11.GL_TRUE) throw new RuntimeException("Text shader link failed: " + glGetProgramInfoLog(p));
        return p;
    }
    private static void check(int shader, String stage) {
        IntBuffer ok = BufferUtils.createIntBuffer(1);
        glGetShaderiv(shader, GL_COMPILE_STATUS, ok);
        if (ok.get(0) != GL11.GL_TRUE) throw new RuntimeException("Text "+stage+" compile failed: " + glGetShaderInfoLog(shader));
    }

}
