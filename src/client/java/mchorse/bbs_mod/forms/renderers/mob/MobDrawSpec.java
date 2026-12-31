package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.bevel.BevelPlan;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.util.math.MatrixStack;

import java.util.function.Predicate;

/**
 * Snapshot of parameters needed to render or replay a mob draw pass.
 */
public record MobDrawSpec(
    MatrixStack stack,
    int light,
    int overlay,
    IEntity target,
    FormRenderingContext picking,
    MobAnimationState baked,
    float delta,
    Color tint,
    boolean depthWrite,
    boolean ui,
    MobAnimationValues values,
    Pose pose,
    Pose poseOverlay,
    Link texture,
    /* The main texture of the mob when the other layers keep their own; null when the texture takes the place of all of them */
    Link only,
    boolean dragon,
    GlintTable glint,
    ColorPassPlan colors,
    ColorBounds bounds,
    MobCapture capture,
    int piece,
    Predicate<String> limbs,
    MobMotion motion,
    MobShape shape,
    /* How much its edges are rounded, or null */
    BevelPlan bevel
)
{
    public MobDrawSpec withPiece(MobCapture capture, int piece, ColorPassPlan colors)
    {
        return new MobDrawSpec(
            this.stack, this.light, this.overlay, this.target, this.picking, this.baked, this.delta, this.tint,
            this.depthWrite, this.ui, this.values, this.pose, this.poseOverlay, this.texture, this.only, this.dragon,
            this.glint, colors, this.bounds, capture, piece, this.limbs, this.motion, this.shape, this.bevel
        );
    }
}
