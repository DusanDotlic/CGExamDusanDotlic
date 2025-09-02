package layout;

import org.joml.Vector3f;
import scene.PartType;
import scene.TargetSlot;

import java.util.ArrayList;
import java.util.List;

public class SlotLayout {

    public static List<TargetSlot> eiffelV1() {
        List<TargetSlot> L = new ArrayList<>();

        float yBase = 0.5f;

        // ---------- BASE (tight) ----------
        L.add(box("B1", -2.60f, yBase, 0.0f, 0.70f));
        L.add(box("B5",  2.60f, yBase, 0.0f, 0.70f));

        // ---------- LEVEL 1 ----------
        float yL1 = 1.7f;
        L.add(wedge("L1A", -2.20f, yL1, 0.0f, 1.05f));
        L.add(wedge("L1E",  2.20f, yL1, 0.0f, 1.05f));
        L.add(plate  ("L1F",  0.00f,  2.20f, 0.0f, 1.30f));

        // ---------- LEVEL 2 ----------
        float yL2 = 3.3f;
        L.add(box  ("L2C",  0f, yL2, 0.0f, 0.90f));
        L.add(box  ("L2F",  0.00f, 4.90f, 0.0f, 0.70f));
        L.add(box  ("L2F",  0.00f, 6.20f, 0.0f, 0.60f));

        // ---------- UPPER ----------
        L.add(plate("S1",  0.00f, 6.93f, 0.0f, 0.55f));
        L.add(box  ("S2",  0.00f, 7.6f, 0.0f, 0.50f));

        return L;
    }

    // ---- Factory helpers that set rotation correctly (wedge yaw outward) ----
    private static TargetSlot box(String label, float x, float y, float z, float s) {
        return new TargetSlot(label, x, y, z, PartType.BOX, new Vector3f(0,0,0), s);
    }
    private static TargetSlot plate(String label, float x, float y, float z, float s) {
        return new TargetSlot(label, x, y, z, PartType.PLATE, new Vector3f(0,0,0), s);
    }
    private static TargetSlot wedge(String label, float x, float y, float z, float s) {
        // Align +Z to outward vector on XZ plane. If your wedge faces backwards, flip signs here.
        float yawDeg = (float) java.lang.Math.toDegrees(java.lang.Math.atan2(x, z));
        return new TargetSlot(label, x, y, z, PartType.WEDGE, new Vector3f(0, yawDeg, 0), s);
    }
}
