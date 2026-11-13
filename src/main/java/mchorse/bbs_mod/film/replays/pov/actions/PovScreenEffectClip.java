package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/** Editable effect presentation; neither a live status effect nor an imperative game action. */
public final class PovScreenEffectClip extends PovScreenClip
{
    public static final List<String> TYPES = List.of("suffocation", "underwater", "pumpkin", "spyglass", "frost", "portal", "fire", "vignette",
        "totem", "nausea", "night_vision", "blindness", "darkness");

    public final KeyframeChannel<Float> intensity = this.channel("intensity", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> phase = this.channel("phase", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> scale = this.channel("scale", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> offsetX = this.channel("offset_x", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> offsetY = this.channel("offset_y", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Color> tint = this.channel("tint", KeyframeFactories.COLOR);
    public final KeyframeChannel<String> item = this.channel("item", KeyframeFactories.ITEM_SNAPSHOT);
    public final KeyframeChannel<String> block = this.channel("block", KeyframeFactories.BLOCK_SNAPSHOT);
    public final KeyframeChannel<Link> texture = this.channel("texture", KeyframeFactories.LINK);

    public PovScreenEffectClip()
    {
        super("fire");
        this.canvasHeight.set(180);
    }

    public float strength(float replayTick)
    {
        float local = this.sourceTick(replayTick);
        float opacity = this.opacity(replayTick) * (float) this.layout.value(this.layout.opacity, local);
        return Math.max(0F, Math.min(1F, this.intensity.interpolate(local, this.defaultIntensity()) * opacity));
    }

    public float defaultIntensity()
    {
        return this.type.get().equals("underwater") ? 0.1F : this.type.get().equals("vignette") ? 0.5F : 1F;
    }

    @Override
    protected Clip create()
    {
        return new PovScreenEffectClip();
    }
}
