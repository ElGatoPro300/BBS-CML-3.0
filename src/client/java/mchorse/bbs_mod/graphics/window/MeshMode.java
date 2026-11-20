package mchorse.bbs_mod.graphics.window;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

public enum MeshMode
{
    LINES(PrimitiveTopology.LINES),
    TRIANGLES(PrimitiveTopology.TRIANGLES),
    QUADS(PrimitiveTopology.QUADS);

    public final PrimitiveTopology drawMode;

    MeshMode(PrimitiveTopology drawMode)
    {
        this.drawMode = drawMode;
    }
}
