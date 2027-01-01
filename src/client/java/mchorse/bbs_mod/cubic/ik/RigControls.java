package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The controls of a model, turned on and off all at once. They are the ones of the preset of the mod that fits the bones of the model or, when
 * there is none, the ones of its limbs that fold.
 */
public final class RigControls
{
    /**
     * The presets of the mod, from the best one. A preset with another name is the user's and is only given when it is asked for.
     * {@code ik} is the one of the emoticons, and the old name of {@code ik_bend_models} in the presets a user saved.
     */
    private static final List<String> PRESETS = List.of("ik_bends", "ik_bend_models", "ik", "ik_no_bends", "face_controls");
    private static final int BEND_LENGTH = 2;

    private RigControls()
    {}

    /**
     * @param presets the ones of the model, as {@code ModelIKManager} has them
     * @return the controls in the format of {@link BoneIKIO}, with the ones of {@link RigLooks}, only with bones the model has; empty when it can have none
     */
    public static MapType find(IModel model, MapType presets)
    {
        if (model == null)
        {
            return new MapType();
        }

        for (String name : PRESETS)
        {
            ModelForm rig = read(model, presets.getMap(name));

            if (fits(model, rig))
            {
                return RigLooks.write(rig, BoneIKIO.write(rig.bones));
            }
        }

        return BoneIKIO.write(createLimbs(model).bones);
    }

    private static ModelForm read(IModel model, MapType preset)
    {
        ModelForm rig = new ModelForm();

        BoneIKIO.read(preset, rig.bones, false);
        RigLooks.read(preset, rig);
        RigLooks.keep(model, rig);

        for (FormBone bone : getBones(rig))
        {
            if (bone.hasChain() && (!hasBone(model, bone.getId()) || !hasBone(model, bone.ikTarget.get())))
            {
                BoneIKIO.clearChain(bone);
            }

            bone.drivers.set(bone.drivers.get().stream().filter((driver) -> hasBone(model, bone.getId()) && hasBone(model, driver.control())).toList());
        }

        return rig;
    }

    /** Whether the chains of a preset are for the limbs of this model: made for others, they would fold nothing or pull the body too. */
    private static boolean fits(IModel model, ModelForm rig)
    {
        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, rig);
        boolean any = !RigLooks.getAll(rig).isEmpty();

        if (compiled == null)
        {
            return any;
        }

        Set<String> used = new HashSet<>();

        any |= !compiled.controls().isEmpty();

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            if (!rig.bones.getBone(chain.tip()).ik.get().enabled)
            {
                continue;
            }

            if (chain.bend() && !ModelIKRuntime.isBendShape(model, chain.tip(), BEND_LENGTH))
            {
                return false;
            }

            for (String bone : chain.chainRootToEffector())
            {
                if (!used.add(bone))
                {
                    return false;
                }
            }

            any = true;
        }

        return any;
    }

    private static ModelForm createLimbs(IModel model)
    {
        ModelForm rig = new ModelForm();

        if (!(model instanceof Model cubic))
        {
            return rig;
        }

        for (ModelGroup limb : cubic.getOrderedGroups())
        {
            String end = IKBones.getEnd(limb.id);
            String controller = IKBones.getController(limb.id);
            String pole = IKBones.getPole(limb.id);

            if (!hasBone(model, controller) || !ModelIKRuntime.isBendShape(model, end, BEND_LENGTH) || ModelIKRuntime.isCarried(model, end, BEND_LENGTH, controller))
            {
                continue;
            }

            FormBone bone = rig.bones.getOrCreate(end);

            bone.ikTarget.set(controller);
            bone.ikPoleTarget.set(hasBone(model, pole) ? pole : "");
            bone.ikChainLength.set(BEND_LENGTH);
            bone.ikBend.set(true);
            edit(bone, true);
        }

        return rig;
    }

    public static boolean isOn(ModelForm form, MapType rig)
    {
        MapType chains = rig.getMap("chains");
        boolean any = RigLooks.hasEnabled(rig);

        if (!RigLooks.isOn(form, rig))
        {
            return false;
        }

        for (String tip : chains.keys())
        {
            if (!chains.getMap(tip).getBool("enabled", true))
            {
                continue;
            }

            FormBone bone = form.bones.getBone(tip);

            if (bone == null || !bone.hasChain() || !bone.ik.get().enabled)
            {
                return false;
            }

            any = true;
        }

        return any;
    }

    /** What the form already has for these bones stays as it is, only on. */
    public static void turnOn(ModelForm form, MapType rig)
    {
        MapType chains = rig.getMap("chains");
        MapType missing = new MapType();

        for (String tip : chains.keys())
        {
            FormBone bone = form.bones.getBone(tip);

            if (bone == null || !bone.hasChain())
            {
                missing.put(tip, chains.getMap(tip));
            }
            else if (chains.getMap(tip).getBool("enabled", true))
            {
                edit(bone, true);
            }
        }

        MapType root = new MapType();

        root.put("chains", missing);
        BoneIKIO.read(root, form.bones, false);
        RigLooks.turnOn(form, rig);
        editDrivers(form, rig, (drivers) ->
        {
            for (BoneDriver driver : drivers.wanted())
            {
                if (!drivers.current().contains(driver))
                {
                    drivers.current().add(driver);
                }
            }
        });
    }

    public static void turnOff(ModelForm form, MapType rig)
    {
        for (String tip : rig.getMap("chains").keys())
        {
            FormBone bone = form.bones.getBone(tip);

            if (bone != null && bone.hasChain())
            {
                edit(bone, false);
            }
        }

        RigLooks.turnOff(form, rig);
        editDrivers(form, rig, (drivers) -> drivers.current().removeAll(drivers.wanted()));
    }

    private record Drivers(List<BoneDriver> current, List<BoneDriver> wanted)
    {}

    private static void editDrivers(ModelForm form, MapType rig, Consumer<Drivers> edit)
    {
        ModelForm wanted = new ModelForm();

        BoneIKIO.read(rig, wanted.bones, false);

        for (FormBone bone : getBones(wanted))
        {
            FormBone own = form.bones.getBone(bone.getId());

            if (bone.drivers.get().isEmpty())
            {
                continue;
            }

            List<BoneDriver> drivers = new ArrayList<>(own == null ? List.of() : own.drivers.get());

            edit.accept(new Drivers(drivers, bone.drivers.get()));

            if (own != null || !drivers.isEmpty())
            {
                form.bones.getOrCreate(bone.getId()).drivers.set(List.copyOf(drivers));
            }
        }
    }

    private static void edit(FormBone bone, boolean enabled)
    {
        if (bone.ik.get().enabled != enabled)
        {
            IKControl control = bone.ik.get().copy();

            control.enabled = enabled;
            bone.ik.set(control);
        }
    }

    private static List<FormBone> getBones(ModelForm form)
    {
        return form.bones.getAll().stream().filter(FormBone.class::isInstance).map(FormBone.class::cast).toList();
    }

    private static boolean hasBone(IModel model, String bone)
    {
        return model.getAllGroupKeys().contains(bone);
    }

    /**
     * The bone that carries all the chains but none of the bones they go after, so the feet stay when it moves.
     *
     * @return {@code null} when no leg has a chain, or when there is no such bone
     */
    static String findHips(IModel model, List<ModelIKCache.CompiledChain> chains)
    {
        List<String> shared = null;
        boolean leg = false;

        for (ModelIKCache.CompiledChain chain : chains)
        {
            List<String> above = new ArrayList<>(ModelIKRuntime.chainBones(model, chain.chainRootToEffector().get(0), 0));

            above.remove(chain.chainRootToEffector().get(0));
            leg |= ControlNames.isLeg(chain.target()) || ControlNames.isLeg(chain.tip());

            if (shared == null)
            {
                shared = above;
            }
            else
            {
                shared.retainAll(above);
            }
        }

        if (!leg || shared.isEmpty())
        {
            return null;
        }

        String hips = shared.get(shared.size() - 1);

        for (ModelIKCache.CompiledChain chain : chains)
        {
            if (ModelIKCache.isCarried(model, List.of(hips), chain.target()))
            {
                return null;
            }
        }

        return hips;
    }
}
