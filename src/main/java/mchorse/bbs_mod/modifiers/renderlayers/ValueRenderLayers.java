package mchorse.bbs_mod.modifiers.renderlayers;

import mchorse.bbs_mod.settings.values.core.ValueGroup;

/**
 * The render layers of one modifier: the layers it is included in (what it acts on, and what it belongs to when it draws nothing of its own),
 * and the layers of what it draws ({@link #output}, for the modifiers that draw something that other effects can reach: the outlines). Held by every
 * {@link mchorse.bbs_mod.modifiers.model.Modifier}; the stored data leaves it out while it is the default, so no existing form or film changes.
 * Not animatable (see the Render layers blueprints).
 */
public class ValueRenderLayers extends ValueGroup
{
    public final ValueRenderLayerSet included = new ValueRenderLayerSet("included", RenderLayerSet.BASE);
    public final ValueRenderLayerSet output = new ValueRenderLayerSet("output", RenderLayerSet.BASE);

    public ValueRenderLayers(String id)
    {
        super(id);

        this.add(this.included);
        this.add(this.output);
    }

    public RenderLayerReach reach()
    {
        return new RenderLayerReach(this.included.get());
    }

    @Override
    public boolean isDefault()
    {
        return this.included.isDefault() && this.output.isDefault();
    }
}
