package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskOp;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskParticleMode;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskSpace;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

/** A spatial mask that the colour modifiers listed in {@link #colorTargets} use. It draws nothing itself. Data only. */
public class ColorMaskModifier extends ColorModifier implements IColorModifier
{
    public final ValueString shape = new ValueString("shape", ColorMaskShape.BOX.id);
    public final ValueString space = new ValueString("space", ColorMaskSpace.FORM.id);
    public final ValueString op = new ValueString("op", ColorMaskOp.UNION.id);
    /** The uid of the replay a mask in the REPLAY space follows (see Replay#uid); empty for none. */
    public final ValueString replay = new ValueString("replay", "");
    /** Whether a mask in the REPLAY space also turns with the replay (otherwise it only follows its position). Keyed. */
    public final ValueBoolean replayRotation = new ValueBoolean("replay_rotation", false);
    /** How a particle form reads the mask: at the centre of each particle (off, the default) or inside each one (on). Keyed. */
    public final ValueBoolean particleVertex = new ValueBoolean("particle_vertex", false);
    public final ValueFloat positionX = new ValueFloat("position_x", 0F);
    public final ValueFloat positionY = new ValueFloat("position_y", 0F);
    public final ValueFloat positionZ = new ValueFloat("position_z", 0F);
    public final ValueFloat rotationX = new ValueFloat("rotation_x", 0F);
    public final ValueFloat rotationY = new ValueFloat("rotation_y", 0F);
    public final ValueFloat rotationZ = new ValueFloat("rotation_z", 0F);
    public final ValueFloat sizeX = new ValueFloat("size_x", 1F, 0F, 100000F);
    public final ValueFloat sizeY = new ValueFloat("size_y", 1F, 0F, 100000F);
    public final ValueFloat sizeZ = new ValueFloat("size_z", 1F, 0F, 100000F);
    public final ValueFloat pivotX = new ValueFloat("pivot_x", 0F);
    public final ValueFloat pivotY = new ValueFloat("pivot_y", 0F);
    public final ValueFloat pivotZ = new ValueFloat("pivot_z", 0F);
    public final ValueFloat softness = new ValueFloat("softness", 0F, 0F, 1F);
    public final ValueFloat strength = new ValueFloat("strength", 1F, 0F, 1F);
    public final ValueBoolean invert = new ValueBoolean("invert", false);
    public final ValueBoolean anchorBottom = new ValueBoolean("anchor_bottom", false);
    public final ValueStringKeys colorTargets = new ValueStringKeys("color_targets");
    public static final String TEXTURE = "texture";
    public static final String REPLAY = "replay";

    /** The image of the Texture shape; keyed as a track of links, with the frame suffix of the texture tracks. */
    public final ValueLink texture = new ValueLink(TEXTURE, null);

    public ColorMaskModifier()
    {
        this.add(this.shape);
        this.add(this.space);
        this.add(this.op);
        this.add(this.replay);
        this.add(this.replayRotation);
        this.add(this.particleVertex);
        this.add(this.positionX);
        this.add(this.positionY);
        this.add(this.positionZ);
        this.add(this.rotationX);
        this.add(this.rotationY);
        this.add(this.rotationZ);
        this.add(this.sizeX);
        this.add(this.sizeY);
        this.add(this.sizeZ);
        this.add(this.pivotX);
        this.add(this.pivotY);
        this.add(this.pivotZ);
        this.add(this.softness);
        this.add(this.strength);
        this.add(this.invert);
        this.add(this.anchorBottom);
        this.add(this.colorTargets);
        this.add(this.texture);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        LimbReach reach = this.reach(target, env);
        /* In the Limb scope a mask that names no limb here covers nothing: it weighs 0 instead of dropping out, which would leave its effects on the whole form */
        boolean nowhere = reach.isNone() && this.active(env) && this.targetFilter.getScope() == ModifierScope.LIMB;

        if ((reach.isNone() && !nowhere) || this.colorTargets.get().isEmpty())
        {
            return;
        }

        /* A replay that is keyed changes over the keys: the volume carries both ends of the change */
        ModifierKeyframeResolver.StringBlend replay = this.keyedBlend(env, REPLAY, this.replay.get());
        ColorMaskVolume volume = new ColorMaskVolume(
            ColorMaskShape.fromId(this.shape.get()), ColorMaskSpace.fromId(this.space.get()),
            this.keyedFloat(env, "position_x", this.positionX.get()), this.keyedFloat(env, "position_y", this.positionY.get()), this.keyedFloat(env, "position_z", this.positionZ.get()),
            this.keyedFloat(env, "rotation_x", this.rotationX.get()), this.keyedFloat(env, "rotation_y", this.rotationY.get()), this.keyedFloat(env, "rotation_z", this.rotationZ.get()),
            this.keyedFloat(env, "size_x", this.sizeX.get()), this.keyedFloat(env, "size_y", this.sizeY.get()), this.keyedFloat(env, "size_z", this.sizeZ.get()),
            this.keyedFloat(env, "softness", this.softness.get()), this.keyedFlag(env, "anchor_bottom", this.anchorBottom.get()),
            this.keyedFloat(env, "pivot_x", this.pivotX.get()), this.keyedFloat(env, "pivot_y", this.pivotY.get()), this.keyedFloat(env, "pivot_z", this.pivotZ.get()),
            replay.to(), this.keyedFlag(env, "replay_rotation", this.replayRotation.get()), replay.from(), replay.mix());

        ColorMaskLayer layer = new ColorMaskLayer(volume, ColorMaskOp.fromId(this.op.get()), this.keyedFlag(env, "invert", this.invert.get()), this.keyedFloat(env, "strength", this.strength.get()), this.keyedLink(env, "texture", this.texture.get()), this.keyedFlag(env, "particle_vertex", this.particleVertex.get()) ? ColorMaskParticleMode.VERTEX : ColorMaskParticleMode.CENTRE, limbsOf(reach));

        target.table().addMask(nowhere ? layer.silenced() : layer, this.colorTargets.get(), this.renderLayers.reach());
    }

    @Override
    public boolean canBeMasked()
    {
        return false;
    }

    @Override
    public Link getType()
    {
        return ColorMaskModifierType.ID;
    }

    /** The volume with the stored values (the keyed values are resolved by the caller). */
    public ColorMaskVolume volume()
    {
        return new ColorMaskVolume(
            ColorMaskShape.fromId(this.shape.get()), ColorMaskSpace.fromId(this.space.get()),
            this.positionX.get(), this.positionY.get(), this.positionZ.get(),
            this.rotationX.get(), this.rotationY.get(), this.rotationZ.get(),
            this.sizeX.get(), this.sizeY.get(), this.sizeZ.get(),
            this.softness.get(), this.anchorBottom.get(),
            this.pivotX.get(), this.pivotY.get(), this.pivotZ.get(),
            this.replay.get(), this.replayRotation.get()
        );
    }

    /** The mask as an entry of the list of an effect, with the stored values. */
    public ColorMaskLayer layer()
    {
        return new ColorMaskLayer(this.volume(), ColorMaskOp.fromId(this.op.get()), this.invert.get(), this.strength.get(), this.texture.get(), this.particleVertex.get() ? ColorMaskParticleMode.VERTEX : ColorMaskParticleMode.CENTRE);
    }
}
