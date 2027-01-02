package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The parts of a model of a project as bones of a model of this mod. A part is placed from what the project says of it, and a
 * bone from where it was at rest in the whole model, so every bone is solved again from where its part is.
 */
public final class MineimatorSkeleton
{
    /** A model of this mod is drawn turned half a turn around the height. */
    private static final Matrix4d TURN = new Matrix4d().rotationY(Math.PI);

    /**
     * Another model that stands for the one of the project.
     *
     * @param names the bone of each part
     * @param pivots where the pivots of its bones are, in pixels
     * @param drawn the bone that has the geometry of another one, for the ones that have none
     * @param still the bones that no part is and that the animations of the game move
     * @param scale how much bigger it has to be drawn
     */
    public record Stand(Map<String, String> names, Map<String, Vector3d> pivots, Map<String, String> drawn, List<String> still, double scale)
    {}

    /** A part with its bone. */
    public static final class Bone
    {
        public final String name;
        /** The timeline that moves it, or {@code null} when the project has none and it is not drawn. */
        public final MineimatorNode node;

        final MineimatorRig.Part part;
        final Bone parent;
        /** Where the part is at rest in the model, in the axes of the file. */
        final Matrix4d rest;
        final Matrix4d restInverse;
        /** The turn to the axes the bone is scaled along: the ones of the part, but for a bone of another model. */
        final Matrix4d axes;
        /** The joint of the part in the bone model. */
        final Vector3d place;
        /** How far that is from the pivot of the bone. */
        final Vector3d pivot;
        /** Where the posed bone takes the model, at the frame. */
        final Matrix4d pose = new Matrix4d();
        /** From the world to what its pose is measured from, at the frame. */
        final Matrix4d space = new Matrix4d();
        final MineimatorRecording recording;

        private Bone(String name, MineimatorNode node, MineimatorRig.Part part, Bone parent, Vector3d pivot)
        {
            this.name = name;
            this.node = node;
            this.part = part;
            this.parent = parent;
            this.rest = MineimatorPlacement.toFile(MineimatorNode.createRest(part));

            if (parent != null)
            {
                this.rest.mulLocal(parent.rest);
            }

            this.restInverse = this.rest.invert(new Matrix4d());
            this.axes = pivot == null ? MineimatorMath.removePosition(new Matrix4d(TURN).mul(this.rest)) : new Matrix4d();
            this.place = TURN.transformPosition(this.rest.getTranslation(new Vector3d()));
            this.pivot = pivot == null ? new Vector3d() : new Vector3d(this.place).sub(pivot);
            this.recording = new MineimatorRecording(node, MineimatorRecording.BONE);
        }

        public MineimatorRecording getRecording()
        {
            return this.recording;
        }

        /** What the pose has to move the pivot of the bone, in pixels. */
        public Vector3d getPivot()
        {
            return new Vector3d(this.pivot);
        }

        /** An empty recording of the same kind. */
        public MineimatorRecording createRecording()
        {
            return new MineimatorRecording(this.node, MineimatorRecording.BONE);
        }

        public Matrix4d getSpace()
        {
            return new Matrix4d(this.space);
        }

        /** Whether it is another bone or hangs from it. */
        public boolean isHeldBy(Bone other)
        {
            for (Bone bone = this; bone != null; bone = bone.parent)
            {
                if (bone == other)
                {
                    return true;
                }
            }

            return false;
        }

        /**
         * Where the bone is in the world, in blocks, with its turn from how it is at rest.
         *
         * @param drawn where its part is, in the axes of the file and in units
         */
        public Matrix4d getWorld(Matrix4d drawn)
        {
            return MineimatorPlacement.toBlocks(new Matrix4d(drawn).mul(MineimatorMath.removePosition(this.rest).transpose()));
        }

        /**
         * What the pose has to be for the bone to be somewhere.
         *
         * @param world as {@link #getWorld} says it, at the frame
         * @param value what was recorded at the frame, for all that is not its place, its turn and its scale
         * @param previous the same a frame before, or {@code null}
         */
        public double[] createPose(Matrix4d world, double[] value, double[] previous)
        {
            double[] pose = value.clone();
            Matrix4d drawn = MineimatorPlacement.toUnits(world).mul(MineimatorMath.removePosition(this.rest));

            this.write(new Matrix4d(this.space).mul(drawn).mul(this.restInverse).mul(TURN), pose, previous);

            return pose;
        }

        /** The other way around: where the bone is with a pose. */
        public Matrix4d getWorld(double[] pose, Matrix4d space)
        {
            Matrix4d local = new Matrix4d().rotateZYX(pose[5], pose[4], pose[3]).mul(this.axes).scale(pose[6], pose[7], pose[8]).mul(this.axes.transpose(new Matrix4d()));
            Vector3d joint = new Vector3d(this.place).add(-pose[0], pose[1], pose[2]);

            local.setTranslation(joint.sub(local.transformDirection(new Vector3d(this.place))));

            return this.getWorld(space.invert(new Matrix4d()).mul(local).mul(TURN).mul(this.rest));
        }

        /** @return whether the pose says it all */
        private boolean write(Matrix4d matrix, double[] value, double[] previous)
        {
            boolean straight = MineimatorPlacement.write(matrix, this.axes, value, previous);
            Vector3d moved = matrix.transformPosition(new Vector3d(this.place)).sub(this.place);

            /* The poses of this mod count X the other way */
            value[0] = -moved.x;
            value[1] = moved.y;
            value[2] = moved.z;

            return straight;
        }

        /** From the world to what hangs from the bone, in the axes of the file and in units. */
        public Matrix4d createHold()
        {
            Matrix4d turn = MineimatorMath.removePosition(this.rest);

            return this.node.getBentFileMatrix().mul(turn.transpose());
        }
    }

    private final MineimatorNode owner;
    private final Map<String, Bone> bones = new LinkedHashMap<>();
    /** The textures the parts change to, whose places are what the recordings save. */
    private final List<String> textures = new ArrayList<>(List.of(""));
    private final Stand stand;
    private final Bone single;
    private boolean straight = true;

    /**
     * @param owner the whole model, or a part that is an object of its own
     * @param parts the timelines of the parts that are drawn
     * @param stand the model that is used instead, or {@code null} when it is the one of the project
     */
    public MineimatorSkeleton(MineimatorNode owner, MineimatorRig rig, List<MineimatorNode> parts, Stand stand)
    {
        Map<String, MineimatorNode> nodes = new HashMap<>();

        this.owner = owner;
        this.stand = stand;

        for (MineimatorNode part : parts)
        {
            if (part.part != null)
            {
                nodes.putIfAbsent(part.part.name(), part);
            }
        }

        for (MineimatorRig.Part part : rig.parts().values())
        {
            String name = stand == null ? part.name() : stand.names().get(part.name());

            if (name != null)
            {
                this.bones.put(part.name(), new Bone(name, nodes.get(part.name()), part, this.bones.get(part.parent()), stand == null ? null : stand.pivots().get(name)));
            }
        }

        this.single = owner.part == null ? null : this.bones.get(owner.part.name());
    }

    /** The model of this mod that is used instead, or {@code null}. */
    public Stand getStand()
    {
        return this.stand;
    }

    public List<Bone> getBones()
    {
        return List.copyOf(this.bones.values());
    }

    /** The bone of the timeline of a part, or {@code null}. */
    public Bone getBone(MineimatorNode node)
    {
        for (Bone bone : this.bones.values())
        {
            if (bone.node == node)
            {
                return bone;
            }
        }

        return null;
    }

    /** Where the model is drawn, in the axes of the file and in units. */
    public Matrix4d getForm()
    {
        return this.getPlace().scale(this.stand == null ? 1D : this.stand.scale());
    }

    /** Where what hangs from the model, but from none of its bones, is measured from: the scale of the model is not in it. */
    public Matrix4d createHold()
    {
        return this.getPlace();
    }

    /** Where the model stands for its parts to be where they are at rest. */
    private Matrix4d getPlace()
    {
        return this.single == null ? this.owner.getDrawnFileMatrix() : this.owner.getDrawnFileMatrix().mul(this.single.restInverse);
    }

    /** The bone of a part that is an object of its own, or {@code null} for a whole model. */
    public Bone getSingle()
    {
        return this.single;
    }

    /** The text of the pictures ({@link MineimatorPictures}) of a place that a recording saved, {@code ""} for the ones of the model. */
    public String getTexture(double place)
    {
        return this.textures.get((int) place);
    }

    /** Whether the model has to be shown for its parts to be: a part may not take it from the model. */
    public boolean isVisible()
    {
        return this.owner.isVisible() || this.bones.values().stream().anyMatch((bone) -> bone.node != null && bone.node.isVisible());
    }

    /** The color of the model that lets every part have its own, since the one of a bone only makes it darker. */
    public double[] getTint()
    {
        double[] tint = new double[4];
        boolean empty = true;

        for (Bone bone : this.bones.values())
        {
            double[] other = bone.node == null ? null : bone.node.getTint();

            for (int i = 0; other != null && i < tint.length; i++)
            {
                tint[i] = Math.max(tint[i], other[i]);
                empty = false;
            }
        }

        return empty ? this.owner.getTint() : tint;
    }

    /** Whether the pose says all that the project does. */
    public boolean isStraight()
    {
        return this.straight;
    }

    /** Solves and saves the bones at the frame the scene is at. */
    public void record()
    {
        Matrix4d root = this.getPlace().mul(TURN).invert();

        for (Bone bone : this.bones.values())
        {
            Matrix4d held = bone.parent == null ? new Matrix4d() : new Matrix4d(bone.parent.pose);

            if (bone.parent != null && bone.parent.node != null && bone.part.followsBend())
            {
                held.mul(TURN).mul(bone.parent.rest).mul(bone.parent.node.getFileBend()).mul(bone.parent.restInverse).mul(TURN);
            }

            if (bone.node == null)
            {
                bone.pose.set(held);

                continue;
            }

            bone.pose.set(root).mul(bone.node.getDrawnFileMatrix()).mul(bone.restInverse).mul(TURN);
            held.invert();
            bone.space.set(held).mul(root);
            this.record(bone, held.mul(bone.pose));
        }
    }

    private void record(Bone bone, Matrix4d matrix)
    {
        double[] value = bone.recording.create();
        double[] tint = bone.node.getTint();
        double[] whole = this.getTint();
        String texture = bone.node.getPictures().toText();

        this.straight &= bone.write(matrix, value, bone.recording.getLast());

        for (int i = 0; i < 3; i++)
        {
            int component = MineimatorAxes.toModel(i);

            if (bone.part.bend() != null && bone.part.bend().isEnabled(component))
            {
                value[9 + component] = bone.node.bend.get(i) - bone.part.bend().rest.get(component) - getInheritedBend(bone, i);
            }
        }

        for (int i = 0; i < 4; i++)
        {
            value[12 + i] = whole[i] <= 0D ? 1D : Math.min(1D, tint[i] / whole[i]);
        }

        value[16] = Math.min(1D, bone.node.getEmission());

        /* A model that is not shown does not show its parts, so they do not need a keyframe for it */
        value[17] = !this.isVisible() || bone.node.isShown() ? 1D : 0D;
        value[18] = texture.equals(this.owner.getPictures().toText()) ? 0D : this.getTexturePlace(texture);
        bone.recording.add(value);
    }

    /** What the model itself takes from the bend of the bone above. */
    private static double getInheritedBend(Bone bone, int axis)
    {
        Bone above = bone.parent;
        int component = MineimatorAxes.toModel(axis);

        if (!bone.part.bend().inherit || above == null || above.part.bend() == null || !above.part.bend().isEnabled(component))
        {
            return 0D;
        }

        return above.node == null ? above.part.bend().rest.get(component) + getInheritedBend(above, axis) : above.node.bend.get(axis);
    }

    private double getTexturePlace(String texture)
    {
        if (!this.textures.contains(texture))
        {
            this.textures.add(texture);
        }

        return this.textures.indexOf(texture);
    }
}
