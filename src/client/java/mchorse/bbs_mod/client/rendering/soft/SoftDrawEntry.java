package mchorse.bbs_mod.client.rendering.soft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.ProjectionType;

/**
 * What the adapter keeps of one soft draw: the matrices and fog of the moment
 * it was submitted, and the callback that draws it.
 */
public record SoftDrawEntry(Matrix4f projection, ProjectionType projectionType, Matrix4f modelView, SoftFogSnapshot fog, Runnable draw)
{}
