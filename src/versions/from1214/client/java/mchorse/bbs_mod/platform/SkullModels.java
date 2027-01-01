package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.world.level.block.SkullBlock;

import java.util.HashMap;
import java.util.Map;

/** The models of the heads. */
public final class SkullModels
{
    private final Map<SkullBlock.Type, SkullModelBase> models = new HashMap<>();

    public SkullModelBase get(SkullBlock.Type type)
    {
        return this.models.computeIfAbsent(type, (key) -> SkullBlockRenderer.createModel(Minecraft.getInstance().getEntityModels(), key));
    }
}
