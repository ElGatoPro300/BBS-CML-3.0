package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.resources.Link;

/**
 * The bobbers of a fishing line at a tick: a picture turned to the camera at the ends that are asked for.
 *
 * @param origin      whether the end of the holder has one
 * @param destination whether the destination has one
 * @param size        the side of the picture, in blocks
 * @param x           how far the pictures are moved from the end, in blocks, as {@code y} and {@code z}
 * @param dip         how far down the bite has the one of the destination, in blocks
 * @param texture     the picture, or {@code null} for the one of the game
 * @param layers      the render layers of the bobbers, or {@code null} when they are in the ones of the rope
 */
public record BobberSettings(boolean origin, boolean destination, float size, float x, float y, float z, float dip, Link texture, RenderLayerSet layers)
{}
