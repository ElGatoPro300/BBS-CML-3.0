package mchorse.bbs_mod.modifiers.rope;

/**
 * Where a fishing line is in one of its states.
 *
 * @param start   the tick of the key that began the state, the same all along it
 * @param elapsed the ticks since then
 * @param left    the ticks until the next state, {@code -1} when no key says
 */
public record FishPhase(FishState state, float start, float elapsed, float left)
{}
