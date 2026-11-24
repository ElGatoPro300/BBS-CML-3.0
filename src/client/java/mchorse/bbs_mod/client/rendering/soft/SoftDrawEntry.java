package mchorse.bbs_mod.client.rendering.soft;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What the adapter keeps of one soft draw: the matrices, fog and light directions of the moment
 * it was submitted, and the callback that draws it.
 */
public record SoftDrawEntry(Matrix4f projection, Matrix4f modelView, SoftFogSnapshot fog, Vector3f light0, Vector3f light1, Runnable draw)
{}
