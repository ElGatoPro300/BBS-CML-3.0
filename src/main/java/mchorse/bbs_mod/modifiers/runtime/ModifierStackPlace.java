package mchorse.bbs_mod.modifiers.runtime;

/**
 * Where the form a walk runs for is, seen from the owner of the stack a modifier is in.
 *
 * @param prefix              the chain of body parts from the owner to the form, as the limbs are written ({@code ""} when the stack is the form's own)
 * @param path                the same chain as the stable path of the properties
 * @param framebufferBoundary whether a framebuffer form lies in between
 */
public record ModifierStackPlace(String prefix, String path, boolean framebufferBoundary)
{}
