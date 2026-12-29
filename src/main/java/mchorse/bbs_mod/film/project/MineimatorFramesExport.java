package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorEasing;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFramesWriter;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorUnsolver;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.modifiers.overlay.OverlayMath;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Keyframes of a model of a replay as a file that Mine-imator can load: the other way of {@link MineimatorFramesFile}. */
public final class MineimatorFramesExport
{
    /** What the file does not have of what the model does. */
    public enum Loss
    {
        /** Bones that no part of the model of Mine-imator is. */
        BONES,
        /** Scales that turn a part into another shape. */
        SKEWED,
        /** Limbs that are lighter than what they hang from, or that are seen without it. */
        LOOKS,
        TEXTURES,
        /** Reaching for something, physics, constraints and modifiers, which move the bones after their keyframes. */
        SOLVED
    }

    private final Replay replay;
    /** The whole form of the replay, which is put at each tick, and the model of it that is saved. */
    private final Form root;
    private final ModelForm form;
    private final MineimatorUnsolver unsolver;
    private final MineimatorFramesWriter writer;
    private final Map<Float, Map<String, PoseTransform>> poses = new HashMap<>();
    private final Map<String, TreeMap<Float, MineimatorEasing>> moments = new HashMap<>();
    private final Set<Loss> losses = EnumSet.noneOf(Loss.class);

    /**
     * @param form a model of the replay
     * @param model the file of the model, or {@code null} for a person
     * @param slim whether the person has thin arms
     */
    public MineimatorFramesExport(Replay replay, ModelForm form, Path model, boolean slim) throws IOException
    {
        MineimatorSkeleton.Stand stand = model == null ? MineimatorHumans.createStand() : null;
        MineimatorRig rig = model == null ? MineimatorHumans.createRig(slim) : MineimatorRig.read(Files.readString(model));

        this.replay = replay;
        this.root = FormUtils.copy(replay.form.get());
        this.form = (ModelForm) FormUtils.getForm(this.root, FormUtils.getPath(form));
        this.unsolver = new MineimatorUnsolver(rig, stand);
        this.writer = new MineimatorFramesWriter(rig, this.unsolver, this::getPose);

        if (!form.ik.get().isEmpty() || !form.physics.get().isEmpty() || !form.constraints.get().isEmpty() || form.modifiers.size() > 0)
        {
            this.losses.add(Loss.SOLVED);
        }
    }

    /** Adds a keyframe of a bone. */
    public void add(String bone, Keyframe<?> keyframe)
    {
        String part = this.unsolver.getPart(bone);

        if (part == null)
        {
            this.losses.add(Loss.BONES);
        }
        else
        {
            this.moments.computeIfAbsent(part, (key) -> new TreeMap<>()).putIfAbsent(keyframe.getTick(), MineimatorEasing.of(keyframe));
        }
    }

    /** Adds a keyframe of a whole pose: one for each of its bones. */
    public void add(Pose pose, Keyframe<?> keyframe)
    {
        pose.transforms.keySet().forEach((bone) -> this.add(bone, keyframe));
    }

    public boolean isEmpty()
    {
        return this.moments.isEmpty();
    }

    /** @return what the file does not have */
    public Set<Loss> write(Path file) throws IOException
    {
        this.moments.keySet().forEach(this.unsolver::include);
        this.moments.forEach(this.writer::add);

        if (!this.unsolver.isStraight())
        {
            this.losses.add(Loss.SKEWED);
        }

        if (!this.unsolver.isPainted())
        {
            this.losses.add(Loss.LOOKS);
        }

        Files.writeString(file, this.writer.write());

        return this.losses;
    }

    /** The pose at a tick, with all its layers. */
    private Map<String, PoseTransform> getPose(float tick)
    {
        return this.poses.computeIfAbsent(tick, (key) ->
        {
            this.replay.properties.applyProperties(this.root, tick);

            Pose pose = this.form.pose.get().copy();

            OverlayMath.addPose(pose, this.form.poseOverlay.get());

            for (ValuePose overlay : this.form.additionalOverlays)
            {
                OverlayMath.addPose(pose, overlay.get());
            }

            if (pose.transforms.values().stream().anyMatch((transform) -> transform.texture != null))
            {
                this.losses.add(Loss.TEXTURES);
            }

            return pose.transforms;
        });
    }
}
