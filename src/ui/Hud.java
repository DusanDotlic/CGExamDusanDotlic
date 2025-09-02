package ui;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;

public class Hud {
    private final TextRenderer text = new TextRenderer();
    private final QuadRenderer quad = new QuadRenderer();

    // Legend toggle
    private boolean showLegend = false;
    private final Rect legendBtn = new Rect(8, 8, 28, 28);
    private boolean prevMouseDown = false;

    // Completion UI state
    private boolean showCompletion = false;  // center popup visibility
    private boolean wasComplete    = false;  // latch when completed first time
    private boolean nextRequested  = false;  // set when [Next Shape] clicked

    // Snap popups
    private static class Popup {
        float x, y;        // screen px
        float t;           // seconds elapsed
        float dur = 1.0f;  // lifetime
        String msg = "Snapped";
        float startX, startY; // for soft drift
    }
    private final List<Popup> popups = new ArrayList<>();

    // Layout
    private int W, H;

    public void init(int framebufferW, int framebufferH) {
        this.W = framebufferW; this.H = framebufferH;
        text.init(W, H, 28);   // slightly larger default HUD font
        quad.init(W, H);
    }

    public void onResize(int framebufferW, int framebufferH) {
        this.W = framebufferW; this.H = framebufferH;
        text.setOrtho(W, H);
        quad.setOrtho(W, H);
    }

    /** Returns true exactly once after user clicks [Next Shape]. */
    public boolean consumeNextRequested() {
        boolean out = nextRequested;
        nextRequested = false;
        return out;
    }

    /** Call after 3D each frame. */
    public void draw(long windowHandle, int completed, int total, float dt) {
        // Progress bar + label
        drawProgressBar(completed, total);
        // Completion popup / toggle logic + drawing

        if (total > 0 && completed >= total) {
            if (!wasComplete) { wasComplete = true; showCompletion = true; }
        } else {
            // Reset for next shape while allowing the popup to re-open on next completion
            wasComplete = false;
            showCompletion = false;
        }
        drawCompletionUI(windowHandle, completed, total);

        // Legend toggle
        drawLegendButton(windowHandle);

        // Popups
        updateAndDrawPopups(dt);
    }

    /** Schedule a “✓ Snapped” popup near a world-space location (slot center). */
    public void spawnSnapAtWorld(Vector3f world, Matrix4f view, Matrix4f proj) {
        Vector3f ndc = worldToNDC(world, view, proj);
        if (ndc == null) return;

        // NDC -> screen px
        float sx = (ndc.x * 0.5f + 0.5f) * W;
        float sy = (1f - (ndc.y * 0.5f + 0.5f)) * H;

        // Clamp inside screen with small margin
        float margin = 10f;
        sx = clamp(sx, margin, W - margin);
        sy = clamp(sy, margin, H - margin);

        Popup p = new Popup();
        p.x = sx; p.y = sy - 10f;   // start slightly above the slot
        p.startX = p.x; p.startY = p.y;
        popups.add(p);
    }

    // ====== internals ======

    private void drawProgressBar(int completed, int total) {
        if (total <= 0) return;

        // Bar geometry (top center)
        float barW = Math.min(620, Math.max(320, W * 0.58f));
        float barH = 16;
        float barX = (W - barW) * 0.5f;
        float barY = 18;

        // Background + subtle border
        quad.fillRect(barX-1, barY-1, barW+2, barH+2, rgba(1f,1f,1f,0.05f));
        quad.fillRect(barX,   barY,   barW,   barH,   rgba(0.12f,0.12f,0.14f,0.95f));

        // Segments with gaps
        float pad = 2f;
        float segW = (barW - pad * (total - 1)) / total;

        // Overall completion 0..1 determines the **filled color** (red→yellow→green)
        float comp = (float)completed / (float)total;
        Vector4f filledCol = mix3(rgba(1f,0.22f,0.22f,1f),   // red
                rgba(1f,0.85f,0.20f,1f),   // yellow
                rgba(0.20f,0.85f,0.30f,1f),// green
                comp);
        Vector4f emptyCol  = rgba(0.25f,0.28f,0.30f,0.85f);

        for (int i = 0; i < total; i++) {
            float x = barX + i * (segW + pad);
            Vector4f col = (i < completed) ? filledCol : emptyCol;
            quad.fillRect(x, barY, segW, barH, col);
        }

        // Label centered **below** the bar
        String label = completed + " of " + total + " slots completed";
        float tw = text.measure(label, 1.0f);
        float tx = (W - tw) * 0.5f;
        float ty = barY + barH + 18;
        // soft shadow
        text.drawText(label, tx+1, ty+1, rgba(0,0,0,0.45f), 1.0f);
        text.drawText(label, tx,   ty,   rgba(0.94f,0.97f,1f,1f), 1.0f);
    }

    private void drawLegendButton(long window) {
        // Button face + border
        quad.fillRect(legendBtn.x-1, legendBtn.y-1, legendBtn.w+2, legendBtn.h+2, rgba(1f,1f,1f,0.06f));
        quad.fillRect(legendBtn.x,   legendBtn.y,   legendBtn.w,   legendBtn.h,   rgba(0.10f,0.11f,0.15f,1f));
        text.drawText("?", legendBtn.x + 9, legendBtn.y + 21, rgba(0.9f,0.95f,1f,1f), 1.0f);

        // Toggle on click
        boolean mouseDown = glfwGetMouseButton(window, GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
        double[] cx = new double[1], cy = new double[1];
        glfwGetCursorPos(window, cx, cy);
        if (mouseDown && !prevMouseDown && legendBtn.contains((float)cx[0], (float)cy[0])) {
            showLegend = !showLegend;
        }
        prevMouseDown = mouseDown;

        if (showLegend) drawLegendPanel();
    }

    // Draws the completion popup (center) or the "Show completion message" button (top-right area)
    private void drawCompletionUI(long window, int completed, int total) {
        // Only active when completion condition holds
        if (total <= 0 || completed < total) return;

        // Mouse state
        boolean mouseDown = glfwGetMouseButton(window, GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
        double[] cx = new double[1], cy = new double[1];
        glfwGetCursorPos(window, cx, cy);
        float mx = (float) cx[0], my = (float) cy[0];

        // --- Top-right reserved area (for future finished-model preview) ---
        // We'll reserve a box and put the "Show completion message" button directly below it.
        float margin = 12f;
        float prevW = Math.min(320f, W * 0.28f);
        float prevH = Math.min(220f, H * 0.26f);
        float prevX = W - margin - prevW;
        float prevY = margin;

        // Button under the reserved preview box:
        float showBtnW = prevW;
        float showBtnH = 28f;
        float showBtnX = prevX;
        float showBtnY = prevY + prevH + 8f;

        if (showCompletion) {
            // --- Centered popup box ---
            String title = "Shape Complete!";
            String btnNext = "[ Next Shape ]";
            String btnHide = "[ Hide popup ]";

            float boxW = Math.max(380f, Math.min(W * 0.7f, 520f));
            float boxH = 132f;
            float boxX = (W - boxW) * 0.5f;
            float boxY = (H - boxH) * 0.5f;

            // Border like palette style
            quad.fillRect(boxX - 1, boxY - 1, boxW + 2, boxH + 2, rgba(1f, 1f, 1f, 0.08f));
            quad.fillRect(boxX,     boxY,     boxW,     boxH,     rgba(0.08f, 0.09f, 0.11f, 0.96f));

            // Title
            float tw = text.measure(title, 1.4f);
            float tx = boxX + (boxW - tw) * 0.5f;
            float ty = boxY + 34f;
            text.drawText(title, tx + 1, ty + 1, rgba(0,0,0,0.55f), 1.4f);
            text.drawText(title, tx,     ty,     rgba(0.94f,1f,0.94f,1f), 1.4f);

            // Buttons
            float gap = 16f;
            float bnw = text.measure(btnNext, 1.0f) + 24f;
            float bhw = text.measure(btnHide, 1.0f) + 24f;
            float sumW = bnw + gap + bhw;
            float by  = boxY + boxH - 46f;
            float bx0 = boxX + (boxW - sumW) * 0.5f;

            // Draw button faces
            // Next
            quad.fillRect(bx0, by, bnw, 28f, rgba(0.12f,0.14f,0.18f,1f));
            text.drawText(btnNext, bx0 + 12f, by + 20f, rgba(0.92f,0.96f,1f,1f), 1.0f);
            // Hide
            float bx1 = bx0 + bnw + gap;
            quad.fillRect(bx1, by, bhw, 28f, rgba(0.12f,0.14f,0.18f,1f));
            text.drawText(btnHide, bx1 + 12f, by + 20f, rgba(0.92f,0.96f,1f,1f), 1.0f);

            // Click handling (edges inclusive)
            if (mouseDown && !prevMouseDown) {
                if (mx >= bx0 && mx <= bx0 + bnw && my >= by && my <= by + 28f) {
                    nextRequested = true;         // let Main advance the shape
                } else if (mx >= bx1 && mx <= bx1 + bhw && my >= by && my <= by + 28f) {
                    showCompletion = false;       // hide popup
                }
            }

        } else {
            // Popup hidden -> show "Show completion message" button under reserved preview area
            String showMsg = "[ Show completion message ]";
            float w = text.measure(showMsg, 1.0f) + 24f;

            // Button rect aligned to the reserved preview width, right-aligned
            float btnW = Math.max(w, 220f);
            float btnH = 28f;
            float bx = showBtnX + (showBtnW - btnW) * 0.5f;
            float by = showBtnY;

            quad.fillRect(bx - 1, by - 1, btnW + 2, btnH + 2, rgba(1f,1f,1f,0.06f));
            quad.fillRect(bx,     by,     btnW,     btnH,     rgba(0.10f,0.11f,0.15f,1f));
            text.drawText(showMsg, bx + 12f, by + 20f, rgba(0.94f,0.97f,1f,1f), 1.0f);

            if (mouseDown && !prevMouseDown) {
                if (mx >= bx && mx <= bx + btnW && my >= by && my <= by + btnH) {
                    showCompletion = true;        // re-open popup
                }
            }
        }

        // track mouse edge
        prevMouseDown = mouseDown;
    }


    private void drawLegendPanel() {
        float w = Math.min(460, W * 0.5f);
        float h = 232;
        float x = 12, y = 48;

        quad.fillRect(x-1, y-1, w+2, h+2, rgba(1f,1f,1f,0.08f));
        quad.fillRect(x,   y,   w,   h,   rgba(0.08f,0.09f,0.11f,0.96f));

        float lh = 22f;
        float tx = x + 12;
        float ty = y + 28;

        text.drawText("Controls", tx, ty, rgba(0.95f,0.97f,1f,1f), 1.0f);
        ty += lh * 1.2f;

        // Left / Right column rows (ASCII only: '-', '+/-', 'deg')
        String[][] rows = new String[][]{
                {"Tab / Shift+Tab", "Next / Prev slot"},
                {"[ / ]",           "Prev / Next palette"},
                {"Enter",           "Place selected item"},
                {"Backspace",       "Remove placed item"},
                {"U/J, I/K, O/L",   "Rotate X/Y/Z (5 deg)"},
                {"= / -",           "Scale +/-0.1 / +/-0.2"},
                {"Arrow keys", "Orbit camera"}, // ← → ↑ ↓
                {"Mouse wheel",     "Zoom"},
                {"R",               "Reset camera"},
        };



        // Measure max left-column width
        float maxLeft = 0f;
        for (String[] r : rows) {
            maxLeft = Math.max(maxLeft, text.measure(r[0], 1.0f));
        }
        float gap = 16f; // space between columns
        float txRight = tx + maxLeft + gap;

        // Draw rows
        for (String[] r : rows) {
            // shadow
            text.drawText(r[0], tx+1,      ty+1, rgba(0,0,0,0.45f), 1.0f);
            text.drawText(r[1], txRight+1, ty+1, rgba(0,0,0,0.45f), 1.0f);
            // main
            text.drawText(r[0], tx,        ty,   rgba(0.85f,0.90f,1f,0.95f), 1.0f);
            text.drawText(r[1], txRight,   ty,   rgba(0.85f,0.90f,1f,0.95f), 1.0f);
            ty += lh;
        }

        text.drawText("Tip: wedges snap at a single exact orientation.", tx, ty+8, rgba(0.80f,0.85f,1f,0.85f), 0.9f);
    }


    private void updateAndDrawPopups(float dt) {
        Iterator<Popup> it = popups.iterator();
        while (it.hasNext()) {
            Popup p = it.next();
            p.t += dt;
            float t = p.t / p.dur;
            if (t >= 1f) { it.remove(); continue; }

            // soft upward drift + slight horizontal ease
            float ease = easeOutCubic(t);
            float y = p.startY - 22f * ease;
            float x = p.startX + 6f * ease;

            // fade out
            float a = 1f - t;
            Vector4f col = rgba(0.85f, 1.0f, 0.85f, a);

            // shadow then main (slightly bigger for emphasis)
            text.drawText(p.msg, x + 1, y + 1, rgba(0,0,0,0.45f * a), 1.1f);
            text.drawText(p.msg, x,     y,     col,                     1.1f);
        }
    }

    // ------- utilities -------
    private static Vector3f worldToNDC(Vector3f world, Matrix4f view, Matrix4f proj) {
        // vp * world
        Matrix4f vp = new Matrix4f(proj).mul(view);
        float x = world.x, y = world.y, z = world.z;
        float cx = vp.m00()*x + vp.m10()*y + vp.m20()*z + vp.m30();
        float cy = vp.m01()*x + vp.m11()*y + vp.m21()*z + vp.m31();
        float cz = vp.m02()*x + vp.m12()*y + vp.m22()*z + vp.m32();
        float cw = vp.m03()*x + vp.m13()*y + vp.m23()*z + vp.m33();
        if (cw == 0f) return null;
        float ndcx = cx / cw, ndcy = cy / cw, ndcz = cz / cw;

        // If behind camera, skip popup (or clamp it on-screen if you prefer)
        if (ndcz > 1f) return null;
        return new Vector3f(ndcx, ndcy, ndcz);
    }

    private static Vector4f rgba(float r, float g, float b, float a) { return new Vector4f(r,g,b,a); }
    private static float clamp(float v, float lo, float hi){ return Math.max(lo, Math.min(hi, v)); }

    // red->yellow->green piecewise lerp by t in [0..1]
    private static Vector4f mix3(Vector4f r, Vector4f y, Vector4f g, float t) {
        t = clamp(t, 0f, 1f);
        if (t < 0.5f) {
            float u = t / 0.5f;
            return new Vector4f(
                    r.x + (y.x - r.x) * u,
                    r.y + (y.y - r.y) * u,
                    r.z + (y.z - r.z) * u,
                    1f
            );
        } else {
            float u = (t - 0.5f) / 0.5f;
            return new Vector4f(
                    y.x + (g.x - y.x) * u,
                    y.y + (g.y - y.y) * u,
                    y.z + (g.z - y.z) * u,
                    1f
            );
        }
    }

    private static float easeOutCubic(float t){ t = clamp(t,0f,1f); t = 1f - (float)Math.pow(1f - t, 3.0); return t; }

    private static class Rect {
        float x,y,w,h;
        Rect(float x,float y,float w,float h){this.x=x;this.y=y;this.w=w;this.h=h;}
        boolean contains(float px, float py){
            return px >= x && px <= x+w && py >= y && py <= y+h;
        }
    }
}
