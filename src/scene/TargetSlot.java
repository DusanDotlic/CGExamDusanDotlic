package scene;

import org.joml.Vector3f;

public class TargetSlot extends Node {
    public final String label;
    public final PartType solutionType;
    public final Vector3f solutionRotDeg = new Vector3f();
    public float solutionScale = 1.0f;

    public Part placed = null;
    public boolean snapped = false;

    // visual feedback when snapping/perfect-match confirms
    public float snapFlash = 0f; // seconds remaining

    // HUD popup request flag
    public boolean popQueued = false;

    public TargetSlot(String label, float x, float y, float z,
                      PartType type, Vector3f rotDeg, float scale) {
        this.label = label;
        this.position.set(x, y, z);
        this.solutionType = type;
        this.solutionRotDeg.set(rotDeg);
        this.solutionScale = scale;
    }

    public boolean isEmpty() { return placed == null; }
}
