package mchorse.bbs_mod.graphics.window;

import net.minecraft.client.render.VertexFormat;

public enum MeshMode
{
    LINES(VertexFormat.DrawMode.LINES),
    TRIANGLES(VertexFormat.DrawMode.TRIANGLES),
    QUADS(VertexFormat.DrawMode.QUADS);

    public final VertexFormat.DrawMode drawMode;

    MeshMode(VertexFormat.DrawMode drawMode)
    {
        this.drawMode = drawMode;
    }
}
