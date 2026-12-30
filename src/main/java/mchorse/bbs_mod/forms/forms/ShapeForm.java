package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.shape.ShapeKind;
import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.HashSet;
import java.util.Set;

/** A cube, a sphere, a cylinder, a cone, a ring or a plane, one block big. It is drawn as a model that is made from what it says, so everything that works on a model works on it. */
public class ShapeForm extends ModelForm
{
    public final ValueString kind = new ValueString("kind", ShapeKind.CUBE.id);
    public final ValueInt detail = new ValueInt("detail", 32, ShapeSpec.MIN_DETAIL, ShapeSpec.MAX_DETAIL);
    public final ValueInt rings = new ValueInt("rings", 16, ShapeSpec.MIN_DETAIL, ShapeSpec.MAX_DETAIL);
    /** The hole of a ring, from 0 to the whole of it. */
    public final ValueFloat inner = new ValueFloat("inner", 0.5F, 0F, 1F);
    public final ValueBoolean closed = new ValueBoolean("closed", true);
    public final ValueBoolean smooth = new ValueBoolean("smooth", true);
    public final ValueBoolean inside = new ValueBoolean("inside", false);
    public final ValueBoolean twoSided = new ValueBoolean("two_sided", true);
    /** Whether each part takes its own piece of the picture. */
    public final ValueBoolean mapped = new ValueBoolean("mapped", false);
    public final ValueFloat repeatX = new ValueFloat("repeat_x", 1F);
    public final ValueFloat repeatY = new ValueFloat("repeat_y", 1F);
    /** In pictures. */
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);

    /** What only the models with files have: neither shown nor saved. */
    private final Set<BaseValue> unused = new HashSet<>();

    /** The id of the model says what the shape is like now, so it is never written. */
    private static final class ShapeModel extends ValueString
    {
        private ShapeForm form;
        private ShapeSpec spec;
        private String id;

        private ShapeModel()
        {
            super("model", "");
        }

        @Override
        public String get()
        {
            ShapeSpec spec = this.form == null ? null : this.form.getSpec();

            if (spec == null)
            {
                return super.get();
            }

            if (!spec.equals(this.spec))
            {
                this.id = spec.id();
                this.spec = spec;
            }

            return this.id;
        }
    }

    public ShapeForm()
    {
        super(new ShapeModel());

        this.unused.add(this.model);
        this.unused.add(this.materials);
        this.unused.add(this.pose);
        this.unused.add(this.poseOverlay);
        this.unused.addAll(this.additionalOverlays);
        this.unused.add(this.actions);
        this.unused.add(this.shapeKeys);
        this.unused.add(this.boneTracks);
        this.unused.add(this.armorOpacity);
        this.unused.add(this.bones);
        this.unused.add(this.ik);
        this.unused.add(this.ikReach);
        this.unused.add(this.physics);
        this.unused.add(this.wind);
        this.unused.add(this.constraints);
        this.unused.forEach(BaseValue::invisible);

        this.kind.invisible();
        this.inside.invisible();
        this.twoSided.invisible();
        this.mapped.invisible();

        this.add(this.kind);
        this.add(this.detail);
        this.add(this.rings);
        this.add(this.inner);
        this.add(this.closed);
        this.add(this.smooth);
        this.add(this.inside);
        this.add(this.twoSided);
        this.add(this.mapped);
        this.add(this.repeatX);
        this.add(this.repeatY);
        this.add(this.offsetX);
        this.add(this.offsetY);

        ((ShapeModel) this.model).form = this;
    }

    public ShapeKind getKind()
    {
        return ShapeKind.fromId(this.kind.get());
    }

    /** The shape as it is now, with what the tracks say. */
    public ShapeSpec getSpec()
    {
        return new ShapeSpec(
            this.getKind(), this.detail.get(), this.rings.get(), this.inner.get(), this.closed.get(), this.smooth.get(), this.inside.get(), this.twoSided.get(), this.mapped.get(),
            this.repeatX.get(), this.repeatY.get(), this.offsetX.get(), this.offsetY.get(), this.roundSize.get(), this.roundSegments.get()
        );
    }

    /** What the kind does not use stays as it was. */
    public void setSpec(ShapeSpec spec)
    {
        this.kind.set(spec.kind().id);
        this.inside.set(spec.inside());
        this.twoSided.set(spec.twoSided());
        this.mapped.set(spec.mapped());
        this.repeatX.set(spec.repeatX());
        this.repeatY.set(spec.repeatY());
        this.offsetX.set(spec.offsetX());
        this.offsetY.set(spec.offsetY());

        if (spec.kind().round)
        {
            this.detail.set(spec.detail());
            this.smooth.set(spec.smooth());
        }

        if (spec.kind().ringed)
        {
            this.rings.set(spec.rings());
        }

        if (spec.kind().ended)
        {
            this.closed.set(spec.closed());
        }

        if (spec.kind() == ShapeKind.CUBE)
        {
            this.roundSize.set(spec.round());
        }

        if (spec.kind() == ShapeKind.RING)
        {
            this.inner.set(spec.inner());
        }
    }

    @Override
    public boolean isUsed(BaseValue value)
    {
        ShapeKind kind = this.getKind();

        if (value == this.detail || value == this.smooth)
        {
            return kind.round;
        }

        if (value == this.rings)
        {
            return kind.ringed;
        }

        if (value == this.inner)
        {
            return kind == ShapeKind.RING;
        }

        if (value == this.closed)
        {
            return kind.ended;
        }

        if (value == this.repeatX || value == this.repeatY || value == this.offsetX || value == this.offsetY)
        {
            return !this.mapped.get() || !kind.isMappable();
        }

        return super.isUsed(value);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        return !this.unused.contains(value) && super.canPersist(value);
    }

    @Override
    public boolean hasModelFiles()
    {
        return false;
    }

    @Override
    public boolean hasBoneTracks()
    {
        return false;
    }

    @Override
    public String getDefaultDisplayName()
    {
        return this.kind.get();
    }
}
