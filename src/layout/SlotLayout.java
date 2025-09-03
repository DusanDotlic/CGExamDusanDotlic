package layout;

import org.joml.Vector3f;
import scene.PartType;
import scene.TargetSlot;

import java.util.ArrayList;
import java.util.List;

public class SlotLayout {

    /** Pyramid of Giza — simple stepped pyramid silhouette. */
    public static List<TargetSlot> pyramidGiza() {
        List<TargetSlot> L = new ArrayList<>();

        float y = 0.5f;
        // Base (3x3)
        L.add(wedge("W1",  0.0f, y,  2.4f, 1f));
        L.add(wedge("W2", -2.4f, y,  0.0f, 1f));
        L.add(box("B1",  0.0f, 0.95f,  0.0f, 1f));
        L.add(wedge("W3",  2.4f, y,  0.0f, 1f));
        L.add(wedge("W4",  0.0f, y, -2.4f, 1f));

        return L;
    }

    public static List<TargetSlot> eiffelV1() {
        List<TargetSlot> L = new ArrayList<>();

        float yBase = 0.5f;

        // ---------- BASE (tight) ----------
        L.add(box("B1", -2.80f, yBase, 0.0f, 1f));
        L.add(box("B2",  2.80f, yBase, 0.0f, 1f));

        // ---------- LEVEL 1 ----------
        float yL1 = 1.8f;
        L.add(plate("L1A", -1.85f, yL1, 0.0f, 1f));
        L.add(plate("L1E",  1.85f, yL1, 0.0f, 1f));
        L.add(wedge("L1F",  1.85f,  2.50f, 0.0f, 1f));
        L.add(wedge("L1F",  -1.85f,  2.50f, 0.0f, 1f));

        // ---------- LEVEL 2 ----------
        float yL2 = 3.3f;
        L.add(box  ("L2C",  0f, yL2, 0.0f, 1f));
        L.add(box  ("L2B2",  0.00f, 5.20f, 0.0f, 1f));

        // ---------- UPPER ----------
        L.add(plate("S1",  0.00f, 6.40f, 0.0f, 1f));
        L.add(box  ("S2",  0.00f, 7.6f, 0.0f, 1f));

        return L;
    }


    /** Parthenon — simplified colonnade with roof slab and pediments. */
    public static List<TargetSlot> parthenonAthens() {
        List<TargetSlot> L = new ArrayList<>();

        float yBase = 0.5f;

        // Left row column
        L.add(box("B11",  -3.2f, yBase,  0.0f, 1f));
        L.add(box("B12",  -3.2f, 2.6f,  0.0f, 1f));
        // Center row column
        L.add(box("B21",  0.0f, yBase,  0.0f, 1f));
        L.add(box("B22",  0.0f, 2.6f,  0.0f, 1f));
        // Right column
        L.add(box("B31",  3.2f, yBase,  0.0f, 1f));
        L.add(box("B32",  3.2f, 2.6f,  0.0f, 1f));

        // Roof Level 1
        float yRoof = 4.4f;
        L.add(wedge("W1",  -4.4f, yRoof-0.3f,  0.0f, 1f));
        L.add(plate("P1",  -2.4f, yRoof,  0.0f, 1f));
        L.add(plate("P2",  0.0f, yRoof,  0.0f, 1f));
        L.add(plate("P3",  2.4f, yRoof,  0.0f, 1f));
        L.add(wedge("W2",  4.4f, yRoof-0.3f,  0.0f, 1f));

        // Roof Level 2
        float yRoof2 = 5.6f;
        L.add(wedge("W21",  -2.2f, yRoof2-0.3f,  0.0f, 1f));
        L.add(plate("P21",  0.0f, yRoof2,  0.0f, 1f));
        L.add(wedge("W22",  2.2f, yRoof2-0.3f,  0.0f, 1f));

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
