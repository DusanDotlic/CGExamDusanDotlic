package scene;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class Node {
    public final Vector3f position = new Vector3f(0,0,0);
    public final Vector3f rotationDeg = new Vector3f(0,0,0); // Euler XYZ in degrees
    public final Vector3f scale = new Vector3f(1,1,1);

    private final List<Node> children = new ArrayList<>();

    // Cached model matrix (recomputed on request)
    public Matrix4f model(Matrix4f out) {
        if (out == null) out = new Matrix4f();
        out.identity()
                .translate(position)
                .rotateXYZ((float)Math.toRadians(rotationDeg.x),
                        (float)Math.toRadians(rotationDeg.y),
                        (float)Math.toRadians(rotationDeg.z))
                .scale(scale);
        return out;
    }

    public void add(Node child) { children.add(child); }
    public List<Node> children() { return children; }
}
