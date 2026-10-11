package mchorse.bbs_mod.modifiers.ui.timeline;

/**
 * When set on a timeline-mounted {@code UIModifierPanel}, animatable params
 * read/write replay or state keyframes instead of form defaults.
 */
public interface ModifierAnimatableSink
{
    void writeFloat(String paramId, float value);

    float readFloat(String paramId, float formDefault);
}
