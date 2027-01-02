package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorMotion;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlaces;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorWind;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/** An object of a project that is a form: the one of a replay, or a body part of another one. */
final class MineimatorHost
{
    /** The opacity up to which an object is there only for what it covers. */
    private static final double HARDLY_SEEN = 0.1D;
    private static final double SHINE = 0.006D;

    private final MineimatorScene scene;
    final MineimatorNode node;
    final Form form;
    /** The bones of a model, or {@code null}. */
    final MineimatorSkeleton skeleton;
    /** What it is a body part of, or {@code null} when it has a replay of its own. */
    final MineimatorHost holder;
    /** The bone of the holder it hangs from, or {@code null}. */
    final MineimatorSkeleton.Bone bone;

    final MineimatorPlaces place;
    final MineimatorRecording visible;
    final MineimatorRecording tint;
    final List<MineimatorTrack<?>> tracks;
    /** How little it shines by itself: what a form does when a glow would cover its colors. */
    final MineimatorRecorded<Float> shine;
    final MineimatorColors colors;

    /** The curve of a path, or {@code null}. */
    MineimatorCurve curve;
    /** What it follows, or {@code null}. */
    MineimatorFollower follower;
    /** The parts of its model that follow something. */
    List<MineimatorLimb> limbs = List.of();
    /** What moves it with a sound, or {@code null}. */
    MineimatorBeat beat;

    /** Where its replay is, in blocks. */
    final Vector3d start = new Vector3d();
    /** The form around the one of a skewed object, which has everything but its last turn, or {@code null}. */
    private AnchorForm shell;
    private final Vector3d offset;
    private final double scale;
    private final MineimatorMotion motion;
    /** Whether it goes with the wind. */
    private final boolean sways;
    /** Whether it is a path that does not stay as its model. */
    boolean bent;

    private static double getDepth(MineimatorNode node)
    {
        return MineimatorProjectReader.number(node.timeline.data(), "depth", 0D);
    }

    MineimatorHost(MineimatorScene scene, MineimatorNode node, MineimatorProp prop, MineimatorSkeleton skeleton, MineimatorHost holder, MineimatorSkeleton.Bone bone, MineimatorColors colors)
    {
        this.scene = scene;
        this.node = node;
        this.form = prop.form();
        this.offset = prop.offset();
        this.scale = prop.scale();
        this.motion = prop.motion();
        this.sways = MineimatorWind.moves(node);
        this.tracks = prop.tracks();
        this.skeleton = skeleton;
        this.holder = holder;
        this.bone = bone;
        this.colors = colors;
        this.place = MineimatorPlaces.of(node);
        this.visible = MineimatorRecording.ofChoice(node);
        this.tint = MineimatorRecording.ofTint(node);

        this.shine = MineimatorRecorded.ofNumber(node, this.form.lighting, SHINE, () -> 1D - Math.min(1D, node.getEmission()));
    }

    /** Where the form is in the world, in units. */
    private Matrix4d getPlace()
    {
        Matrix4d place = this.skeleton == null ? this.motion.getPlace(this.node).translate(this.offset).scale(this.scale) : this.skeleton.getForm();

        return place.mulLocal(this.getSway());
    }

    /** Where the form is in the world, in blocks. */
    Matrix4d getWorld()
    {
        return MineimatorPlacement.toBlocks(this.getPlace());
    }

    /** Where a bone of its model is for what hangs from it, in blocks. */
    Matrix4d getWorld(MineimatorSkeleton.Bone bone)
    {
        return MineimatorPlacement.toBlocks(bone.createHold().mulLocal(this.getSway()));
    }

    /** Where what it hangs from holds it, in blocks. Only for the ones with a holder. */
    Matrix4d getHold()
    {
        return this.bone == null ? MineimatorPlacement.toBlocks(this.holder.createHold()) : this.holder.getWorld(this.bone);
    }

    /** The one with the replay. */
    MineimatorHost getRoot()
    {
        MineimatorHost host = this;

        while (host.holder != null)
        {
            host = host.holder;
        }

        return host;
    }

    /** Whether it goes with another one, which can be itself. */
    boolean isHeldBy(MineimatorHost other)
    {
        for (MineimatorHost host = this; host != null; host = host.holder)
        {
            if (host == other)
            {
                return true;
            }
        }

        return false;
    }

    /** The recording that is used: the one of what is left of what it follows, or of what a sound does, when it takes less. */
    MineimatorPlaces getPlaces()
    {
        return this.follower != null ? this.follower.getPlace() : this.beat != null ? this.beat.getPlace() : this.place;
    }

    /** Forgets what it follows when to say where it is takes less. */
    void choose()
    {
        this.follower = this.follower != null && this.follower.isBetter() ? this.follower : null;
        this.beat = this.follower == null && this.beat != null && this.beat.isBetter() ? this.beat : null;
    }

    /** Forgets the parts that say it better with their pose, once it is known what the actors follow. */
    void chooseLimbs()
    {
        this.limbs = new ArrayList<>(this.limbs.stream().filter(MineimatorLimb::choose).toList());
    }

    /** The pose of a part of its model, before what it follows. */
    MineimatorRecording getRecording(MineimatorSkeleton.Bone bone)
    {
        return this.limbs.stream().filter((limb) -> limb.getBone() == bone).map(MineimatorLimb::getRecording).findFirst().orElse(bone.getRecording());
    }

    /** Puts the form of a skewed object inside of another one. A hole has to hang from what it opens. */
    void wrap()
    {
        if (this.getPlaces().isStraight() || this.isHole())
        {
            return;
        }

        this.shell = new AnchorForm();
        this.shell.name.set(this.form.name.get());

        if (this.form.getParent() instanceof BodyPart part)
        {
            part.setForm(this.shell);
        }

        BodyPart inside = new BodyPart("");

        inside.setForm(this.form);
        this.shell.parts.addBodyPart(inside);
    }

    boolean isWrapped()
    {
        return this.shell != null;
    }

    /** The form that is in the replay or hangs from the holder. */
    Form getOuterForm()
    {
        return this.shell == null ? this.form : this.shell;
    }

    /** Whether something of where it is could not be said. */
    boolean isApproximate()
    {
        return !this.getPlaces().isStraight() && this.shell == null || this.skeleton != null && !this.skeleton.isStraight();
    }

    /** What the wind moves the form, but not what hangs from it. */
    private Matrix4d getSway()
    {
        return this.sways ? MineimatorWind.getSway(this.scene, this.node) : new Matrix4d();
    }

    /** Where what hangs from the form, but from none of its bones, is measured from. */
    private Matrix4d createHold()
    {
        return this.skeleton == null ? this.getPlace() : this.skeleton.createHold().mulLocal(this.getSway());
    }

    /**
     * Whether it opens a hole in what it hangs from. Mine-imator draws first what has a lower render depth, and what can hardly be seen still
     * covers what comes later: rigs put it over the skin of a head so the eyes behind it show.
     */
    boolean isHole()
    {
        if (this.holder == null || getDepth(this.node) >= getDepth(this.holder.node) || !(this.form instanceof ModelForm))
        {
            return false;
        }

        return this.tint.getKeys().stream().allMatch((key) -> key.value()[3] <= HARDLY_SEEN);
    }

    void record(boolean first)
    {
        Matrix4d place = this.getWorld();

        if (this.holder != null)
        {
            place.mulLocal(this.getHold().invert());
        }
        else
        {
            if (first)
            {
                place.getTranslation(this.start);
            }

            place.translateLocal(-this.start.x, -this.start.y, -this.start.z);
        }

        if (this.follower != null)
        {
            this.follower.record();
        }

        if (this.beat != null)
        {
            this.beat.record(place);
        }

        this.place.add(place);
        this.bent |= this.curve == null && this.node.isTubeMoved();
        /* The parts of a model are hidden one by one, and what is not a model has only itself to hide */
        this.visible.add((this.skeleton == null ? this.node.isShown() : this.skeleton.isVisible()) ? 1D : 0D);
        this.tint.add(this.skeleton == null ? this.node.getTint() : this.skeleton.getTint());
        this.tracks.forEach(MineimatorTrack::record);
        this.colors.record();
        this.shine.record();

        if (this.skeleton != null)
        {
            this.skeleton.record();
            this.limbs.forEach(MineimatorLimb::record);
        }
    }
}
