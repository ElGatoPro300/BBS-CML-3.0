package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;

/**
 * The texture a value with layers shows.
 *
 * @param link       what to draw with
 * @param foundation the image it is a variant of: the one that covers everything when a single one does, else what is under the
 *                   layers that mix ({@code null} when the value has no image of its own). A model keeps the textures of its
 *                   materials while this is its default one
 */
public record TextureResult(Link link, Link foundation)
{
}
