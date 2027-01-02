package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraint;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtWay;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The bones of a model that look at its controls: Look At constraints of its form. They come with the presets of the IK, next to what those say of the bones
 * ({@link BoneIKIO}), and are turned on and off with the rest of the controls.
 */
public final class RigLooks
{
    /** Where a preset has them, as the data of the constraints without their ids. */
    public static final String KEY = "constraints";

    private static final String ID = "instance_id";

    /** A bone that looks at another one of the same model. */
    public record Look(String bone, String target)
    {}

    private RigLooks()
    {}

    /** Adds the ones of a preset to a form that only holds its controls. */
    static void read(MapType preset, ModelForm rig)
    {
        for (LookAtModifier look : read(preset))
        {
            rig.modifiers.addModifier(look);
        }
    }

    private static List<LookAtModifier> read(MapType preset)
    {
        List<LookAtModifier> looks = new ArrayList<>();

        for (BaseType data : preset.getList(KEY))
        {
            if (data.isMap() && ModifierRegistry.INSTANCE.fromData(data.asMap()) instanceof LookAtModifier look && isInside(look))
            {
                looks.add(look);
            }
        }

        return looks;
    }

    /** Puts the ones of a form in a preset, which has the format of {@link BoneIKIO}. */
    public static MapType write(ModelForm form, MapType preset)
    {
        ListType list = new ListType();

        for (LookAtModifier look : getModifiers(form))
        {
            MapType data = ModifierRegistry.INSTANCE.toData(look).asMap();

            data.remove(ID);
            list.add(data);
        }

        if (!list.isEmpty())
        {
            /* Without it all the preset would be read as chains */
            if (!preset.has("chains"))
            {
                preset.put("chains", new MapType());
            }

            preset.put(KEY, list);
        }

        return preset;
    }

    /** Whether it makes some bones look at another one of the same form. */
    private static boolean isInside(LookAtModifier look)
    {
        return look.targetReplay.get().isEmpty() && !look.targetMember.get().isEmpty() && look.targetFilter.getScope() == ModifierScope.LIMB && !getBones(look).isEmpty();
    }

    private static List<LookAtModifier> getModifiers(ModelForm form)
    {
        List<LookAtModifier> looks = new ArrayList<>();

        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (modifier instanceof LookAtModifier look && isInside(look))
            {
                looks.add(look);
            }
        }

        return looks;
    }

    private static List<String> getBones(LookAtModifier look)
    {
        List<String> bones = new ArrayList<>();

        for (String id : look.targetFilter.targets.get())
        {
            LimbTarget limb = LimbTarget.parse(id);

            if (limb != null && limb.getChain().isEmpty() && !limb.isSelf())
            {
                bones.add(limb.getBone());
            }
        }

        return bones;
    }

    /** The ones a form has by itself, on or off. */
    static List<Look> getAll(ModelForm form)
    {
        return get(form, (look) -> true);
    }

    /** The same, only the ones that are on. */
    public static List<Look> getEnabled(ModelForm form)
    {
        return get(form, (look) -> look.enabled.get());
    }

    /** The ones that turn from how they are at rest, and so have one place for their control: on or off too. */
    static List<Look> getTurned(ModelForm form)
    {
        return get(form, (look) -> look.rest.get() && look.getWay() != LookAtWay.SLIDE);
    }

    private static List<Look> get(ModelForm form, Predicate<LookAtModifier> wanted)
    {
        List<Look> looks = new ArrayList<>();

        for (LookAtModifier look : getModifiers(form))
        {
            if (wanted.test(look))
            {
                getBones(look).forEach((bone) -> looks.add(new Look(bone, look.targetMember.get())));
            }
        }

        return looks;
    }

    /** The ones that do something now, also the ones that a film gives. */
    static List<Look> getActive(IModel model, ModelForm form)
    {
        List<Look> looks = new ArrayList<>();
        String path = FormUtils.getPath(form);

        for (LimbConstraint constraint : LimbConstraints.of(form, LiveModifierClock.now()).bones())
        {
            if (BoneConstraintApplier.isInside(model, constraint, path))
            {
                looks.add(new Look(constraint.bone(), constraint.member().substring(path.isEmpty() ? 0 : path.length() + 1)));
            }
        }

        return looks;
    }

    /** Leaves only the ones for bones that a model has. */
    static void keep(IModel model, ModelForm rig)
    {
        for (LookAtModifier look : getModifiers(rig))
        {
            if (!model.getAllGroupKeys().contains(look.targetMember.get()) || !model.getAllGroupKeys().containsAll(getBones(look)))
            {
                rig.modifiers.removeModifier(look);
            }
        }
    }

    /** The one of a form for the same bones and the same target, or {@code null}. */
    private static LookAtModifier find(ModelForm form, LookAtModifier wanted)
    {
        for (LookAtModifier look : getModifiers(form))
        {
            if (look.targetMember.get().equals(wanted.targetMember.get()) && look.targetFilter.targets.get().equals(wanted.targetFilter.targets.get()))
            {
                return look;
            }
        }

        return null;
    }

    /** Whether a form has on all the ones that a preset has on. */
    static boolean isOn(ModelForm form, MapType preset)
    {
        for (LookAtModifier wanted : read(preset))
        {
            LookAtModifier look = wanted.enabled.get() ? find(form, wanted) : null;

            if (wanted.enabled.get() && (look == null || !look.enabled.get()))
            {
                return false;
            }
        }

        return true;
    }

    /** Whether a preset has some that are on. */
    static boolean hasEnabled(MapType preset)
    {
        return read(preset).stream().anyMatch((look) -> look.enabled.get());
    }

    /** What the form already has for the same bones stays as it is, only on. */
    static void turnOn(ModelForm form, MapType preset)
    {
        for (LookAtModifier wanted : read(preset))
        {
            LookAtModifier look = find(form, wanted);

            if (look == null)
            {
                form.modifiers.addModifier(wanted);
            }
            else if (wanted.enabled.get() && !look.enabled.get())
            {
                look.enabled.set(true);
            }
        }
    }

    static void turnOff(ModelForm form, MapType preset)
    {
        for (LookAtModifier wanted : read(preset))
        {
            LookAtModifier look = find(form, wanted);

            if (look != null && look.enabled.get())
            {
                look.enabled.set(false);
            }
        }
    }

    /**
     * Leaves a form with the ones of a preset.
     *
     * @param rig the controls of the model, whose ones go when the preset does not have them
     */
    public static void load(ModelForm form, MapType rig, MapType preset)
    {
        List<LookAtModifier> gone = new ArrayList<>(read(rig));
        List<LookAtModifier> loaded = read(preset);

        gone.addAll(loaded);

        for (LookAtModifier look : gone)
        {
            LookAtModifier own = find(form, look);

            if (own != null)
            {
                form.modifiers.removeModifier(own);
            }
        }

        loaded.forEach(form.modifiers::addModifier);
    }
}
