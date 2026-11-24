package mchorse.bbs_mod.modifiers.keyframes;

/**
 * Identifies where modifier keyframe data is sourced from during evaluation.
 *
 * <ul>
 *   <li>{@link #FORM_DEFAULTS} — No keyframe storage is active; always use the
 *       modifier's own form-level default values (offline or no replay).</li>
 *   <li>{@link #ANIMATION_STATE} — Keyframes come from an animation-state map
 *       (caller passes those maps; wiring lands in phase 4a).</li>
 *   <li>{@link #FILM_REPLAY} — Keyframes come from the replay's modifier map;
 *       the resolver interpolates them if a non-empty channel exists.</li>
 *   <li>{@link #FILM_CLIP} — Keyframes come from the film-owned clip-modifiers
 *       map ({@code Film.clipModifierKeyframes}); Clip workspace only.</li>
 * </ul>
 */
public enum ModifierKeyframeContext
{
    FORM_DEFAULTS,
    ANIMATION_STATE,
    FILM_REPLAY,
    FILM_CLIP
}
