package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.forms.utils.ValueBones;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.List;

/**
 * The IK exchange format: {"chains": {tip: {...}}, "bones": {bone: {...}}, "drivers": {bone: [...]}, "controllers": {bone: {...}}}.
 */
public final class BoneIKIO
{
    private static final boolean DEFAULT_ENABLED = true;
    private static final boolean DEFAULT_POLE = true;

    private BoneIKIO()
    {
    }

    public static void read(MapType root, ValueBones bones, boolean reset)
    {
        if (reset)
        {
            for (BaseValue value : bones.getAll())
            {
                if (!(value instanceof FormBone bone))
                {
                    continue;
                }

                if (!bone.drivers.get().isEmpty())
                {
                    bone.drivers.set(List.of());
                }

                bone.boneController.set(false);
                bone.boneControllerColor.set(FormBone.NO_COLOR);

                if (bone.hasChain() || !bone.ik.get().isDefault())
                {
                    clearChain(bone);
                }

                if (!bone.joint.get().isFree())
                {
                    bone.joint.set(new JointDoF());
                }
            }
        }

        if (root == null || root.isEmpty())
        {
            return;
        }

        boolean wrapped = root.has("chains", BaseType.TYPE_MAP);
        MapType chainsMap = wrapped ? root.getMap("chains") : root;
        boolean defaultClassic = !wrapped;

        for (String tip : chainsMap.keys())
        {
            if (tip.isEmpty() || !chainsMap.has(tip, BaseType.TYPE_MAP))
            {
                continue;
            }

            MapType entry = chainsMap.getMap(tip);

            /* BBS 2 has the controllers among the chains */
            if (!wrapped && entry.getBool("controller"))
            {
                setController(bones.getOrCreate(tip), entry);
            }

            String target = entry.getString("target");

            if (target.isEmpty())
            {
                continue;
            }

            FormBone bone = bones.getOrCreate(tip);

            bone.ikTarget.set(target);
            bone.ikPoleTarget.set(entry.getString("pole_target"));
            bone.ikChainLength.set(Math.max(0, entry.getInt("chain_length", 0)));
            bone.ikTipRotation.set(entry.getBool("tip_rotation", false));
            bone.ikStretch.set(entry.getBool("stretch", false));
            /* The name of BBS 2 */
            bone.ikSquash.set(entry.getBool("squash", !wrapped && entry.getBool("depenetrate")));
            bone.ikClassic.set(entry.getBool("classic", defaultClassic));
            bone.ikBend.set(entry.getBool("bend", false));
            bone.ikMode.set(IKMode.of(entry.getString("mode")).id);
            bone.ikLook.set(LookSettings.fromData(entry.getMap("look")));
            bone.ikPoints.fromData(entry.getList("points"));
            bone.ikTargetColor.set(entry.getInt("color", FormBone.NO_COLOR));

            IKControl control = new IKControl();

            control.enabled = entry.getBool("enabled", DEFAULT_ENABLED);
            control.pole = entry.getBool("pole", DEFAULT_POLE);
            control.poleAngle = (float) entry.getDouble("pole_angle", IKControl.DEFAULT_POLE_ANGLE);
            control.softness = clamp01((float) entry.getDouble("softness", IKControl.DEFAULT_SOFTNESS));
            control.weight = clamp01((float) entry.getDouble("weight", IKControl.DEFAULT_WEIGHT));

            bone.ik.set(control);
        }

        MapType drivers = root.getMap("drivers");

        for (String name : drivers.keys())
        {
            if (wrapped && !name.isEmpty())
            {
                bones.getOrCreate(name).drivers.fromData(drivers.getList(name));
            }
        }

        MapType controllers = root.getMap("controllers");

        for (String name : controllers.keys())
        {
            if (wrapped && !name.isEmpty())
            {
                setController(bones.getOrCreate(name), controllers.getMap(name));
            }
        }

        if (root.has("bones", BaseType.TYPE_MAP))
        {
            MapType bonesMap = root.getMap("bones");

            for (String name : bonesMap.keys())
            {
                if (name.isEmpty() || !bonesMap.has(name, BaseType.TYPE_MAP))
                {
                    continue;
                }

                JointDoF joint = new JointDoF();

                joint.fromData(bonesMap.getMap(name));

                if (!joint.isFree())
                {
                    bones.getOrCreate(name).joint.set(joint);
                }
            }
        }
    }

    public static MapType write(ValueBones bones)
    {
        MapType root = new MapType();
        MapType chains = new MapType();
        MapType joints = new MapType();
        MapType drivers = new MapType();
        MapType controllers = new MapType();

        for (BaseValue value : bones.getAll())
        {
            if (!(value instanceof FormBone bone) || bone.getId().isEmpty())
            {
                continue;
            }

            if (bone.hasChain())
            {
                MapType entry = new MapType();
                IKControl control = bone.ik.get();

                entry.putString("target", bone.ikTarget.get());
                entry.putBool("enabled", control.enabled);

                if (bone.ikChainLength.get() != 0)
                {
                    entry.putInt("chain_length", bone.ikChainLength.get());
                }

                if (control.pole != DEFAULT_POLE)
                {
                    entry.putBool("pole", control.pole);
                }

                if (!bone.ikPoleTarget.get().isEmpty())
                {
                    entry.putString("pole_target", bone.ikPoleTarget.get());
                }

                if (control.poleAngle != IKControl.DEFAULT_POLE_ANGLE)
                {
                    entry.putDouble("pole_angle", control.poleAngle);
                }

                if (control.softness != IKControl.DEFAULT_SOFTNESS)
                {
                    entry.putDouble("softness", control.softness);
                }

                if (control.weight != IKControl.DEFAULT_WEIGHT)
                {
                    entry.putDouble("weight", control.weight);
                }

                if (bone.ikTipRotation.get())
                {
                    entry.putBool("tip_rotation", true);
                }

                if (bone.ikStretch.get())
                {
                    entry.putBool("stretch", true);
                }

                if (bone.ikSquash.get())
                {
                    entry.putBool("squash", true);
                }

                if (bone.ikClassic.get())
                {
                    entry.putBool("classic", true);
                }

                if (bone.ikBend.get())
                {
                    entry.putBool("bend", true);
                }

                if (bone.getMode() != IKMode.CHAIN)
                {
                    entry.putString("mode", bone.ikMode.get());
                }

                if (bone.getMode() == IKMode.LOOK)
                {
                    entry.put("look", bone.ikLook.toData());
                }

                if (!bone.ikPoints.get().isEmpty())
                {
                    entry.put("points", bone.ikPoints.toData());
                }

                putColor(entry, bone.ikTargetColor.get());
                chains.put(bone.getId(), entry);
            }

            if (bone.boneController.get())
            {
                MapType entry = new MapType();

                putColor(entry, bone.boneControllerColor.get());
                controllers.put(bone.getId(), entry);
            }

            if (!bone.drivers.get().isEmpty())
            {
                drivers.put(bone.getId(), bone.drivers.toData());
            }

            JointDoF joint = bone.joint.get();

            if (!joint.isFree())
            {
                MapType map = new MapType();

                joint.toData(map);
                joints.put(bone.getId(), map);
            }
        }

        if (chains.isEmpty() && joints.isEmpty() && drivers.isEmpty() && controllers.isEmpty())
        {
            return root;
        }

        root.put("chains", chains);

        if (!joints.isEmpty())
        {
            root.put("bones", joints);
        }

        if (!drivers.isEmpty())
        {
            root.put("drivers", drivers);
        }

        if (!controllers.isEmpty())
        {
            root.put("controllers", controllers);
        }

        return root;
    }

    private static void setController(FormBone bone, MapType entry)
    {
        bone.boneController.set(true);
        bone.boneControllerColor.set(entry.getInt("color", FormBone.NO_COLOR));
    }

    private static void putColor(MapType entry, int color)
    {
        if (color != FormBone.NO_COLOR)
        {
            entry.putInt("color", color);
        }
    }

    public static void clearChain(FormBone bone)
    {
        bone.ikTarget.set("");
        bone.ikPoleTarget.set("");
        bone.ikChainLength.set(0);
        bone.ikTipRotation.set(false);
        bone.ikStretch.set(false);
        bone.ikSquash.set(false);
        bone.ikClassic.set(false);
        bone.ikBend.set(false);
        bone.ikMode.set(IKMode.CHAIN.id);
        bone.ikLook.set(LookSettings.DEFAULT);
        bone.ikPoints.set(List.of());
        bone.ikTargetColor.set(FormBone.NO_COLOR);
        bone.ik.set(new IKControl());
    }

    private static float clamp01(float value)
    {
        return value < 0F ? 0F : Math.min(value, 1F);
    }
}
