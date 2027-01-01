package mchorse.bbs_mod.graphics;

/** Records a triangle strip using the shared deferred GUI triangle adapter. */
public final class GuiTriangleStripMesh extends GuiTriangleMesh
{
    @Override
    public boolean isStrip()
    {
        return true;
    }
}
