package scene;

import org.joml.Matrix4f;
import org.joml.Vector3f;

public class Camera {
    private final Vector3f position = new Vector3f(0f, 1.5f, 4f);
    private float yaw = -90f;
    private float pitch = 0f;

    private boolean perspective = true;
    private float fovDeg = 60f;
    private float near = 0.1f;
    private float far = 100f;

    private final Matrix4f view = new Matrix4f();
    private final Matrix4f proj = new Matrix4f();

    public void toggleProjection() { perspective = !perspective; }

    public void updateProjection(int width, int height) {
        float aspect = Math.max(1, width) / (float)Math.max(1, height);
        proj.identity();
        if (perspective) {
            proj.perspective((float)Math.toRadians(fovDeg), aspect, near, far);
        } else {
            float orthoScale = 3f;
            proj.ortho(-orthoScale*aspect, orthoScale*aspect, -orthoScale, orthoScale, near, far);
        }
    }

    public void updateView() {
        // If an explicit look-at target is set, ignore yaw/pitch and use that.
        if (useLookAt) {
            view.identity().lookAt(position, lookTarget, new Vector3f(0, 1, 0));
            return;
        }

        // Default: compute from yaw/pitch
        Vector3f front = new Vector3f(
                (float)Math.cos(Math.toRadians(yaw)) * (float)Math.cos(Math.toRadians(pitch)),
                (float)Math.sin(Math.toRadians(pitch)),
                (float)Math.sin(Math.toRadians(yaw)) * (float)Math.cos(Math.toRadians(pitch))
        ).normalize();
        Vector3f center = new Vector3f(position).add(front);
        view.identity().lookAt(position, center, new Vector3f(0,1,0));
    }


    public Matrix4f getView() { return view; }
    public Matrix4f getProj() { return proj; }
    public Vector3f getPosition() { return position; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }

    public void setPerspective(boolean p) { this.perspective = p; }

    public void setYaw(float y) { this.yaw = y; }

    public void setPitch(float p) { this.pitch = Math.max(-89f, Math.min(89f, p)); }


    public void move(Vector3f delta) { position.add(delta); }
    public void addYaw(float d) { yaw += d; }
    public void addPitch(float d) { pitch = Math.max(-89f, Math.min(89f, pitch + d)); }

    public boolean isPerspective() { return perspective; }

    // --- Look-at override (lets Main orbit around a fixed pivot) ---
    private boolean useLookAt = false;
    private final Vector3f lookTarget = new Vector3f();

    public void setLookAt(Vector3f target) {
        useLookAt = true;
        lookTarget.set(target);
    }

    public void clearLookAt() {
        useLookAt = false;
    }

}
