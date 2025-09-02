package scene;

import engine.Shader;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import engine.Mesh;

public class Part extends Node {
    public final Mesh mesh;

    public Part(Mesh mesh) { this.mesh = mesh; }

    /** Draw with parent transform and a color tint multiplier. */
    public void draw(Shader shader, Matrix4f parentModel, Vector3f tint) {
        Matrix4f myModel = parentModel.mul(this.model(new Matrix4f()), new Matrix4f());
        shader.set("uModel", myModel);
        shader.set("uTint", tint);
        mesh.draw();
        for (Node child : children()) {
            if (child instanceof Part p) {
                p.draw(shader, myModel, tint);
            }
        }
    }
}
