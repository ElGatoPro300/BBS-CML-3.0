package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.pose.Transform;

/** Config files store attachment angles in degrees; the transform widget uses radians. */
public class ModelAttachment extends ValueGroup
{
    public final ValueString group = new ValueString("group", "");
    public final ValueTransform transform = new ValueTransform("transform", new Transform());
    private MapType source = new MapType();
    private BaseType authored = new MapType();
    private MapType baseline = new MapType();

    public ModelAttachment(String id)
    {
        super(id);
        this.add(this.group);
        this.add(this.transform);
        this.baseline = this.values();
    }

    @Override
    public void fromData(BaseType data)
    {
        this.authored = data.copy();
        this.source = data.isMap() ? data.asMap().copy().asMap() : new MapType();
        this.group.set(data.isString() ? data.asString() : this.source.getString("group"));
        if (data.isString())
        {
            this.source.putString("group", data.asString());
        }
        Transform value = new Transform();
        value.fromData(this.source.getMap("transform"));
        value.toRad();
        this.transform.set(value);
        this.baseline = this.values();
    }

    @Override
    public BaseType toData()
    {
        MapType edited = this.values();
        if (edited.equals(this.baseline))
        {
            return this.authored.copy();
        }
        return ModelConfigEdits.apply(this.source, this.baseline, edited);
    }

    private MapType values()
    {
        MapType result = new MapType();
        Transform value = this.transform.get().copy();
        value.toDeg();
        result.putString("group", this.group.get());
        result.put("transform", value.toData());
        return result;
    }
}
