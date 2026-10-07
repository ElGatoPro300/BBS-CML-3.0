package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.model.BakedModelManager;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.item.equipment.trim.ArmorTrim;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;

import com.google.common.collect.Maps;

import java.util.Map;

public class ArmorRenderer
{
    private static final Map<String, Identifier> ARMOR_TEXTURE_CACHE = Maps.newHashMap();
    private final BipedEntityModel innerModel;
    private final BipedEntityModel outerModel;
    private final SpriteAtlasTexture armorTrimsAtlas;

    public ArmorRenderer(BipedEntityModel innerModel, BipedEntityModel outerModel, BakedModelManager bakery)
    {
        this.innerModel = innerModel;
        this.outerModel = outerModel;
        this.armorTrimsAtlas = bakery.getAtlas(TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE);
    }

    public void renderArmorSlot(MatrixStack matrices, VertexConsumerProvider vertexConsumers, IEntity entity, EquipmentSlot armorSlot, ArmorType type, int light)
    {
        ItemStack itemStack = entity.getEquipmentStack(armorSlot);
        EquippableComponent equippable = itemStack.get(DataComponentTypes.EQUIPPABLE);

        if (!itemStack.isOf(Items.ELYTRA) && equippable != null && equippable.slot() == armorSlot)
        {
            boolean innerModel = this.usesInnerModel(armorSlot);
            BipedEntityModel bipedModel = this.getModel(armorSlot);
            ModelPart part = this.getPart(bipedModel, type);

            bipedModel.setVisible(true);

            part.pivotX = part.pivotY = part.pivotZ = 0F;
            part.pitch = part.yaw = part.roll = 0F;
            part.xScale = part.yScale = part.zScale = 1F;

            String materialName = equippable.assetId().map(k -> k.getValue().getPath()).orElse("unknown");

            DyedColorComponent dyed = itemStack.get(DataComponentTypes.DYED_COLOR);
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

            ArmorTrim trim = itemStack.get(DataComponentTypes.TRIM);
            if (trim != null && equippable.assetId().isPresent())
            {
                this.renderTrim(part, equippable.assetId().get(), matrices, vertexConsumers, light, trim, innerModel);
            }

            if (itemStack.hasGlint())
            {
                this.renderGlint(part, matrices, vertexConsumers, light);
            }
        }
    }

    private ModelPart getPart(BipedEntityModel bipedModel, ArmorType type)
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

    private void renderArmorParts(ModelPart part, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, String materialName, boolean secondTextureLayer, float red, float green, float blue, String overlay)
    {
        VertexConsumer base = vertexConsumers.getBuffer(RenderLayer.getArmorCutoutNoCull(this.getArmorTexture(materialName, secondTextureLayer, overlay)));
        VertexConsumer vertexConsumer = new RecolorVertexConsumer(base, new Color(red, green, blue, 1F));

        part.render(matrices, vertexConsumer, light, OverlayTexture.DEFAULT_UV);
    }

    private void renderTrim(ModelPart part, RegistryKey<EquipmentAsset> assetKey, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, ArmorTrim trim, boolean leggings)
    {
        Identifier patternId = trim.pattern().value().assetId();
        String materialName = trim.material().value().assetName();
        String layer = leggings ? "humanoid_leggings" : "humanoid";

        if (assetKey != null)
        {
            String materialOverride = trim.material().value().overrideArmorAssets().get(assetKey);
            if (materialOverride != null)
            {
                materialName = materialOverride;
            }
        }

        Identifier spriteId = Identifier.of(patternId.getNamespace(), "trims/entity/" + layer + "/" + patternId.getPath() + "_" + materialName);
        Sprite sprite = this.armorTrimsAtlas.getSprite(spriteId);
        VertexConsumer vertexConsumer = sprite.getTextureSpecificVertexConsumer(vertexConsumers.getBuffer(TexturedRenderLayers.getArmorTrims(trim.pattern().value().decal())));

        this.renderScaledPart(part, matrices, vertexConsumer, light, 1.005F);
        this.renderScaledPart(part, matrices, vertexConsumer, light, 0.995F);
    }

    private void renderScaledPart(ModelPart part, MatrixStack matrices, VertexConsumer vertexConsumer, int light, float scale)
    {
        matrices.push();
        matrices.scale(scale, scale, scale);
        part.render(matrices, vertexConsumer, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }

    private void renderGlint(ModelPart part, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light)
    {
        part.render(matrices, vertexConsumers.getBuffer(RenderLayer.getArmorEntityGlint()), light, OverlayTexture.DEFAULT_UV);
    }

    private BipedEntityModel getModel(EquipmentSlot slot)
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
            found = Identifier.of("minecraft", id);
            ARMOR_TEXTURE_CACHE.put(id, found);
        }

        return found;
    }
}
