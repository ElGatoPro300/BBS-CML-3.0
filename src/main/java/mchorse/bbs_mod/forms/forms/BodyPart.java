package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.pose.Transform;

public class BodyPart extends ValueGroup
{
    private Form form;

    public final ValueTransform transform = new ValueTransform("transform", new Transform());
    public final ValueString bone = new ValueString("bone", "");
    public final ValueBoolean useTarget = new ValueBoolean("useTarget", false);
    /** The part is not drawn: its shape is a hole in the model it hangs from, through which the other parts are seen. */
    public final ValueBoolean hole = new ValueBoolean("hole", false);
    /**
     * Persistent id, unique among the parts of one {@link BodyPartManager}. Unlike
     * {@link #getId()} (the list position) it survives removing or moving other
     * parts. Empty only until the manager assigns one.
     */
    public final ValueString uid = new ValueString("uid", "");

    /** Made when it is asked for, as it holds things of the game that a form alone does not need. */
    private IEntity entity;

    public BodyPart(String id)
    {
        super(id);

        this.add(this.transform);
        this.add(this.bone);
        this.add(this.useTarget);
        this.add(this.hole);
        this.add(this.uid);
    }

    public String getUid()
    {
        return this.uid.get();
    }

    public Form getForm()
    {
        return this.form;
    }

    public IEntity getEntity()
    {
        if (this.entity == null)
        {
            this.entity = new StubEntity();
        }

        return this.entity;
    }

    public BodyPartManager getManager()
    {
        return this.parent instanceof BodyPartManager parts ? parts : null;
    }

    public void setForm(Form form)
    {
        this.preNotify();
        this.setInternalForm(form);
        this.postNotify();
    }

    private void setInternalForm(Form form)
    {
        if (this.form != null)
        {
            this.remove(this.form);
        }

        this.form = form;

        if (this.form != null)
        {
            form.setId("form");
            this.add(this.form);
        }
    }

    public void update(IEntity target)
    {
        if (this.form != null)
        {
            this.form.update(this.useTarget.get() ? target : this.getEntity());
        }

        this.getEntity().update();
    }

    public BodyPart copy()
    {
        BodyPart part = new BodyPart(this.id);

        part.fromData(this.toData());

        return part;
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        if (data.isMap())
        {
            MapType map = data.asMap();
            Form form = map.has("form") ? FormUtils.fromData(map.getMap("form")) : null;

            this.setInternalForm(form);
        }
    }
}
