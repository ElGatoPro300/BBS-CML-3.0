package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.model.ModelPart;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The quads of a cuboid of a model part, whose vertices tell the true box and the UV of each face (the outline of a mob reads them). */
@Mixin(ModelPart.Cuboid.class)
public interface ModelPartCuboidAccessor
{
    @Accessor("sides")
    ModelPart.Quad[] bbs$sides();
}
