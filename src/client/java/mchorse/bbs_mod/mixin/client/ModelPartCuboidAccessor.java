package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.model.geom.ModelPart;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The quads of a cuboid of a model part, whose vertices tell the true box and the UV of each face (the outline of a mob reads them). */
@Mixin(ModelPart.Cube.class)
public interface ModelPartCuboidAccessor
{
    @Accessor("polygons")
    ModelPart.Polygon[] bbs$sides();
}
