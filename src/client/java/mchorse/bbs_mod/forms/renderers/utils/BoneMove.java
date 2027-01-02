package mchorse.bbs_mod.forms.renderers.utils;

import org.joml.Vector3f;

/**
 * What the pose of a bone does to it besides turning it.
 *
 * @param place how much it is moved, in blocks and in the axes it has before it is turned
 * @param size  how many times bigger it is than at rest
 */
public record BoneMove(Vector3f place, Vector3f size)
{}
