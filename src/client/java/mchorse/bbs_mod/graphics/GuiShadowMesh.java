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
            mesh.vertex(matrix, innerX[i], innerY[i]).color(innerColor);
        }
        for (int i = 0; i < 4; i++)
        {
            int next = (i + 1) % 4;
            mesh.vertex(matrix, innerX[i], innerY[i]).color(innerColor);
            mesh.vertex(matrix, outerX[i], outerY[i]).color(outerColor);
            mesh.vertex(matrix, outerX[next], outerY[next]).color(outerColor);
            mesh.vertex(matrix, innerX[next], innerY[next]).color(innerColor);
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
                mesh.vertex(matrix, x, y).color(innerColor);
                mesh.vertex(matrix, x + ax * inner, y + ay * inner).color(innerColor);
                mesh.vertex(matrix, x + bx * inner, y + by * inner).color(innerColor);
                mesh.vertex(matrix, x, y).color(innerColor);
            }
            if (inner < radius)
            {
                mesh.vertex(matrix, x + ax * inner, y + ay * inner).color(innerColor);
                mesh.vertex(matrix, x + ax * radius, y + ay * radius).color(outerColor);
                mesh.vertex(matrix, x + bx * radius, y + by * radius).color(outerColor);
                mesh.vertex(matrix, x + bx * inner, y + by * inner).color(innerColor);
            }
        }
        return mesh;
    }

    private GuiShadowMesh()
    {}
}
