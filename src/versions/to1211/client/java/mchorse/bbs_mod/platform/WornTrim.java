package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.armortrim.ArmorTrim;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** The trim of a piece of armor that is worn. */
public record WornTrim(ArmorTrim trim, ArmorItem item)
{
    /** @return the name of its picture in the atlas of the trims */
    public ResourceLocation sprite(boolean leggings)
    {
        return leggings ? this.trim.innerTexture(this.item.getMaterial()) : this.trim.outerTexture(this.item.getMaterial());
    }

    /** @return where its shells are written */
    public VertexConsumer buffer(TextureAtlasSprite sprite, MultiBufferSource consumers)
    {
        return sprite.wrap(consumers.getBuffer(GameClient.trimLayer(Trims.isDecal(this.trim))));
    }
}
