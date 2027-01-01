package mchorse.bbs_mod.graphics;

import org.joml.Matrix3x2fc;

/** Shadow geometry for the deferred GUI; triangles are represented as degenerate quads. */
public final class GuiShadowMesh
{
    public static GuiQuadMesh rectangle(Matrix3x2fc matrix, int left, int top, int right, int bottom,
        int offset, int innerColor, int outerColor)
    {
        GuiQuadMesh mesh = new GuiQuadMesh();
        float[] innerX = {left, left, right, right};
        float[] innerY = {top, bottom, bottom, top};
        float[] outerX = {left - offset, left - offset, right + offset, right + offset};
        float[] outerY = {top - offset, bottom + offset, bottom + offset, top - offset};

        for (int i = 0; i < 4; i++)
        {
            mesh.addVertexWith2DPose(matrix, innerX[i], innerY[i]).setColor(innerColor);
        }
        for (int i = 0; i < 4; i++)
        {
            int next = (i + 1) % 4;
            mesh.addVertexWith2DPose(matrix, innerX[i], innerY[i]).setColor(innerColor);
            mesh.addVertexWith2DPose(matrix, outerX[i], outerY[i]).setColor(outerColor);
            mesh.addVertexWith2DPose(matrix, outerX[next], outerY[next]).setColor(outerColor);
            mesh.addVertexWith2DPose(matrix, innerX[next], innerY[next]).setColor(innerColor);
        }
        return mesh;
    }

    public static GuiQuadMesh circle(Matrix3x2fc matrix, int x, int y, int radius, int innerRadius,
        int segments, int innerColor, int outerColor)
    {
        GuiQuadMesh mesh = new GuiQuadMesh();
        if (radius <= 0 || segments < 3)
        {
            return mesh;
        }
        int inner = Math.max(0, Math.min(radius, innerRadius));
        for (int i = 0; i < segments; i++)
        {
            double a = -i * Math.PI * 2D / segments;
            double b = -(i + 1) * Math.PI * 2D / segments;
            float ax = (float) Math.cos(a), ay = (float) Math.sin(a);
            float bx = (float) Math.cos(b), by = (float) Math.sin(b);

            if (inner > 0)
            {
                mesh.addVertexWith2DPose(matrix, x, y).setColor(innerColor);
                mesh.addVertexWith2DPose(matrix, x + ax * inner, y + ay * inner).setColor(innerColor);
                mesh.addVertexWith2DPose(matrix, x + bx * inner, y + by * inner).setColor(innerColor);
                mesh.addVertexWith2DPose(matrix, x, y).setColor(innerColor);
            }
            if (inner < radius)
            {
                mesh.addVertexWith2DPose(matrix, x + ax * inner, y + ay * inner).setColor(innerColor);
                mesh.addVertexWith2DPose(matrix, x + ax * radius, y + ay * radius).setColor(outerColor);
                mesh.addVertexWith2DPose(matrix, x + bx * radius, y + by * radius).setColor(outerColor);
                mesh.addVertexWith2DPose(matrix, x + bx * inner, y + by * inner).setColor(innerColor);
            }
        }
        return mesh;
    }

    private GuiShadowMesh()
    {}
}
