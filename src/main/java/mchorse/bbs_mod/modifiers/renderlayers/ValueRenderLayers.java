package mchorse.bbs_mod.modifiers.renderlayers;

import mchorse.bbs_mod.settings.values.core.ValueGroup;

/**
 * The render layers of one modifier: the layers it is included in and the ones it excludes. Held by every
 * {@link mchorse.bbs_mod.modifiers.model.Modifier}; the stored data leaves it out while it is the default, so no existing form
 * or film changes. Not animatable (see the Render layers blueprint).
 */
public class ValueRenderLayers extends ValueGroup
{
    public final ValueRenderLayerSet included = new ValueRenderLayerSet("included", RenderLayerSet.BASE);
    public final ValueRenderLayerSet excluded = new ValueRenderLayerSet("excluded", RenderLayerSet.EMPTY);

    public ValueRenderLayers(String id)
    {
        super(id);

        this.add(this.included);
        this.add(this.excluded);
    }

    public RenderLayerReach reach()
    {
        return new RenderLayerReach(this.included.get(), this.excluded.get());
    }

    @Override
    public boolean isDefault()
    {
        return this.included.isDefault() && this.excluded.isDefault();
    }
}
