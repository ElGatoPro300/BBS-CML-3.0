package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.platform.ProjectionKind;
import mchorse.bbs_mod.platform.ShaderFog;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What the adapter keeps of one soft draw: the matrices, fog and light directions of the moment
 * it was submitted, the callback that draws it, and an optional release hook run once it finishes
 * or is discarded. The slice of a form that waits in several of them says which one it is.
 */
public record SoftDrawEntry(Matrix4f projection, ProjectionKind kind, Matrix4f modelView, ShaderFog fog, Vector3f light0, Vector3f light1, Runnable draw, Runnable onRelease, SoftSlices slices, int slice)
{
    public SoftDrawEntry(Matrix4f projection, ProjectionKind kind, Matrix4f modelView, ShaderFog fog, Vector3f light0, Vector3f light1, Runnable draw)
    {
        this(projection, kind, modelView, fog, light0, light1, draw, null, null, 0);
    }

    public void release()
    {
        if (this.onRelease != null)
        {
            this.onRelease.run();
        }
    }
}
