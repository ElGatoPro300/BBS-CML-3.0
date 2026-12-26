package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.forms.forms.Form;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayList;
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
    final MineimatorRecording texture;

    /** Where its replay is, in blocks. */
    final Vector3d start = new Vector3d();
    boolean straight = true;
    /** The textures it changes to, whose places are what the recording saves. */
    private final List<String> textures = new ArrayList<>();

    MineimatorHost(MineimatorNode node, Form form, MineimatorSkeleton skeleton, MineimatorHost holder, MineimatorSkeleton.Bone bone)
    {
        this.node = node;
        this.form = form;
        this.skeleton = skeleton;
        this.holder = holder;
        this.bone = bone;
        this.place = MineimatorRecording.ofPlace(node);
        this.visible = MineimatorRecording.ofChoice(node);
        this.tint = MineimatorRecording.ofTint(node);
        this.texture = MineimatorRecording.ofChoice(node);
    }

    /** Where the form is in the world, in units. */
    private Matrix4d getPlace()
    {
        return this.skeleton == null ? this.node.getDrawnFileMatrix() : this.skeleton.getForm();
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

        String texture = this.node.getTexture();

        if (!this.textures.contains(texture))
        {
            this.textures.add(texture);
        }

        this.straight &= this.place.addPlace(place);
        /* The parts of a model are hidden one by one, and what is not a model has only itself to hide */
        this.visible.add((this.skeleton == null ? this.node.isShown() : this.skeleton.isVisible()) ? 1D : 0D);
        this.tint.add(this.skeleton == null ? this.node.getTint() : this.skeleton.getTint());
        this.texture.add(this.textures.indexOf(texture));

        if (this.skeleton != null)
        {
            this.skeleton.record();
        }
    }

    /** The id of the texture of a place that the recording saved, {@code ""} for the one of the template. */
    String getTexture(double place)
    {
        return this.textures.get((int) place);
    }
}
