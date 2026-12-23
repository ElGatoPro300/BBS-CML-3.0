package mchorse.bbs_mod.client.rendering.soft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.ProjectionType;

/**
 * What the adapter keeps of one soft draw: the matrices, fog and lighting uniform slice of the moment
 * it was submitted, the callback that draws it, and an optional release hook run once it finishes
 * or is discarded.
 */
public record SoftDrawEntry(Matrix4f projection, ProjectionType projectionType, Matrix4f modelView, SoftFogSnapshot fog, GpuBufferSlice shaderLights, Runnable draw, Runnable onRelease)
{
    public SoftDrawEntry(Matrix4f projection, ProjectionType projectionType, Matrix4f modelView, SoftFogSnapshot fog, GpuBufferSlice shaderLights, Runnable draw)
    {
        this(projection, projectionType, modelView, fog, shaderLights, draw, null);
    }

    public void release()
    {
        if (this.onRelease != null)
        {
            this.onRelease.run();
        }
    }
}
