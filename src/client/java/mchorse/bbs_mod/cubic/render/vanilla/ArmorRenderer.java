package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.google.common.collect.Maps;

import java.util.Map;

public class ArmorRenderer
{
    private static final Map<String, Identifier> ARMOR_TEXTURE_CACHE = Maps.newHashMap();
    private final HumanoidModel<?> innerModel;
    private final HumanoidModel<?> outerModel;
    private final TextureAtlas armorTrimsAtlas;

    public ArmorRenderer(HumanoidModel<?> innerModel, HumanoidModel<?> outerModel)
    {
        this.innerModel = innerModel;
        this.outerModel = outerModel;
        this.armorTrimsAtlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ARMOR_TRIMS);
    }

    public void renderArmorSlot(PoseStack matrices, MultiBufferSource vertexConsumers, IEntity entity, EquipmentSlot armorSlot, ArmorType type, int light)
    {
        ItemStack itemStack = entity.getEquipmentStack(armorSlot);
        Equippable equippable = itemStack.get(DataComponents.EQUIPPABLE);

        if (!itemStack.is(Items.ELYTRA) && equippable != null && equippable.slot() == armorSlot)
        {
            boolean innerModel = this.usesInnerModel(armorSlot);
            HumanoidModel<?> bipedModel = this.getModel(armorSlot);
            ModelPart part = this.getPart(bipedModel, type);

            this.setAllVisible(bipedModel, true);

            part.resetPose();

            String materialName = equippable.assetId().map(k -> k.identifier().getPath()).orElse("unknown");

            DyedItemColor dyed = itemStack.get(DataComponents.DYED_COLOR);
            if (dyed != null)
            {
                int color = dyed.rgb();
                float r = (float)(color >> 16 & 255) / 255.0F;
                float g = (float)(color >> 8 & 255) / 255.0F;
                float b = (float)(color & 255) / 255.0F;

                this.renderArmorParts(part, matrices, vertexConsumers, light, materialName, innerModel, r, g, b, null);
                this.renderArmorParts(part, matrices, vertexConsumers, light, materialName, innerModel, 1F, 1F, 1F, "overlay");
            }
            else
            {
                this.renderArmorParts(part, matrices, vertexConsumers, light, materialName, innerModel, 1F, 1F, 1F, null);
            }

            ArmorTrim trim = itemStack.get(DataComponents.TRIM);
            if (trim != null && equippable.assetId().isPresent())
            {
                this.renderTrim(part, equippable.assetId().get(), matrices, vertexConsumers, light, trim, innerModel);
            }

            if (itemStack.hasFoil())
            {
                this.renderGlint(part, matrices, vertexConsumers, light);
            }
        }
    }

    private ModelPart getPart(HumanoidModel<?> bipedModel, ArmorType type)
    {
        switch (type)
        {
            case HELMET -> {
                return bipedModel.head;
            }
            case CHEST, LEGGINGS -> {
                return bipedModel.body;
            }
            case LEFT_ARM -> {
                return bipedModel.leftArm;
            }
            case RIGHT_ARM -> {
                return bipedModel.rightArm;
            }
            case LEFT_LEG, LEFT_BOOT -> {
                return bipedModel.leftLeg;
            }
            case RIGHT_LEG, RIGHT_BOOT -> {
                return bipedModel.rightLeg;
            }
        }

        return bipedModel.head;
    }

    private void renderArmorParts(ModelPart part, PoseStack matrices, MultiBufferSource vertexConsumers, int light, String materialName, boolean secondTextureLayer, float red, float green, float blue, String overlay)
    {
        VertexConsumer base = vertexConsumers.getBuffer(RenderTypes.armorCutoutNoCull(this.getArmorTexture(materialName, secondTextureLayer, overlay)));
        VertexConsumer vertexConsumer = new RecolorVertexConsumer(base, new Color(red, green, blue, 1F));

        part.render(matrices, vertexConsumer, light, OverlayTexture.NO_OVERLAY);
    }

    private void renderTrim(ModelPart part, ResourceKey<EquipmentAsset> assetKey, PoseStack matrices, MultiBufferSource vertexConsumers, int light, ArmorTrim trim, boolean leggings)
    {
        String layer = leggings ? "humanoid_leggings" : "humanoid";
        Identifier spriteId = trim.layerAssetId(layer, assetKey);
        TextureAtlasSprite sprite = this.armorTrimsAtlas.getSprite(spriteId);
        VertexConsumer vertexConsumer = sprite.wrap(vertexConsumers.getBuffer(Sheets.armorTrimsSheet(trim.pattern().value().decal())));

        this.renderScaledPart(part, matrices, vertexConsumer, light, 1.005F);
        this.renderScaledPart(part, matrices, vertexConsumer, light, 0.995F);
    }

    private void renderScaledPart(ModelPart part, PoseStack matrices, VertexConsumer vertexConsumer, int light, float scale)
    {
        matrices.pushPose();
        matrices.scale(scale, scale, scale);
        part.render(matrices, vertexConsumer, light, OverlayTexture.NO_OVERLAY);
        matrices.popPose();
    }

    private void renderGlint(ModelPart part, PoseStack matrices, MultiBufferSource vertexConsumers, int light)
    {
        part.render(matrices, vertexConsumers.getBuffer(RenderTypes.armorEntityGlint()), light, OverlayTexture.NO_OVERLAY);
    }

    private HumanoidModel<?> getModel(EquipmentSlot slot)
    {
        return this.usesInnerModel(slot) ? this.innerModel : this.outerModel;
    }

    private boolean usesInnerModel(EquipmentSlot slot)
    {
        return slot == EquipmentSlot.LEGS;
    }

    private Identifier getArmorTexture(String materialName, boolean secondLayer, String overlay)
    {
        String layer = secondLayer ? "humanoid_leggings" : "humanoid";
        String id = "textures/entity/equipment/" + layer + "/" + materialName + (overlay == null ? "" : "_" + overlay) + ".png";

        Identifier found = ARMOR_TEXTURE_CACHE.get(id);
        if (found == null)
        {
            found = Identifier.fromNamespaceAndPath("minecraft", id);
            ARMOR_TEXTURE_CACHE.put(id, found);
        }

        return found;
    }

    private void setAllVisible(HumanoidModel<?> model, boolean visible)
    {
        model.head.visible = visible;
        model.hat.visible = visible;
        model.body.visible = visible;
        model.rightArm.visible = visible;
        model.leftArm.visible = visible;
        model.rightLeg.visible = visible;
        model.leftLeg.visible = visible;
    }
}
