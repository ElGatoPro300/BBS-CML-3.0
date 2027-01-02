import mchorse.bbs_mod.cubic.IModel;

import mchorse.bbs_mod.modifiers.CompatibleLimits;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.cubic.constraints.BoneConstraints;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.bbs2.Bbs2SolverMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsConstraintMerger;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.modifiers.LimitRotationMigration;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** The rotation limits of the films of 3.0 as Limit Rotation: the bones end turned as they did, with their own limits, with a track and with both. */
public final class LimitMigrationCheck
{
    private static final List<String> BONES = List.of("body", "left", "right", "tail");

    private static Model createModel()
    {
        Model model = new Model(new MolangParser());

        for (int i = 0; i < BONES.size(); i++)
        {
            ModelGroup group = new ModelGroup(BONES.get(i));

            group.initial.pivot.set(i * 3F, 4F + i, 0F);
            group.initial.translate.set(group.initial.pivot);
            group.initial.rotate.set(i * 5F, 0F, i * -10F);

            if (i == 0)
            {
                model.topGroups.add(group);
            }
            else
            {
                model.topGroups.get(0).children.add(group);
            }
        }

        model.initialize();

        return model;
    }

    private static void pose(Model model, int seed)
    {
        Random random = new Random(seed);

        model.resetPose();

        for (String bone : BONES)
        {
            model.getGroup(bone).current.rotate.add(random.nextFloat(-150F, 150F), random.nextFloat(-80F, 80F), random.nextFloat(-150F, 150F));
        }
    }

    private static BoneConstraint limit(Random random, boolean x, boolean y, boolean z)
    {
        BoneConstraint limit = new BoneConstraint();

        limit.limitX = x;
        limit.limitY = y;
        limit.limitZ = z;
        limit.minX = random.nextInt(-90, 20);
        limit.minY = random.nextInt(-90, 20);
        limit.minZ = random.nextInt(-90, 20);
        limit.maxX = random.nextInt(-10, 90);
        limit.maxY = random.nextInt(-10, 90);
        limit.maxZ = random.nextInt(-10, 90);

        return limit;
    }

    /** What 3.0 did at the end of the pose of a model. */
    private static void applyOld(IModel model, Map<String, BoneConstraint> limits)
    {
        for (Map.Entry<String, BoneConstraint> entry : limits.entrySet())
        {
            BoneConstraint limit = entry.getValue();
            RigBone bone = model.getBone(entry.getKey());

            if (limit.isActive())
            {
                Vector3f angles = bone.toCompatibleEuler(new Vector3f());
                float unit = bone.fromDegrees();

                angles.x = limit.limitX ? clamp(angles.x, limit.minX * unit, limit.maxX * unit) : angles.x;
                angles.y = limit.limitY ? clamp(angles.y, limit.minY * unit, limit.maxY * unit) : angles.y;
                angles.z = limit.limitZ ? clamp(angles.z, limit.minZ * unit, limit.maxZ * unit) : angles.z;
                bone.setOrient(bone.orientFromEuler(angles));
            }
        }
    }

    private static float clamp(float value, float a, float b)
    {
        return Math.max(Math.min(a, b), Math.min(Math.max(a, b), value));
    }

    private static void applyNew(IModel model, ModelForm form, ModifierKeyframeMaps maps, float tick)
    {
        form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, maps, tick, null);
        BoneConstraintApplier.apply(model, LimbConstraints.of(form, 0F).bones(), null, "", new ConstraintTargets());
    }

    private static void same(ModelForm form, Map<String, BoneConstraint> old, ModifierKeyframeMaps maps, float tick, String name)
    {
        for (int seed = 0; seed < 3; seed++)
        {
            Model expected = createModel();
            Model model = createModel();

            pose(expected, seed);
            pose(model, seed);
            applyOld(expected, old);
            applyNew(model, form, maps, tick);

            for (String bone : BONES)
            {
                Quaternionf a = expected.getGroup(bone).evaluatedRotation();
                Quaternionf b = model.getGroup(bone).evaluatedRotation();

                expect(Math.abs(a.dot(b)) > 0.99999F, name + ": " + bone + " at " + tick + " " + a + " " + b);
            }
        }
    }

    private static ModelForm createForm(Map<String, BoneConstraint> own)
    {
        ModelForm form = new ModelForm();

        own.forEach((bone, limit) -> form.bones.getOrCreate(bone).constraints.set(limit.copy()));

        return form;
    }

    private static List<LimitRotationModifier> limits(Form form)
    {
        List<LimitRotationModifier> limits = new ArrayList<>();

        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            limits.add((LimitRotationModifier) modifier);
        }

        return limits;
    }

    private static List<String> ids(Form form)
    {
        return limits(form).stream().map((limit) -> limit.instanceId.get()).toList();
    }

    private static void checkOwn()
    {
        ModelForm free = new ModelForm();

        LimitRotationMigration.migrateForm(free);
        expect(free.modifiers.size() == 0 && free.modifierFolders.get().isEmpty(), "a form without limits is not touched");

        Random random = new Random(1);
        BoneConstraint shared = limit(random, true, false, true);
        Map<String, BoneConstraint> own = Map.of("left", shared, "right", shared, "tail", limit(random, false, true, false), "body", limit(random, false, false, false));
        ModelForm form = createForm(own);
        BaseType data = form.bones.toData();

        LimitRotationMigration.migrateForm(form);
        expect(form.modifiers.size() == 2 && form.modifierFolders.find(LimitRotationMigration.FOLDER) != null, "one for each group of bones, in a folder: " + form.modifiers.size());
        expect(limits(form).stream().anyMatch((limit) -> limit.targetFilter.targets.get().equals(Set.of(LimbTarget.boneId("left"), LimbTarget.boneId("right")))), "the bones with the same limits share one");
        expect(form.bones.getAll().stream().allMatch((bone) -> ((FormBone) bone).constraints.getOriginalValue().isDefault()), "the old ones are gone");
        same(form, own, new ModifierKeyframeMaps("maps"), 0F, "own limits");

        List<String> ids = ids(form);

        LimitRotationMigration.migrateForm(form);
        expect(ids(form).equals(ids), "nothing is left to migrate");
        form.bones.fromData(data);
        LimitRotationMigration.migrateForm(form);
        expect(ids(form).equals(ids), "the same data twice adds nothing");

        Modifier saved = ModifierRegistry.INSTANCE.fromData(ModifierRegistry.INSTANCE.toData(limits(form).get(0)).asMap());

        expect(saved instanceof LimitRotationModifier && saved.toData().equals(limits(form).get(0).toData()), "it is saved and loaded");
    }

    private static KeyframeChannel<BoneConstraints> createTrack(Random random, IInterp interp, float first)
    {
        KeyframeChannel<BoneConstraints> track = new KeyframeChannel<>(LimitRotationMigration.TRACK, KeyframeFactories.BONE_CONSTRAINTS);

        for (int i = 0; i < 6; i++)
        {
            BoneConstraints value = new BoneConstraints();
            BoneConstraint shared = limit(random, random.nextBoolean(), true, false);

            value.controls.put("left", shared);
            value.controls.put("right", shared.copy());

            /* One that some keyframes say nothing of */
            if (i > 2)
            {
                value.controls.put("tail", limit(random, true, random.nextBoolean(), true));
            }

            track.insert(first + i * 10F + i % 2 * 3F, value);
            track.get(i).getInterpolation().setInterp(interp);
        }

        return track;
    }

    private static KeyframeChannel<BoneConstraints> copy(KeyframeChannel<BoneConstraints> track)
    {
        KeyframeChannel<BoneConstraints> copy = new KeyframeChannel<>(track.getId(), KeyframeFactories.BONE_CONSTRAINTS);

        copy.fromData(track.toData());

        return copy;
    }

    private static FormProperties properties(String path, KeyframeChannel<BoneConstraints> track)
    {
        FormProperties properties = new FormProperties("properties");

        properties.registerChannel(path, KeyframeFactories.BONE_CONSTRAINTS).fromData(track.toData());

        return properties;
    }

    /**
     * What the bones had in 3.0 at a tick: what the track says, or else their own limits. On the way from a keyframe that said nothing of a bone to one that does, the
     * bone had its own limits for a moment, as long as the numbers were still the ones of nothing, and then none: here it has none from the start.
     */
    private static Map<String, BoneConstraint> seen(KeyframeChannel<BoneConstraints> track, Map<String, BoneConstraint> own, float tick)
    {
        Map<String, BoneConstraint> limits = new LinkedHashMap<>(own);

        KeyframeSegment<BoneConstraints> segment = track.findSegment(tick);

        if (!segment.isSame())
        {
            for (float part : new float[] {0.25F, 0.5F, 0.75F, 0.99F})
            {
                float probe = segment.a.getTick() + (segment.b.getTick() - segment.a.getTick()) * part;

                said(track.interpolate(probe)).keySet().forEach((bone) -> limits.put(bone, new BoneConstraint()));
            }
        }

        limits.putAll(said(track.interpolate(tick)));

        return limits;
    }

    /** Without what is nothing but for the noise of an easing. */
    private static Map<String, BoneConstraint> said(BoneConstraints value)
    {
        Map<String, BoneConstraint> said = new LinkedHashMap<>(value.controls);

        said.values().removeIf((limit) -> !limit.isActive()
            && Math.abs(limit.minX + 180F) + Math.abs(limit.minY + 180F) + Math.abs(limit.minZ + 180F) + Math.abs(limit.maxX - 180F) + Math.abs(limit.maxY - 180F) + Math.abs(limit.maxZ - 180F) < 0.01F);

        return said;
    }

    private static void checkTracks()
    {
        int cases = 0;

        for (IInterp interp : Interpolations.MAP.values())
        {
            /* Numbers have weights and ends of their own with it, so the curve between two keyframes is a little different */
            if (interp == Interpolations.NURBS)
            {
                continue;
            }

            for (float first : new float[] {0F, 7F})
            {
                Random random = new Random(cases);
                Map<String, BoneConstraint> own = cases % 3 == 0 ? Map.of() : Map.of("tail", limit(random, true, true, false), "body", limit(random, false, true, true));

                /* All the own limits are the same ones, so the track has to part them */
                if (cases % 3 == 2)
                {
                    own = Map.of("tail", own.get("tail"), "body", own.get("tail"), "left", own.get("tail"));
                }

                KeyframeChannel<BoneConstraints> track = createTrack(random, interp, first);
                ModelForm form = createForm(own);
                FormProperties properties = properties(LimitRotationMigration.TRACK, track);
                ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");

                LimitRotationMigration.migrateForm(form);
                LimitRotationMigration.migrateTracks(form, properties, maps);
                expect(properties.properties.isEmpty() && properties.getAll().isEmpty(), "the old track is gone");

                for (float tick = 0F; tick < 80F; tick += 0.5F)
                {
                    float at = tick + 0.25F;

                    same(form, seen(copy(track), own, at), maps, at, interp.getKey() + " from " + first);
                }

                cases += 1;
            }
        }

        expect(cases > 20, "every easing");
    }

    /** One keyframe, and one that frees a bone that has limits of its own. */
    private static void checkSingle()
    {
        Random random = new Random(5);
        KeyframeChannel<BoneConstraints> track = new KeyframeChannel<>(LimitRotationMigration.TRACK, KeyframeFactories.BONE_CONSTRAINTS);
        BoneConstraints value = new BoneConstraints();
        Map<String, BoneConstraint> own = Map.of("left", limit(random, true, true, true), "tail", limit(random, true, false, false));

        value.controls.put("left", limit(random, false, false, false));
        value.controls.put("right", limit(random, false, true, false));
        track.insert(12F, value);

        ModelForm form = createForm(own);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");

        LimitRotationMigration.migrateForm(form);
        LimitRotationMigration.migrateTracks(form, properties("constraints", track), maps);

        for (float tick : new float[] {0F, 12F, 30F})
        {
            same(form, seen(copy(track), own, tick), maps, tick, "a single keyframe");
        }

        same(form, own, new ModifierKeyframeMaps("maps"), 5F, "where nothing is keyed, its own limits");
    }

    /** Two body parts that are the same, each with a state, in a replay that keys both: nobody reads the keys of another. */
    private static void checkTwins()
    {
        Random random = new Random(9);
        BoneConstraint shared = limit(random, true, true, false);
        Map<String, BoneConstraint> own = Map.of("tail", shared, "body", shared);
        ModelForm root = new ModelForm();
        KeyframeChannel<BoneConstraints> played = createTrack(random, Interpolations.LINEAR, 0F);
        List<ModelForm> twins = new ArrayList<>();

        for (int i = 0; i < 2; i++)
        {
            ModelForm twin = createForm(own);
            AnimationState state = twin.states.addState();

            state.properties.registerChannel(LimitRotationMigration.TRACK, KeyframeFactories.BONE_CONSTRAINTS).fromData(played.toData());
            LimitRotationMigration.migrateForm(twin);

            BodyPart part = new BodyPart(String.valueOf(i));

            part.setForm(twin);
            /* As the data of a form loads them, which keeps the ids */
            root.parts.add(part);
            root.parts.sync();
            twins.add(twin);
        }

        LimitRotationMigration.migrateForm(root);
        expect(ids(twins.get(0)).equals(ids(twins.get(1))), "they start with the same ids");

        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");
        List<KeyframeChannel<BoneConstraints>> tracks = List.of(createTrack(random, Interpolations.LINEAR, 0F), createTrack(random, Interpolations.LINEAR, 4F));
        FormProperties properties = properties("0/constraints", tracks.get(0));

        properties.registerChannel("1/constraints", KeyframeFactories.BONE_CONSTRAINTS).fromData(tracks.get(1).toData());
        properties.registerChannel("7/constraints", KeyframeFactories.BONE_CONSTRAINTS).fromData(tracks.get(1).toData());
        LimitRotationMigration.migrateTracks(root, properties, maps);
        expect(properties.properties.isEmpty() && root.modifiers.size() == 0, "the track of a form that is not there is dropped");

        for (int i = 0; i < 2; i++)
        {
            ModelForm twin = twins.get(i);

            for (float tick = 0.25F; tick < 70F; tick += 1F)
            {
                same(twin, seen(copy(tracks.get(i)), own, tick), maps, tick, "the track of the twin " + i);
                same(twin, seen(copy(played), own, tick), twin.states.getAllTyped().get(0).modifierKeyframes, tick, "the state of the twin " + i);
            }
        }
    }

    /** What the converters of other versions write, and the presets of the mod. */
    private static void checkSources() throws Exception
    {
        MapType old = DataToString.mapFromString("{constraints:{bones:{left:{enabled:1b,min:[-10.0f,-20.0f,-30.0f],max:[10.0f,20.0f,30.0f]}}}}");
        ModelForm form = new ModelForm();

        Bbs2SolverMigrator.migrate(old, new MigrationContext());
        form.bones.fromData(old.get("bones"));
        LimitRotationMigration.migrateForm(form);

        LimitRotationModifier limits = limits(form).get(0);

        expect(form.modifiers.size() == 1 && limits.limitY.get() && limits.minZ.get() == -30F && limits.maxX.get() == 10F, "the limits of BBS 2");

        Random random = new Random(3);
        Map<String, MapType> bones = new LinkedHashMap<>();
        Map<String, KeyframeChannel<BoneConstraint>> channels = new LinkedHashMap<>();

        for (String bone : List.of("left", "right"))
        {
            KeyframeChannel<BoneConstraint> channel = new KeyframeChannel<>(bone, KeyframeFactories.BONE_CONSTRAINT);

            channel.insert(0F, limit(random, true, true, true));
            channel.insert(20F, limit(random, true, true, true));
            channels.put(bone, channel);
            bones.put(bone, channel.toData().asMap());
        }

        FormProperties properties = new FormProperties("properties");
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");

        form = new ModelForm();
        properties.registerChannel("constraints", KeyframeFactories.BONE_CONSTRAINTS).fromData(FsConstraintMerger.merge(bones, null));
        LimitRotationMigration.migrateTracks(form, properties, maps);

        for (float tick : new float[] {0F, 7.5F, 20F, 40F})
        {
            Map<String, BoneConstraint> seen = new LinkedHashMap<>();

            channels.forEach((bone, channel) -> seen.put(bone, channel.interpolate(tick)));
            same(form, seen, maps, tick, "the tracks of BBS FS");
        }

        MapType presets = DataToString.mapFromString(Files.readString(Path.of("src/client/resources/assets/bbs/assets/models/player/steve/constraints_presets.json")));
        List<LimitRotationModifier> hinges = LimitRotationMigration.fromPreset(presets.getMap("hinges"));

        expect(hinges.size() == 1 && hinges.get(0).targetFilter.targets.get().size() == 4 && hinges.get(0).limitY.get() && hinges.get(0).maxY.get() == 0F, "the preset of the mod");
        expect(!hinges.get(0).instanceId.get().startsWith(LimitRotationMigration.LEGACY_ID), "one that is added by hand has an id of its own");
    }

    /** The limits that 3.0 finds in what was written for it, at a tick. */
    private static Map<String, BoneConstraint> playOld(ModelForm form, FormProperties properties, float tick)
    {
        Map<String, BoneConstraint> limits = new LinkedHashMap<>();

        for (BaseValue value : form.bones.getAll())
        {
            BoneConstraint own = ((FormBone) value).constraints.getOriginalValue();

            if (own.isActive())
            {
                limits.put(value.getId(), own.copy());
            }
        }

        if (properties.properties.get(LimitRotationMigration.TRACK) instanceof KeyframeChannel<?> track)
        {
            /* What is saved has nothing of the bones that say nothing */
            KeyframeChannel<BoneConstraints> saved = new KeyframeChannel<>("track", KeyframeFactories.BONE_CONSTRAINTS);

            saved.fromData(track.toData());
            saved.interpolate(tick).controls.forEach((bone, limit) ->
            {
                if (!limit.isDefault())
                {
                    limits.put(bone, limit.copy());
                }
            });
        }

        return limits;
    }

    /** What is written for 3.0 does there the same at every tick, and is nothing when it comes back. */
    private static int checkWritten(ModelForm form, ModifierKeyframeMaps maps, ModifierStack context, String name)
    {
        FormProperties properties = new FormProperties("properties");
        BaseType before = form.modifiers.toData();
        String keys = maps.toData().toString();

        CompatibleLimits.writeForm(form);
        CompatibleLimits.writeTracks(form, null, properties, maps, context, 100);

        KeyframeChannel<?> track = properties.properties.get(LimitRotationMigration.TRACK);
        int count = track == null ? 0 : track.getKeyframes().size();

        for (int tick = 0; tick <= 100; tick++)
        {
            Map<String, BoneConstraint> old = playOld(form, properties, tick);

            for (int seed = 0; seed < 3; seed++)
            {
                Model expected = createModel();
                Model model = createModel();

                pose(expected, seed);
                pose(model, seed);
                applyOld(model, old);
                form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, maps, tick, context);
                BoneConstraintApplier.apply(expected, LimbConstraints.of(form, 0F).bones(), null, "", new ConstraintTargets());

                for (String bone : BONES)
                {
                    expect(Math.abs(expected.getGroup(bone).evaluatedRotation().dot(model.getGroup(bone).evaluatedRotation())) > 0.99999F, name + " in 3.0: " + bone + " at " + tick);
                }
            }
        }

        FormProperties loaded = new FormProperties("properties");

        loaded.fromData(properties.toData());
        /* Limits that were given in 3.0 to a bone that had none */
        form.bones.getOrCreate("new").constraints.set(limit(new Random(2), true, false, false));
        form.modifierPlayback.clear();
        LimitRotationMigration.migrateForm(form);
        LimitRotationMigration.migrateTracks(form, loaded, maps);

        Modifier added = form.modifiers.getAllTyped().get(form.modifiers.size() - 1);

        expect(added.targetFilter.targets.get().equals(Set.of(LimbTarget.boneId("new"))), name + ": what was added in 3.0 comes back");
        form.modifiers.removeModifier(added);
        expect(form.modifiers.toData().equals(before) && maps.toData().toString().equals(keys), name + ": nothing is there twice");
        expect(loaded.getAll().isEmpty() && form.get(CompatibleLimits.MARK) == null, name + ": no marks are left");
        expect(form.bones.getAll().stream().allMatch((bone) -> ((FormBone) bone).constraints.getOriginalValue().isDefault()), name + ": no old limits are left");

        return count;
    }

    private static LimitRotationModifier createLimit(String bone, float min, float max)
    {
        LimitRotationModifier limits = new LimitRotationModifier();

        limits.limitX.set(true);
        limits.minX.set(min);
        limits.maxX.set(max);
        limits.targetFilter.targets.set(Set.of(LimbTarget.boneId(bone)));

        return limits;
    }

    private static void checkCompatible()
    {
        ModifierStack none = new ModifierStack("context_modifiers", ModifierStackKind.REPLAY);
        int cases = 0;

        for (IInterp interp : Interpolations.MAP.values())
        {
            Random random = new Random(cases);
            Map<String, BoneConstraint> own = cases % 2 == 0 ? Map.of() : Map.of("tail", limit(random, true, true, false), "body", limit(random, false, true, true));
            ModelForm form = createForm(own);
            ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");

            LimitRotationMigration.migrateForm(form);
            LimitRotationMigration.migrateTracks(form, properties(LimitRotationMigration.TRACK, createTrack(random, interp, 7F)), maps);

            int count = checkWritten(form, maps, none, interp.getKey());

            expect(count > 1 && (interp != Interpolations.LINEAR || count < 20), "the keyframes that are needed: " + count);
            cases += 1;
        }

        /* Two on the same bone, one of them in the film, and one that comes and goes with its influence */
        ModelForm form = new ModelForm();
        ModifierStack context = new ModifierStack("context_modifiers", ModifierStackKind.REPLAY);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");
        LimitRotationModifier first = createLimit("left", -40F, 30F);
        LimitRotationModifier off = createLimit("right", -5F, 5F);

        form.modifiers.addModifier(first);
        form.modifiers.addModifier(off);
        context.addModifier(createLimit("left", 50F, 20F));
        expect(checkWritten(form, maps, context, "two limits") == 1, "what the film does without keyframes needs one");
        expect(checkWritten(form, maps, none, "only its own") == 0, "a replay that changes nothing has no track");

        @SuppressWarnings("unchecked")
        KeyframeChannel<Boolean> enabled = (KeyframeChannel<Boolean>) maps.getOrCreate(ModifierKeyframePaths.path(off.instanceId.get(), "enabled"), KeyframeFactories.BOOLEAN);

        enabled.insert(10F, true);
        enabled.insert(20F, false);
        enabled.insert(35F, true);
        expect(checkWritten(form, maps, context, "on and off") <= 6, "a switch needs few keyframes");

        /* The states of a form have tracks of their own */
        ModelForm played = createForm(Map.of("tail", limit(new Random(4), true, true, false)));
        AnimationState state = played.states.addState();

        state.properties.registerChannel(LimitRotationMigration.TRACK, KeyframeFactories.BONE_CONSTRAINTS).fromData(createTrack(new Random(4), Interpolations.LINEAR, 0F).toData());
        LimitRotationMigration.migrateForm(played);

        BaseType before = played.modifiers.toData();

        CompatibleLimits.writeForm(played);
        expect(state.properties.properties.containsKey(LimitRotationMigration.TRACK), "the track of a state");
        LimitRotationMigration.migrateForm(played);
        expect(state.properties.getAll().isEmpty() && played.modifiers.toData().equals(before), "the track of a state comes back as it was");

        MapType film = DataToString.mapFromString("{replays:[{form:{parts:[{form:{modifiers:[{type:\"bbs:limit_rotation\"}]}}]}}]}");

        expect(CompatibleLimits.isNeeded(film) && !CompatibleLimits.isNeeded(DataToString.mapFromString("{replays:[{form:{modifiers:[{type:\"bbs:look_at\"}]}}]}")), "the films with limits");
    }

    /** Half of a limit is half of the way to it. */
    private static void checkInfluence()
    {
        ModelForm form = new ModelForm();
        LimitRotationModifier limits = new LimitRotationModifier();

        limits.limitX.set(true);
        limits.minX.set(0F);
        limits.maxX.set(20F);
        limits.envelope.set(0.5F);
        limits.targetFilter.targets.set(Set.of(LimbTarget.boneId("body")));
        form.modifiers.addModifier(limits);

        Model model = createModel();

        model.resetPose();
        model.getGroup("body").current.rotate.set(80F, 0F, 0F);
        applyNew(model, form, new ModifierKeyframeMaps("maps"), 0F);

        Quaternionf expected = new Quaternionf().rotationX((float) Math.toRadians(50F));

        expect(Math.abs(model.getGroup("body").evaluatedRotation().dot(expected)) > 0.99999F, "half of the influence");
        expect(!LimbConstraints.hasAny(form), "it needs nothing from the scene");
    }

    private static void expect(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "limit-migration-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        KeyframeFactories.setup();
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        checkOwn();
        checkTracks();
        checkSingle();
        checkTwins();
        checkSources();
        checkInfluence();
        checkCompatible();
        System.out.println("The rotation limits turn the bones as they did.");
    }
}
