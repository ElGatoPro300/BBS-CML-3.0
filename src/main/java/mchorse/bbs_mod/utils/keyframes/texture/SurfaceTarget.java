package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;

/**
 * A texture a shared wave has to cross.
 *
 * @param id       the id of its track
 * @param chain    the chain of body parts to its form below the owner ({@code ""} for the owner)
 * @param material the name of the material, or empty for the texture of the form
 * @param image    an image of the track, which gives a flat form the shape of its quad
 */
public record SurfaceTarget(String id, String chain, String material, Link image)
{
}
