package app;

import engine.Input;
import engine.Mesh;
import engine.Renderer;
import engine.Shader;
import engine.Timer;
import engine.Window;
import layout.SlotLayout;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import scene.Camera;
import scene.Part;
import scene.PartType;
import scene.TargetSlot;
import ui.Hud;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.lwjgl.opengl.GL11.*;

public class Main {

    // ===== 3D solid shaders =====
    private static final String VERT_SOLID =
            "#version 330 core\n" +
                    "layout(location=0) in vec3 aPos;\n" +
                    "layout(location=1) in vec3 aNormal;\n" +
                    "layout(location=2) in vec3 aColor;\n" +
                    "uniform mat4 uProj;\n" +
                    "uniform mat4 uView;\n" +
                    "uniform mat4 uModel;\n" +
                    "out vec3 vColor;\n" +
                    "out vec3 vNormal;\n" +
                    "void main(){\n" +
                    "  vNormal = mat3(transpose(inverse(uModel))) * aNormal;\n" +
                    "  vColor = aColor;\n" +
                    "  gl_Position = uProj * uView * uModel * vec4(aPos,1.0);\n" +
                    "}\n";

    private static final String FRAG_SOLID =
            "#version 330 core\n" +
                    "in vec3 vColor;\n" +
                    "in vec3 vNormal;\n" +
                    "out vec4 FragColor;\n" +
                    "uniform vec3 uLightDir;\n" +
                    "uniform vec3 uTint;\n" +
                    "void main(){\n" +
                    "  vec3 N = normalize(vNormal);\n" +
                    "  vec3 L = normalize(-uLightDir);\n" +
                    "  float diff = max(dot(N,L), 0.0);\n" +
                    "  vec3 base = 0.25*vColor + diff*vColor;\n" +
                    "  FragColor = vec4(base * uTint, 1.0);\n" +
                    "}\n";

    // ===== Tolerances / Steps =====
    private static final float ROT_SNAP_EPS   = 5.0f;   // deg (for box/plate near-snap)
    private static final float SCALE_SNAP_EPS = 0.12f;  // (for box/plate near-snap)
    private static final float ROT_STEP       = 5.0f;
    private static final float SCALE_STEP     = 0.08f;  // QoL
    private static final float SCALE_MIN      = 0.3f, SCALE_MAX = 3.0f;

    // ===== HUD =====
    private static Hud hud;

    public static void main(String[] args) {
        Window window = new Window("Virtual Heritage", 1280, 720, true);
        window.init();

        Renderer renderer = new Renderer(); renderer.init();
        Timer timer = new Timer(); timer.init();
        Input input = new Input(window);

        Shader solid = new Shader(VERT_SOLID, FRAG_SOLID);

        // ---------- Palette meshes (bottom-left viewport) ----------
        Mesh meshBox   = Mesh.createBox (1.8f, 1.8f, 1.8f, new Vector3f(0.20f, 0.60f, 1.00f));
        Mesh meshPlate = Mesh.createPlate(1.8f, 0.4f, 1.8f, new Vector3f(0.20f, 1.00f, 0.40f));
        Mesh meshWedge = Mesh.createWedge(1.8f, 0.9f, 1.8f, new Vector3f(1.00f, 0.60f, 0.20f));
        Part palBox   = new Part(meshBox);   palBox.position.set(-3.6f, 0.5f, -2.5f);
        Part palPlate = new Part(meshPlate); palPlate.position.set( 0.0f, 0.1f, -2.5f);
        Part palWedge = new Part(meshWedge); palWedge.position.set( 3.6f, 0.4f, -2.5f);
        Part[] paletteParts = new Part[]{palBox, palPlate, palWedge};
        int paletteIndex = 0;

        // ---------- Cameras ----------
        // Palette camera: ORTHOGRAPHIC, yaw -45°, pitch -20°
        Camera palCam = new Camera();
        palCam.setPerspective(false);
        palCam.getPosition().set(-3f, 2f, 0.5f);
        palCam.setYaw(-45f);
        palCam.setPitch(-20f);

        // Main camera
        Camera mainCam = new Camera();
        mainCam.getPosition().set(0f, 2.5f, 10.0f);

        // ---------- Slots (custom Eiffel layout) ----------
        int shapeIndex = 2; // 0=Pyramid, 1=Eiffel, 2=Parthenon
        List<TargetSlot> slots = loadShapeByIndex(shapeIndex);
        int slotIndex = 0;


        // ---------- Ghost previews ----------
        List<Part> slotGhosts = buildGhosts(slots, meshBox, meshPlate, meshWedge);

        // ---------- HUD ----------
        hud = new Hud();
        hud.init(window.getWidth(), window.getHeight());

        // ---------- Orbit camera state ----------
        Vector3f towerCenter = new Vector3f();
        {
            Vector3f acc = new Vector3f();
            for (TargetSlot s : slots) acc.add(s.position);
            if (!slots.isEmpty()) acc.div(slots.size());
            towerCenter.set(acc);
        }
        float orbitYawDeg   = 0f;    // left/right (Y)
        float orbitPitchDeg = 15f;   // up/down (X)
        float orbitRadius   = 12.0f;
        final float ORBIT_RADIUS_MIN = 3.0f, ORBIT_RADIUS_MAX = 30.0f;
        final float ORBIT_YAW_SPEED   = 65f;   // deg/sec
        final float ORBIT_PITCH_SPEED = 65f;   // deg/sec

        // Mouse scroll -> zoom
        final double[] scrollAccum = new double[1];
        org.lwjgl.glfw.GLFW.glfwSetScrollCallback(window.getHandle(), (win, xoff, yoff) -> {
            scrollAccum[0] += yoff; // up = positive
        });

        // ---------- Misc ----------
        Matrix4f I = new Matrix4f().identity();
        Vector3f lightDir = new Vector3f(-0.5f, -1f, -0.3f).normalize();

        // track window size for HUD resize
        int lastW = window.getWidth();
        int lastH = window.getHeight();

        double fpsTimer = 0.0; int frames = 0;

        // ========== MAIN LOOP ==========
        while (!window.shouldClose()) {
            window.pollEvents();
            float dt = timer.getDelta();

            // ---------- Palette selection ----------
            if (input.pressed(GLFW.GLFW_KEY_LEFT_BRACKET))  paletteIndex = (paletteIndex + paletteParts.length - 1) % paletteParts.length;
            if (input.pressed(GLFW.GLFW_KEY_RIGHT_BRACKET)) paletteIndex = (paletteIndex + 1) % paletteParts.length;

            // ---------- Slot selection (Tab / Shift+Tab) ----------
            if (input.pressed(GLFW.GLFW_KEY_TAB)) {
                boolean shiftHeld = window.isKeyPressed(GLFW.GLFW_KEY_LEFT_SHIFT) || window.isKeyPressed(GLFW.GLFW_KEY_RIGHT_SHIFT);
                if (shiftHeld) slotIndex = (slotIndex - 1 + slots.size()) % slots.size();
                else           slotIndex = (slotIndex + 1) % slots.size();
            }

            // ---------- Deploy part (Enter) ----------
            if (input.pressed(GLFW.GLFW_KEY_ENTER)) {
                TargetSlot slot = slots.get(slotIndex);

                Mesh chosenMesh   = (paletteIndex==0)? meshBox : (paletteIndex==1)? meshPlate : meshWedge;
                PartType chosenTy = (paletteIndex==0)? PartType.BOX : (paletteIndex==1)? PartType.PLATE : PartType.WEDGE;

                if (chosenTy != slot.solutionType) {
                    System.out.printf("ℹ Slot %s expects %s, you chose %s%n", slot.label, slot.solutionType, chosenTy);
                }

                Part candidate = new Part(chosenMesh);
                candidate.position.set(slot.position);
                randomizeTransformForSlot(candidate, slot);

                boolean placed = false;
                for (int attempt = 0; attempt < 8; attempt++) {
                    if (!overlapsAny(candidate, slots, slotIndex)) {
                        slot.placed = candidate;
                        slot.snapped = false;
                        placed = true;
                        break;
                    }
                    randomizeTransformForSlot(candidate, slot);
                }

                if (!placed) {
                    System.out.println("Cannot place: would overlap another part even after randomization.");
                } else {
                    if (isPerfectMatch(slot)) {
                        confirmSnap(slot);
                    } else if (trySnap(slot)) {
                        // snapped inside trySnap
                    } else {
                        System.out.printf("Placed %s (unsnapped, randomized)%n", slot.label);
                    }
                }
            }

            // ---------- Remove part (Backspace) ----------
            if (input.pressed(GLFW.GLFW_KEY_BACKSPACE)) {
                TargetSlot s = slots.get(slotIndex);
                s.placed = null; s.snapped = false; s.snapFlash = 0f;
                System.out.printf("Removed part from %s%n", s.label);
            }

            // ---------- Transform current placed part (if any) ----------
            TargetSlot curSlot = slots.get(slotIndex);
            Part cur = curSlot.placed;
            if (cur != null && !curSlot.snapped) {
                Vector3f oldRot = new Vector3f(cur.rotationDeg);
                Vector3f oldScale = new Vector3f(cur.scale);

                // Rot X: U/J
                if (input.pressed(GLFW.GLFW_KEY_U)) { cur.rotationDeg.x = wrapDeg(cur.rotationDeg.x + ROT_STEP); if (overlapsAny(cur, slots, slotIndex)) cur.rotationDeg.set(oldRot); else postTransform(curSlot, slots); }
                if (input.pressed(GLFW.GLFW_KEY_J)) { cur.rotationDeg.x = wrapDeg(cur.rotationDeg.x - ROT_STEP); if (overlapsAny(cur, slots, slotIndex)) cur.rotationDeg.set(oldRot); else postTransform(curSlot, slots); }
                // Rot Y: I/K
                if (input.pressed(GLFW.GLFW_KEY_I)) { cur.rotationDeg.y = wrapDeg(cur.rotationDeg.y + ROT_STEP); if (overlapsAny(cur, slots, slotIndex)) cur.rotationDeg.set(oldRot); else postTransform(curSlot, slots); }
                if (input.pressed(GLFW.GLFW_KEY_K)) { cur.rotationDeg.y = wrapDeg(cur.rotationDeg.y - ROT_STEP); if (overlapsAny(cur, slots, slotIndex)) cur.rotationDeg.set(oldRot); else postTransform(curSlot, slots); }
                // Rot Z: O/L
                if (input.pressed(GLFW.GLFW_KEY_O)) { cur.rotationDeg.z = wrapDeg(cur.rotationDeg.z + ROT_STEP); if (overlapsAny(cur, slots, slotIndex)) cur.rotationDeg.set(oldRot); else postTransform(curSlot, slots); }
                if (input.pressed(GLFW.GLFW_KEY_L)) { cur.rotationDeg.z = wrapDeg(cur.rotationDeg.z - ROT_STEP); if (overlapsAny(cur, slots, slotIndex)) cur.rotationDeg.set(oldRot); else postTransform(curSlot, slots); }

                // Scale: = / -
                if (input.pressed(GLFW.GLFW_KEY_EQUAL) || input.pressed(GLFW.GLFW_KEY_KP_ADD)) {
                    float s = clamp(cur.scale.x + SCALE_STEP, SCALE_MIN, SCALE_MAX);
                    cur.scale.set(s,s,s);
                    if (overlapsAny(cur, slots, slotIndex)) cur.scale.set(oldScale); else postTransform(curSlot, slots);
                }
                if (input.pressed(GLFW.GLFW_KEY_MINUS) || input.pressed(GLFW.GLFW_KEY_KP_SUBTRACT)) {
                    float s = clamp(cur.scale.x - SCALE_STEP, SCALE_MIN, SCALE_MAX);
                    cur.scale.set(s,s,s);
                    if (overlapsAny(cur, slots, slotIndex)) cur.scale.set(oldScale); else postTransform(curSlot, slots);
                }
            }

            // ---------- Update snap flash & HUD popup queue ----------
            for (TargetSlot s : slots) {
                if (s.snapFlash > 0f) s.snapFlash = Math.max(0f, s.snapFlash - dt);
                if (s.popQueued) {
                    hud.spawnSnapAtWorld(s.position, mainCam.getView(), mainCam.getProj());
                    s.popQueued = false;
                }
            }
            // ---------- Reset orbit view (R) ----------
            if (input.pressed(GLFW.GLFW_KEY_R)) {
                orbitYawDeg   = 0f;    // default yaw
                orbitPitchDeg = 15f;   // default pitch
                orbitRadius   = 12.0f; // default radius
            }

            // ---------- Orbit camera input ----------
            if (window.isKeyPressed(GLFW.GLFW_KEY_LEFT))  orbitYawDeg   -= ORBIT_YAW_SPEED * dt;
            if (window.isKeyPressed(GLFW.GLFW_KEY_RIGHT)) orbitYawDeg   += ORBIT_YAW_SPEED * dt;
            if (window.isKeyPressed(GLFW.GLFW_KEY_UP))    orbitPitchDeg += ORBIT_PITCH_SPEED * dt;
            if (window.isKeyPressed(GLFW.GLFW_KEY_DOWN))  orbitPitchDeg -= ORBIT_PITCH_SPEED * dt;

            if (orbitPitchDeg > 85f)  orbitPitchDeg = 85f;
            if (orbitPitchDeg < -85f) orbitPitchDeg = -85f;

            double scroll = scrollAccum[0];
            scrollAccum[0] = 0.0;
            if (scroll != 0.0) {
                float factor = (float)Math.pow(0.92, scroll); // scroll up -> closer
                orbitRadius *= factor;
                orbitRadius = clamp(orbitRadius, ORBIT_RADIUS_MIN, ORBIT_RADIUS_MAX);
            }

            // ---------- HUD resize if window size changed ----------
            int currW = window.getWidth();
            int currH = window.getHeight();
            if (currW != lastW || currH != lastH) {
                hud.onResize(currW, currH);
                lastW = currW; lastH = currH;
            }

            // ---------- Animate palette highlight ----------
            paletteParts[paletteIndex].rotationDeg.y += 25f * dt;

            // ---------- Cameras & viewports ----------
            int W = window.getWidth(), H = window.getHeight();
            int palW = Math.max(1, W / 5);
            int palH = Math.max(1, H / 4);
            int palX = 0, palY = 0;

            // Position main camera on the orbit (LOOKS AT tower center)
            placeOrbitCamera(mainCam, towerCenter, orbitYawDeg, orbitPitchDeg, orbitRadius);
            mainCam.setLookAt(towerCenter);   // <— force the camera to look at pivot, not yaw/pitch


            palCam.updateProjection(palW, palH);
            palCam.updateView();
            mainCam.updateProjection(W, H);
            mainCam.updateView();

            // ---------- Clear ----------
            renderer.clear(0.08f, 0.10f, 0.12f, 1.0f);

            // ---------- Palette panel background (scissor) ----------
            glEnable(GL_SCISSOR_TEST);
            glScissor(palX, palY, palW, palH);
            glClearColor(0.18f,0.20f,0.26f,1f); glClear(GL_COLOR_BUFFER_BIT);
            int inset = 2;
            glScissor(palX+inset, palY+inset, Math.max(0,palW-2*inset), Math.max(0,palH-2*inset));
            glClearColor(0.10f,0.11f,0.15f,1f); glClear(GL_COLOR_BUFFER_BIT);
            glDisable(GL_SCISSOR_TEST);

            // ---------- Palette viewport ----------
            glViewport(palX+inset, palY+inset, Math.max(1,palW-2*inset), Math.max(1,palH-2*inset));
            glEnable(GL_DEPTH_TEST);

            solid.bind();
            solid.set("uProj", palCam.getProj());
            solid.set("uView", palCam.getView());
            solid.set("uLightDir", lightDir);
            for (int i = 0; i < paletteParts.length; i++) {
                Part pp = paletteParts[i];
                Vector3f tint = (i == paletteIndex) ? new Vector3f(1.6f,1.6f,1.6f) : new Vector3f(1f,1f,1f);
                pp.draw(solid, I, tint);
            }
            solid.unbind();

            // ---------- Main viewport ----------
            glViewport(0, 0, W, H);
            glEnable(GL_DEPTH_TEST);

            solid.bind();
            solid.set("uProj", mainCam.getProj());
            solid.set("uView", mainCam.getView());
            solid.set("uLightDir", lightDir);

            // draw ghosts (wireframe) + placed parts
            for (int i = 0; i < slots.size(); i++) {
                TargetSlot s = slots.get(i);
                Part ghost = slotGhosts.get(i);

                Vector3f ghostTint = (i == slotIndex)
                        ? new Vector3f(0.70f, 0.85f, 1.20f)
                        : new Vector3f(0.45f, 0.55f, 0.80f);

                if (s.snapFlash > 0f) {
                    float t = Math.min(1f, s.snapFlash / 0.4f);
                    ghostTint.mul(1f + 0.8f * t);
                }

                glPolygonMode(GL_FRONT_AND_BACK, GL_LINE);
                ghost.draw(solid, I, ghostTint);
                glPolygonMode(GL_FRONT_AND_BACK, GL_FILL);

                if (s.placed != null) {
                    Vector3f tint = s.snapped ? new Vector3f(1.2f,1.5f,1.2f) : new Vector3f(1f,1f,1f);
                    s.placed.draw(solid, I, tint);
                }
            }
            solid.unbind();

            // ---------- HUD ----------
            int completed = 0;
            for (TargetSlot s : slots) if (s.snapped) completed++;
            hud.draw(window.getHandle(), completed, slots.size(), dt);

            // Advance to next shape if user clicked [Next Shape] and all slots are complete
            if (completed == slots.size() && hud.consumeNextRequested()) {
                if (shapeIndex < 2) {
                    shapeIndex++;
                    slots = loadShapeByIndex(shapeIndex);
                    slotIndex = 0;
                    slotGhosts = buildGhosts(slots, meshBox, meshPlate, meshWedge);
                } else {
                    // Already at last shape (Eiffel) — stay; popup remains available
                }
            }

            if (window.isKeyPressed(GLFW.GLFW_KEY_ESCAPE)) window.requestClose();
            window.swapBuffers();

            fpsTimer += dt; frames++;
            if (fpsTimer >= 1.0) {
                System.out.printf("FPS: %d  (palette=%d, slot=%d)%n", frames, paletteIndex, slotIndex);
                fpsTimer=0; frames=0;
            }
            input.endFrame();
        }

        // Cleanup
        solid.cleanup();
        renderer.cleanup(); window.cleanup();
    }

    // ======= Helpers =======

    private static void placeOrbitCamera(Camera cam, Vector3f center, float yawDeg, float pitchDeg, float radius) {
        double yawRad = Math.toRadians(yawDeg);
        double pitchRad = Math.toRadians(pitchDeg);

        float cx = center.x, cy = center.y, cz = center.z;

        float x = cx + (float)(radius * Math.cos(pitchRad) * Math.sin(yawRad));
        float y = cy + (float)(radius * Math.sin(pitchRad));
        float z = cz + (float)(radius * Math.cos(pitchRad) * Math.cos(yawRad));
        cam.getPosition().set(x, y, z);

        // Look at center
        Vector3f fwd = new Vector3f(center).sub(cam.getPosition()).normalize();
        float yaw = (float)Math.toDegrees(Math.atan2(fwd.x, fwd.z));
        float pitch = (float)Math.toDegrees(Math.asin(fwd.y));
        cam.setYaw(yaw);
        cam.setPitch(pitch);
    }

    private static List<Part> buildGhosts(List<TargetSlot> slots, Mesh box, Mesh plate, Mesh wedge) {
        List<Part> ghosts = new ArrayList<>(slots.size());
        for (TargetSlot s : slots) {
            Mesh m = meshForType(s.solutionType, box, plate, wedge);
            Part g = new Part(m);
            g.position.set(s.position);
            g.rotationDeg.set(s.solutionRotDeg);
            g.scale.set(s.solutionScale, s.solutionScale, s.solutionScale);
            ghosts.add(g);
        }
        return ghosts;
    }

    // Perfect match (geometry-based for box/plate; exact rot for wedge)
    private static boolean isPerfectMatch(TargetSlot slot) {
        if (slot.placed == null || slot.placed.mesh == null) return false;
        if (Math.abs(slot.placed.scale.x - slot.solutionScale) > 1e-6f) return false;

        PartType type = guessTypeFromMesh(slot.placed.mesh);
        if (type == PartType.BOX || type == PartType.PLATE) {
            Vector3f[] cLocal = localAABBCorners(slot.placed.mesh);
            Matrix4f Mp = slot.placed.model(new Matrix4f());
            Part ghost = new Part(slot.placed.mesh);
            ghost.position.set(slot.position);
            ghost.rotationDeg.set(slot.solutionRotDeg);
            ghost.scale.set(slot.solutionScale, slot.solutionScale, slot.solutionScale);
            Matrix4f Mg = ghost.model(new Matrix4f());
            Vector3f[] A = transformPoints(Mp, cLocal);
            Vector3f[] B = transformPoints(Mg, cLocal);
            float tol = 0.015f * slot.solutionScale;
            return maxMinDistance(A,B) <= tol && maxMinDistance(B,A) <= tol;
        } else {
            Vector3f r = slot.placed.rotationDeg;
            Vector3f t = slot.solutionRotDeg;
            return Math.abs(wrapDeg(r.x - t.x)) < 1e-6f &&
                    Math.abs(wrapDeg(r.y - t.y)) < 1e-6f &&
                    Math.abs(wrapDeg(r.z - t.z)) < 1e-6f;
        }
    }

    private static boolean trySnap(TargetSlot slot) {
        if (slot.placed == null) return false;

        PartType actualType = (slot.placed.mesh == null) ? null : guessTypeFromMesh(slot.placed.mesh);
        if (actualType != slot.solutionType) return false;

        if (isPerfectMatch(slot)) { confirmSnap(slot); return true; }

        if (actualType == PartType.BOX || actualType == PartType.PLATE) {
            Vector3f r = slot.placed.rotationDeg;
            Vector3f t = slot.solutionRotDeg;
            float s = slot.placed.scale.x, ts = slot.solutionScale;
            boolean rotOK = withinDeg(r.x, t.x, ROT_SNAP_EPS)
                    && withinDeg(r.y, t.y, ROT_SNAP_EPS)
                    && withinDeg(r.z, t.z, ROT_SNAP_EPS);
            boolean scaleOK = Math.abs(s - ts) <= SCALE_SNAP_EPS;
            if (rotOK && scaleOK) { confirmSnap(slot); return true; }
            return false;
        }

        // WEDGE near-snap: check basis alignment (gentle), then exact
        Matrix4f Mp = slot.placed.model(new Matrix4f());
        Part ghost = new Part(slot.placed.mesh);
        ghost.position.set(slot.position);
        ghost.rotationDeg.set(slot.solutionRotDeg);
        ghost.scale.set(slot.solutionScale, slot.solutionScale, slot.solutionScale);
        Matrix4f Mg = ghost.model(new Matrix4f());

        Basis bp = basisFrom(Mp);
        Basis bg = basisFrom(Mg);
        final float COS = 0.978f; // ~12 degrees
        float dotF = bp.fwd.x*bg.fwd.x + bp.fwd.y*bg.fwd.y + bp.fwd.z*bg.fwd.z; // signed forward alignment
        boolean dirOK = dotAbs(bp.right, bg.right) > COS &&
                 dotAbs(bp.up,    bg.up)    > COS &&
                 dotF > COS; // require same facing; 180° flipped (dot=-1) fails
        boolean scaleOK = Math.abs(slot.placed.scale.x - slot.solutionScale) <= 0.15f;
        if (dirOK && scaleOK) { confirmSnap(slot); return true; }

        return false;
    }

    private static void confirmSnap(TargetSlot slot) {
        slot.placed.rotationDeg.set(slot.solutionRotDeg);
        slot.placed.scale.set(slot.solutionScale, slot.solutionScale, slot.solutionScale);
        slot.snapped = true;
        slot.snapFlash = 0.4f;
        slot.popQueued = true;  // HUD snapped popup near the slot
        System.out.printf("Snapped %s%n", slot.label);
    }

    private static void postTransform(TargetSlot slot, List<TargetSlot> slots) {
        if (isPerfectMatch(slot)) {
            confirmSnap(slot);
        } else if (trySnap(slot)) {
            // snapped inside
        }
    }

    private static boolean overlapsAny(Part candidate, List<TargetSlot> slots, int candidateIndex) {
        AABB a = worldAABB(candidate);
        if (a == null) return false;
        for (int i = 0; i < slots.size(); i++) {
            if (i == candidateIndex) continue;
            Part other = slots.get(i).placed;
            if (other == null) continue;
            AABB b = worldAABB(other);
            if (b != null && intersects(a,b)) return true;
        }
        return false;
    }
    private static AABB worldAABB(Part p) {
        if (p == null || p.mesh == null) return null;
        Vector3f minL = p.mesh.getMinLocal(new Vector3f());
        Vector3f maxL = p.mesh.getMaxLocal(new Vector3f());
        Vector3f[] corners = new Vector3f[]{
                new Vector3f(minL.x, minL.y, minL.z),
                new Vector3f(maxL.x, minL.y, minL.z),
                new Vector3f(minL.x, maxL.y, minL.z),
                new Vector3f(maxL.x, maxL.y, minL.z),
                new Vector3f(minL.x, minL.y, maxL.z),
                new Vector3f(maxL.x, minL.y, maxL.z),
                new Vector3f(minL.x, maxL.y, maxL.z),
                new Vector3f(maxL.x, maxL.y, maxL.z),
        };
        Matrix4f M = p.model(new Matrix4f());
        Vector3f minW = new Vector3f(+Float.MAX_VALUE);
        Vector3f maxW = new Vector3f(-Float.MAX_VALUE);
        for (Vector3f c : corners) {
            Vector3f w = M.transformPosition(new Vector3f(c));
            if (w.x < minW.x) minW.x = w.x; if (w.y < minW.y) minW.y = w.y; if (w.z < minW.z) minW.z = w.z;
            if (w.x > maxW.x) maxW.x = w.x; if (w.y > maxW.y) maxW.y = w.y; if (w.z > maxW.z) maxW.z = w.z;
        }
        return new AABB(minW, maxW);
    }
    private static boolean intersects(AABB a, AABB b) {
        return (a.min.x <= b.max.x && a.max.x >= b.min.x) &&
                (a.min.y <= b.max.y && a.max.y >= b.min.y) &&
                (a.min.z <= b.max.z && a.max.z >= b.min.z);
    }
    private record AABB(Vector3f min, Vector3f max) {}

    private static void randomizeTransformForSlot(Part p, TargetSlot slot) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        float rx = step5(rnd.nextFloat(-45f, 45f));
        float ry = step5(rnd.nextFloat(-45f, 45f));
        float rz = step5(rnd.nextFloat(-45f, 45f));
        float s = slot.solutionScale * rnd.nextFloat(0.55f, 0.75f);
        s = step01(s);
        if (s >= slot.solutionScale) s = Math.max(slot.solutionScale - 0.1f, 0.3f);
        p.rotationDeg.set(rx, ry, rz);
        p.scale.set(s, s, s);
    }

    private static float step5(float deg)  { return Math.round(deg / 5f) * 5f; }
    private static float step01(float val) { return Math.round(val * 10f) / 10f; }
    private static boolean withinDeg(float a, float b, float eps) {
        float d = wrapDeg(a - b);
        return Math.abs(d) <= eps;
    }
    private static float wrapDeg(float d) { while (d > 180f) d -= 360f; while (d < -180f) d += 360f; return d; }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    // Geometry helpers for BOX/PLATE perfect match
    private static Vector3f[] localAABBCorners(Mesh m) {
        Vector3f minL = m.getMinLocal(new Vector3f());
        Vector3f maxL = m.getMaxLocal(new Vector3f());
        return new Vector3f[]{
                new Vector3f(minL.x, minL.y, minL.z),
                new Vector3f(maxL.x, minL.y, minL.z),
                new Vector3f(minL.x, maxL.y, minL.z),
                new Vector3f(maxL.x, maxL.y, minL.z),
                new Vector3f(minL.x, minL.y, maxL.z),
                new Vector3f(maxL.x, minL.y, maxL.z),
                new Vector3f(minL.x, maxL.y, maxL.z),
                new Vector3f(maxL.x, maxL.y, maxL.z),
        };
    }
    private static Vector3f[] transformPoints(Matrix4f M, Vector3f[] pts) {
        Vector3f[] out = new Vector3f[pts.length];
        for (int i=0;i<pts.length;i++) out[i] = M.transformPosition(new Vector3f(pts[i]));
        return out;
    }
    private static float maxMinDistance(Vector3f[] A, Vector3f[] B) {
        float maxMin = 0f;
        for (Vector3f a : A) {
            float best2 = Float.MAX_VALUE;
            for (Vector3f b : B) {
                float dx=a.x-b.x, dy=a.y-b.y, dz=a.z-b.z;
                float d2 = dx*dx+dy*dy+dz*dz;
                if (d2 < best2) best2 = d2;
            }
            float d = (float)Math.sqrt(best2);
            if (d > maxMin) maxMin = d;
        }
        return maxMin;
    }

    // basis for wedge near-snap
    private static class Basis { Vector3f right=new Vector3f(), up=new Vector3f(), fwd=new Vector3f(); }
    private static Basis basisFrom(Matrix4f M) {
        Basis b = new Basis();
        M.getColumn(0, b.right).normalize();
        M.getColumn(1, b.up).normalize();
        M.getColumn(2, b.fwd).normalize();
        return b;
    }
    private static float dotAbs(Vector3f a, Vector3f b) { return Math.abs(a.x*b.x + a.y*b.y + a.z*b.z); }

    private static PartType guessTypeFromMesh(Mesh m) {
        Vector3f min = m.getMinLocal(new Vector3f());
        Vector3f max = m.getMaxLocal(new Vector3f());
        Vector3f size = new Vector3f(max).sub(min);
        float ratioY = size.y / Math.max(Math.max(size.x, size.z), 1e-6f);
        if (ratioY < 0.35f) return PartType.PLATE;
        if (ratioY < 0.7f)  return PartType.WEDGE;
        return PartType.BOX;
    }
    private static Mesh meshForType(PartType t, Mesh box, Mesh plate, Mesh wedge) {
        switch (t) {
            case BOX:   return box;
            case PLATE: return plate;
            case WEDGE: return wedge;
            default:    return box;
        }
    }
    // Load shape by index: 0 = Pyramid, 1 = Parthenon, 2 = Eiffel
    private static java.util.List<TargetSlot> loadShapeByIndex(int idx) {
        switch (idx) {
            case 0: return layout.SlotLayout.pyramidGiza();
            case 1: return layout.SlotLayout.eiffelV1();
            default:
            case 2: return layout.SlotLayout.parthenonAthens();
        }
    }

}
