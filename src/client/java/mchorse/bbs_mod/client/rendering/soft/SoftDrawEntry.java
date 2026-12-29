package mchorse.bbs_mod.client.rendering.soft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

/**
 * What the adapter keeps of one soft draw: the matrices, fog and lighting uniform slice of the moment
 * it was submitted, the callback that draws it, and an optional release hook run once it finishes
 * or is discarded. The slice of a form that waits in several of them says which one it is.
 */
public record SoftDrawEntry(Matrix4f projection, ProjectionType projectionType, Matrix4f modelView, SoftFogSnapshot fog, GpuBufferSlice shaderLights, Runnable draw, Runnable onRelease, SoftSlices slices, int slice)
{
    public SoftDrawEntry(Matrix4f projection, ProjectionType projectionType, Matrix4f modelView, SoftFogSnapshot fog, GpuBufferSlice shaderLights, Runnable draw)
    {
        this(projection, projectionType, modelView, fog, shaderLights, draw, null, null, 0);
    }

    public void release()
    {
        if (this.onRelease != null)
        {
            this.onRelease.run();
        }
    }
}
