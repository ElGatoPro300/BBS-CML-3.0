package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.motion.MotionModifierType;
import mchorse.bbs_mod.modifiers.motion.MotionTolerance;
import mchorse.bbs_mod.modifiers.motion.MotionTracks;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Type of {@link SmearModifier}. */
public class SmearModifierType extends MotionModifierType
{
    /** Every keyed row but the package one. */
    private static final List<String> DOPE_PARAMS = List.of(
        "amount", "max_length", "lead", "squash", "entry_time", "noise", "noise_scale_x", "noise_scale_y", "noise_scale_z", "dissolve", "dissolve_start", "block_size", "seed",
        "dissolve_position_x", "dissolve_position_y", "dissolve_position_z", "dissolve_rotation_x", "dissolve_rotation_y", "dissolve_rotation_z",
        "dissolve_scale_x", "dissolve_scale_y", "dissolve_scale_z", "dissolve_stagger_x", "dissolve_stagger_y", "dissolve_stagger_z",
        "copy_reach", "copy_max_separation", "copy_opacity", "copy_scale_x", "copy_scale_y", "copy_scale_z", "copy_dissolve", "copy_min_speed", "copy_speed_fade", "copy_min_turn", "copy_turn_fade",
        MotionTracks.WINDOW, "min_speed", "speed_fade", "min_turn", "turn_fade", "manual_x", "manual_y", "manual_z", "envelope"
    );

    /** What the end of the smear looks like, and what of it only does something in the Curved mode. */
    private static final List<String> RAGGED = List.of("noise", "noise_scale_x", "noise_scale_y", "noise_scale_z", "dissolve", "dissolve_start", "block_size", "seed");
    private static final List<String> CURVED = List.of("noise", "noise_scale_x", "noise_scale_y", "noise_scale_z");
    /** What only does something with no automatic stagger. */
    private static final List<String> STAGGER = SmearModifier.PATTERN_PARAMS.subList(9, 12);
    /** What only does something with copies, and what of it only when they are apart in time. */
    private static final List<String> COPIES = List.of(
        "copy_reach", "copy_max_separation", "copy_opacity", "copy_scale_x", "copy_scale_y", "copy_scale_z", "copy_dissolve", "copy_min_speed", "copy_speed_fade", "copy_min_turn", "copy_turn_fade"
    );
    private static final List<String> COPIES_IN_TIME = List.of("copy_reach", "copy_max_separation");
    /** What only does something with a tolerance of their own. */
    private static final List<String> COPIES_SPEED = List.of("copy_min_speed", "copy_speed_fade");
    private static final List<String> COPIES_TURN = List.of("copy_min_turn", "copy_turn_fade");
    private static final List<DopeParamGroup> GROUPS = groups();

    private static List<DopeParamGroup> groups()
    {
        List<DopeParamGroup> groups = new ArrayList<>();

        groups.add(new DopeParamGroup("ragged", RAGGED));
        groups.add(new DopeParamGroup("dissolve_pattern", SmearModifier.PATTERN_PARAMS));
        groups.add(new DopeParamGroup("copies", COPIES));
        groups.addAll(MotionTracks.GROUPS);

        return List.copyOf(groups);
    }

    private static boolean isCurved(Modifier modifier)
    {
        return modifier instanceof SmearModifier smear && SmearMode.fromId(smear.mode.get()) == SmearMode.CURVED;
    }

    private static boolean usesStagger(Modifier modifier)
    {
        return modifier instanceof SmearModifier smear && !smear.dissolveAutoStagger.get();
    }

    /** Whether a track of the copies does something. With a direction by hand they are not apart in time. */
    private static boolean usesCopies(Modifier modifier, String param)
    {
        if (!(modifier instanceof SmearModifier smear) || smear.copies.get() <= 0)
        {
            return false;
        }

        if (COPIES_SPEED.contains(param))
        {
            return smear.usesCopyTolerance() && MotionTolerance.By.fromId(smear.copyToleranceBy.get()).usesSpeed();
        }

        if (COPIES_TURN.contains(param))
        {
            return smear.usesCopyTolerance() && MotionTolerance.By.fromId(smear.copyToleranceBy.get()).usesTurn();
        }

        return !(COPIES_IN_TIME.contains(param) && smear.manual.get());
    }

    public SmearModifierType()
    {
        /* The table is registered when its class is first used: later than the first walk, that one would not collect it */
        Objects.requireNonNull(GeometryTable.CAPABILITY);
    }

    @Override
    public Link getId()
    {
        return SmearModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.DEFORM;
    }

    @Override
    public Modifier create()
    {
        return new SmearModifier();
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_PARAMS;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        if (COPIES.contains(paramId))
        {
            return usesCopies(modifier, paramId);
        }

        if (STAGGER.contains(paramId))
        {
            return usesStagger(modifier);
        }

        return CURVED.contains(paramId) ? isCurved(modifier) : super.showsDopeParam(modifier, paramId);
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return isCurved(modifier) + "/" + usesStagger(modifier) + "/" + usesCopies(modifier, "copy_opacity") + "/" + usesCopies(modifier, "copy_min_speed") + "/" + usesCopies(modifier, "copy_min_turn") + "/" + super.dopeLayoutKey(modifier);
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return SmearVariables.ALL;
    }

    @Override
    public List<ExposedVariableFamily> getVariableFamilies()
    {
        return List.of(SmearVariables.LIMB);
    }
}
