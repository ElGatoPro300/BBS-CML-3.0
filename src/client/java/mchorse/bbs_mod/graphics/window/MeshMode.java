package mchorse.bbs_mod.graphics.window;

import com.mojang.blaze3d.vertex.VertexFormat;

public enum MeshMode
{
    LINES(VertexFormat.Mode.LINES),
    TRIANGLES(VertexFormat.Mode.TRIANGLES),
    QUADS(VertexFormat.Mode.QUADS);

    public final VertexFormat.Mode drawMode;

    MeshMode(VertexFormat.Mode drawMode)
    {
        this.drawMode = drawMode;
    }
}
