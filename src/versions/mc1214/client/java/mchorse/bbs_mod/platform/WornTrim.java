package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** The trim of a piece of armor that is worn. */
public record WornTrim(ArmorTrim trim, ResourceKey<EquipmentAsset> asset)
{
    /** @return the name of its picture in the atlas of the trims */
    public ResourceLocation sprite(boolean leggings)
    {
        ResourceLocation pattern = this.trim.pattern().value().assetId();
        TrimMaterial material = this.trim.material().value();
        String name = material.overrideArmorAssets().getOrDefault(this.asset, material.assetName());

        return pattern.withPath("trims/entity/" + (leggings ? "humanoid_leggings" : "humanoid") + "/" + pattern.getPath() + "_" + name);
    }

    /** @return where its shells are written */
    public VertexConsumer buffer(TextureAtlasSprite sprite, MultiBufferSource consumers)
    {
        return sprite.wrap(consumers.getBuffer(GameClient.trimLayer(Trims.isDecal(this.trim))));
    }
}
