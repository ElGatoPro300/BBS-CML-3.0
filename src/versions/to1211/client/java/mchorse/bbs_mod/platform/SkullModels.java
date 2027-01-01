package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.world.level.block.SkullBlock;

import java.util.Map;

/** The models of the heads. */
public final class SkullModels
{
    private Map<SkullBlock.Type, SkullModelBase> models;

    public SkullModelBase get(SkullBlock.Type type)
    {
        if (this.models == null)
        {
            this.models = SkullBlockRenderer.createSkullRenderers(Minecraft.getInstance().getEntityModels());
        }

        return this.models.get(type);
    }
}
