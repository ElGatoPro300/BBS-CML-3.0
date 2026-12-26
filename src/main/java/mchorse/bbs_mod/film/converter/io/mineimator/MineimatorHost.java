package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.forms.forms.Form;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.List;

/** An object of a project that is a form: the one of a replay, or a body part of another one. */
final class MineimatorHost
{
    final MineimatorNode node;
    final Form form;
    /** The bones of a model, or {@code null}. */
    final MineimatorSkeleton skeleton;
    /** What it is a body part of, or {@code null} when it has a replay of its own. */
    final MineimatorHost holder;
    /** The bone of the holder it hangs from, or {@code null}. */
    final MineimatorSkeleton.Bone bone;

    final MineimatorRecording place;
    final MineimatorRecording visible;
    final MineimatorRecording tint;
    final List<MineimatorChoice<?>> choices;
    final MineimatorColors colors;

    /** Where its replay is, in blocks. */
    final Vector3d start = new Vector3d();
    boolean straight = true;
    private final Vector3d offset;

    MineimatorHost(MineimatorNode node, MineimatorProp prop, MineimatorSkeleton skeleton, MineimatorHost holder, MineimatorSkeleton.Bone bone, MineimatorColors colors)
    {
        this.node = node;
        this.form = prop.form();
        this.offset = prop.offset();
        this.choices = prop.choices();
        this.skeleton = skeleton;
        this.holder = holder;
        this.bone = bone;
        this.colors = colors;
        this.place = MineimatorRecording.ofPlace(node);
        this.visible = MineimatorRecording.ofChoice(node);
        this.tint = MineimatorRecording.ofTint(node);
    }

    /** Where the form is in the world, in units. */
    private Matrix4d getPlace()
    {
        return this.skeleton == null ? this.node.getDrawnFileMatrix().translate(this.offset) : this.skeleton.getForm();
    }

    /** Where what hangs from the form, but from none of its bones, is measured from. */
    private Matrix4d createHold()
    {
        return this.skeleton == null ? this.getPlace() : this.skeleton.createHold();
    }

    void record(boolean first)
    {
        Matrix4d place = MineimatorPlacement.toBlocks(this.getPlace());

        if (this.holder != null)
        {
            place.mulLocal(MineimatorPlacement.toBlocks(this.bone == null ? this.holder.createHold() : this.bone.createHold()).invert());
        }
        else
        {
            if (first)
            {
                place.getTranslation(this.start);
            }

            place.translateLocal(-this.start.x, -this.start.y, -this.start.z);
        }

        this.straight &= this.place.addPlace(place);
        /* The parts of a model are hidden one by one, and what is not a model has only itself to hide */
        this.visible.add((this.skeleton == null ? this.node.isShown() : this.skeleton.isVisible()) ? 1D : 0D);
        this.tint.add(this.skeleton == null ? this.node.getTint() : this.skeleton.getTint());
        this.choices.forEach(MineimatorChoice::record);
        this.colors.record();

        if (this.skeleton != null)
        {
            this.skeleton.record();
        }
    }
}
