package mchorse.bbs_mod.textures;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

public final class TextureLayer extends ValueGroup
{
    public final ValueString name = new ValueString("name", "");
    public final ValueBoolean visible = new ValueBoolean("visible", true);
    public final ValueBoolean locked = new ValueBoolean("locked", false);
    public final ValueFloat opacity = new ValueFloat("opacity", 1F, 0F, 1F);
    public final ValueInt blend = new ValueInt("blend", 0, 0, 2);
    public final ValuePixels pixels = new ValuePixels("pixels");

    public TextureLayer(String id)
    {
        super(id);
        this.add(this.name);
        this.add(this.visible);
        this.add(this.locked);
        this.add(this.opacity);
        this.add(this.blend);
        this.add(this.pixels);
    }
}
