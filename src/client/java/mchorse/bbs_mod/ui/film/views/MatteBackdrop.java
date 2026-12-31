package mchorse.bbs_mod.ui.film.views;

/**
 * What is behind the film while a picture for a transparent video is drawn. It takes the place of the chroma sky.
 *
 * @param color     ARGB
 * @param terrain   whether the blocks of the world are drawn
 * @param billboard how far the plane that hides the sky of a shader pack is, in blocks, or 0 without one
 */
public record MatteBackdrop(int color, boolean terrain, float billboard)
{}
