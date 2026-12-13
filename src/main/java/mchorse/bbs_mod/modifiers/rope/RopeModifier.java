package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.effects.IRopeModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.RopeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.ArrayList;
import java.util.List;

/**
 * What the Leash and the Fishing line share: a rope from the form that holds it to a destination.
 * A type only sets its defaults and adds its extras. Every choice is stored as the ordinal of its
 * enum in a float, which is how the modifier system keys a choice.
 */
public abstract class RopeModifier extends Modifier implements IRopeModifier
{
    /** Ropes belong to layer 1 by default, so what is made for the holder (a color) does not reach them. */
    public static final RenderLayerSet DEFAULT_LAYERS = RenderLayerSet.of(1);
    public static final float DEFAULT_THICKNESS = 0.025F;
    public static final float DEFAULT_BLEND_TICKS = 3F;
    public static final float MAX_SEGMENTS = 128F;

    public final ValueFloat curve;
    public final ValueFloat style;
    /** How many pieces the curve is drawn with; 0 follows the curve. */
    public final ValueFloat segments = new ValueFloat("segments", 0F, 0F, MAX_SEGMENTS);
    public final ValueFloat thickness = new ValueFloat("thickness", DEFAULT_THICKNESS, 0F, 1F);
    public final ValueFloat sag = new ValueFloat("sag", 0F, -16F, 16F);
    public final ValueFloat colorR;
    public final ValueFloat colorG;
    public final ValueFloat colorB;
    public final ValueFloat colorA = new ValueFloat("color_a", 1F, 0F, 1F);
    public final ValueFloat color2R;
    public final ValueFloat color2G;
    public final ValueFloat color2B;
    public final ValueFloat color2A = new ValueFloat("color2_a", 1F, 0F, 1F);
    public final ValueFloat hand = new ValueFloat("hand", 0F, 0F, 1F);

    public final ValueFloat originAnchor = new ValueFloat("origin_anchor", 0F, 0F, 3F);
    /** Where the ropes start, from their anchor: one offset for all of them. */
    public final ValueFloat originX = new ValueFloat("origin_x", 0F);
    public final ValueFloat originY = new ValueFloat("origin_y", 0F);
    public final ValueFloat originZ = new ValueFloat("origin_z", 0F);

    public final ValueFloat destinationMode = new ValueFloat("destination_mode", 0F, 0F, 1F);
    public final ValueFloat destinationAnchor = new ValueFloat("destination_anchor", 0F, 0F, 3F);
    /** The hand of the destination, when the rope is tied to one. */
    public final ValueFloat destinationHand = new ValueFloat("destination_hand", 0F, 0F, 1F);
    /** The uid of the destination replay. */
    public final ValueString destinationReplay = new ValueString("destination_replay", "");
    /** The bone of the destination, empty for the replay itself. */
    public final ValueString destinationMember = new ValueString("destination_member", "");
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);
    public final ValueFloat offsetZ = new ValueFloat("offset_z", 0F);
    public final ValueFloat pointX = new ValueFloat("point_x", 0F);
    public final ValueFloat pointY = new ValueFloat("point_y", 0F);
    public final ValueFloat pointZ = new ValueFloat("point_z", 0F);
    /** Off: the point is a place of the world. On: an offset from the base of the holder. */
    public final ValueBoolean relative = new ValueBoolean("relative", false);
    public final ValueFloat blendTicks = new ValueFloat("blend_ticks", DEFAULT_BLEND_TICKS, 0F, 40F);

    /** @param color packed RGB of the two alternating colors of the type */
    protected RopeModifier(RopeCurve defaultCurve, RopeStyle defaultStyle, float[] color, float[] color2)
    {
        this.curve = new ValueFloat("curve", (float) defaultCurve.ordinal(), 0F, RopeCurve.values().length - 1F);
        this.style = new ValueFloat("style", (float) defaultStyle.ordinal(), 0F, RopeStyle.values().length - 1F);
        this.colorR = new ValueFloat("color_r", color[0], 0F, 1F);
        this.colorG = new ValueFloat("color_g", color[1], 0F, 1F);
        this.colorB = new ValueFloat("color_b", color[2], 0F, 1F);
        this.color2R = new ValueFloat("color2_r", color2[0], 0F, 1F);
        this.color2G = new ValueFloat("color2_g", color2[1], 0F, 1F);
        this.color2B = new ValueFloat("color2_b", color2[2], 0F, 1F);
        this.renderLayers.included.redefineDefault(DEFAULT_LAYERS);

        this.add(this.curve);
        this.add(this.style);
        this.add(this.segments);
        this.add(this.thickness);
        this.add(this.sag);
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.colorA);
        this.add(this.color2R);
        this.add(this.color2G);
        this.add(this.color2B);
        this.add(this.color2A);
        this.add(this.hand);
        this.add(this.originAnchor);
        this.add(this.originX);
        this.add(this.originY);
        this.add(this.originZ);
        this.add(this.destinationMode);
        this.add(this.destinationAnchor);
        this.add(this.destinationHand);
        this.add(this.destinationReplay);
        this.add(this.destinationMember);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);
        this.add(this.pointX);
        this.add(this.pointY);
        this.add(this.pointZ);
        this.add(this.relative);
        this.add(this.blendTicks);
    }

    @Override
    public void contributeRope(RopeTarget target, ModifierEnv env)
    {
        if (this.isMuted() || !this.isOn(env))
        {
            return;
        }

        LimbReach reach = LimbReach.of(this, env, target.prefix());

        if (reach.isNone())
        {
            return;
        }

        RopeSettings settings = this.settings(env);

        if (settings.opacity() > 0F)
        {
            target.table().contribute(settings, this.starts(reach), this.renderLayers.reach(), this.instanceId.get(), env.tick(),
                (tick) -> this.isOn(env.withTick(tick)) ? this.settings(env.withTick(tick)) : null);
        }
    }

    private boolean isOn(ModifierEnv env)
    {
        return this.keyedFlag(env, "enabled", this.enabled.get());
    }

    /**
     * What the ropes leave from: none when the whole form is reached, so the anchor chooses. With the Limb scope the base
     * transform is one more marked place, with a rope of its own beside the ones of the bones.
     */
    private List<String> starts(LimbReach reach)
    {
        if (this.targetFilter.getScope() != ModifierScope.LIMB)
        {
            return List.of();
        }

        List<String> starts = new ArrayList<>(reach.limbs());

        if (reach.whole())
        {
            starts.add(LimbTarget.SELF_SEGMENT);
        }

        return starts;
    }

    /** What holds the ropes of the type. */
    protected RopeGrip grip()
    {
        return RopeGrip.LEAD;
    }

    /** Whether a rod of that hand is drawn cast at the tick of the evaluation. */
    protected boolean castsRod(ModifierEnv env)
    {
        return false;
    }

    /** The bobbers at the tick of the evaluation; {@code null} for a type that has none. */
    protected BobberSettings bobbers(ModifierEnv env)
    {
        return null;
    }

    /** The particles at the tick of the evaluation; {@code null} for a type that has none. */
    protected FishingParticles particles(ModifierEnv env)
    {
        return null;
    }

    /** Every parameter at the tick of the evaluation: the keyed value, or the stored one. */
    private RopeSettings settings(ModifierEnv env)
    {
        RopeCurve curve = RopeCurve.at(this.keyedFloat(env, "curve", this.curve.get()));
        RopeStyle style = RopeStyle.at(this.keyedFloat(env, "style", this.style.get()));
        float sag = this.keyedFloat(env, "sag", this.sag.get());
        int asked = Math.round(this.keyedFloat(env, "segments", this.segments.get()));

        /* Between two keys with another replay the end goes from one to the other, as the offset object of an Array does */
        ModifierKeyframeResolver.StringBlend replay = this.keyedBlend(env, "destination_replay", this.destinationReplay.get());

        return new RopeSettings(
            this.grip(),
            this.castsRod(env),
            this.bobbers(env),
            this.particles(env),
            curve,
            style,
            RopeGeometry.segments(curve, style, asked, sag),
            this.keyedFloat(env, "thickness", this.thickness.get()),
            sag,
            this.keyedColor(env.keyContext(), env.maps(), "color_", env.tick(), this.colorR, this.colorG, this.colorB, this.colorA),
            this.keyedColor(env.keyContext(), env.maps(), "color2_", env.tick(), this.color2R, this.color2G, this.color2B, this.color2A),
            Math.max(0F, Math.min(1F, this.keyedFloat(env, "envelope", this.envelope.get()))),
            RopeHand.at(this.keyedFloat(env, "hand", this.hand.get())),
            RopeAnchor.at(this.keyedFloat(env, "origin_anchor", this.originAnchor.get())),
            this.keyedFloat(env, "origin_x", this.originX.get()),
            this.keyedFloat(env, "origin_y", this.originY.get()),
            this.keyedFloat(env, "origin_z", this.originZ.get()),
            RopeDestination.at(this.keyedFloat(env, "destination_mode", this.destinationMode.get())),
            RopeAnchor.at(this.keyedFloat(env, "destination_anchor", this.destinationAnchor.get())),
            RopeHand.at(this.keyedFloat(env, "destination_hand", this.destinationHand.get())),
            replay.from(),
            replay.to(),
            replay.mix(),
            ModifierParamResolver.resolveString(env.keyContext(), env.maps(), this.instanceId.get(), "destination_member", env.tick(), this.destinationMember.get()),
            this.keyedFloat(env, "offset_x", this.offsetX.get()),
            this.keyedFloat(env, "offset_y", this.offsetY.get()),
            this.keyedFloat(env, "offset_z", this.offsetZ.get()),
            this.keyedFloat(env, "point_x", this.pointX.get()),
            this.keyedFloat(env, "point_y", this.pointY.get()),
            this.keyedFloat(env, "point_z", this.pointZ.get()),
            this.keyedFlag(env, "relative", this.relative.get()),
            RopeBlend.progress((tick) -> RopeDestination.at(this.keyedFloat(env.keyContext(), env.maps(), "destination_mode", tick, this.destinationMode.get())), env.tick(), this.blendTicks.get())
        );
    }
}
