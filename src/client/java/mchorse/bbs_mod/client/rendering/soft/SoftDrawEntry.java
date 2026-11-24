package mchorse.bbs_mod.client.rendering.soft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

/**
 * What the adapter keeps of one soft draw: the matrices, fog and lighting uniform slice of the moment
 * it was submitted, and the callback that draws it.
 */
public record SoftDrawEntry(Matrix4f projection, ProjectionType projectionType, Matrix4f modelView, SoftFogSnapshot fog, GpuBufferSlice shaderLights, Runnable draw)
{}
