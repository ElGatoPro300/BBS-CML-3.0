package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.rendering.armor.ArmorTrimShells;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexConsumers;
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

import java.util.ArrayList;
import java.util.List;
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
        this.renderArmorSlot(matrices, vertexConsumers, entity, armorSlot, type, light, 1F, false, List.of());
    }

    /**
     * @param alpha the opacity of the form; below the soft threshold the piece is drawn blended, in layers,
     *              queued per cube when the soft queue takes it and live otherwise
     * @param ui    whether this is a preview in the interface, which is never queued
     * @param limbs the soft limb pieces of the bone the armor dresses (it sorts by its own cubes and only keeps clear of the ones it encloses)
     */
    public void renderArmorSlot(MatrixStack matrices, VertexConsumerProvider vertexConsumers, IEntity entity, EquipmentSlot armorSlot, ArmorType type, int light, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs)
    {
        if (!SoftArmorPolicy.isVisible(alpha))
        {
            return;
        }

        ItemStack itemStack = entity.getEquipmentStack(armorSlot);
        EquippableComponent equippable = itemStack.get(DataComponentTypes.EQUIPPABLE);

        if (!itemStack.isOf(Items.ELYTRA) && equippable != null && equippable.slot() == armorSlot && equippable.assetId().isPresent())
        {
            boolean innerModel = this.usesInnerModel(armorSlot);
            BipedEntityModel bipedModel = this.getModel(armorSlot);
            ModelPart part = this.getPart(bipedModel, type);

            bipedModel.setVisible(true);

            part.pivotX = part.pivotY = part.pivotZ = 0F;
            part.pitch = part.yaw = part.roll = 0F;
            part.xScale = part.yScale = part.zScale = 1F;

            String materialName = equippable.assetId().map(k -> k.getValue().getPath()).orElse("unknown");

            if (SoftArmorPolicy.isSoft(alpha) && vertexConsumers instanceof VertexConsumerProvider.Immediate immediate)
            {
                this.renderSoft(part, matrices, immediate, entity, light, alpha, ui, limbs, materialName, equippable.assetId().orElse(null), innerModel, itemStack);

                return;
            }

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
                this.renderTrim(part, equippable.assetId().get(), matrices, vertexConsumers, light, trim, innerModel, itemStack.hasGlint());
            }

            if (itemStack.hasGlint())
            {
                this.renderGlint(part, matrices, vertexConsumers, light);
            }
        }
    }

    private void renderSoft(ModelPart part, MatrixStack matrices, VertexConsumerProvider.Immediate consumers, IEntity entity, int light, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs, String materialName, RegistryKey<EquipmentAsset> assetKey, boolean innerModel, ItemStack itemStack)
    {
        List<SoftArmorPass.Surface> surfaces = new ArrayList<>();
        DyedColorComponent dyed = itemStack.get(DataComponentTypes.DYED_COLOR);
        ArmorTrim trim = itemStack.get(DataComponentTypes.TRIM);
        Sprite sprite = null;

        if (dyed != null)
        {
            int color = dyed.rgb();

            surfaces.add(new SoftArmorPass.Surface(this.getArmorTexture(materialName, innerModel, null), (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F));
            surfaces.add(new SoftArmorPass.Surface(this.getArmorTexture(materialName, innerModel, "overlay"), 1F, 1F, 1F));
        }
        else
        {
            surfaces.add(new SoftArmorPass.Surface(this.getArmorTexture(materialName, innerModel, null), 1F, 1F, 1F));
        }

        if (trim != null)
        {
            sprite = this.getTrimSprite(assetKey, trim, innerModel);
        }

        if (SoftArmorDeferred.tryDefer(List.of(part), matrices, new SoftArmorDeferred.Piece(entity, itemStack, light, alpha, ui, limbs, surfaces, sprite, trim, itemStack.hasGlint())))
        {
            return;
        }

        if (trim != null)
        {
            IrisArmorHooks.beginTrim(trim);
        }

        try
        {
            SoftArmorPass.render(part, matrices, consumers, light, alpha, surfaces, sprite, itemStack.hasGlint());
        }
        finally
        {
            if (trim != null)
            {
                IrisArmorHooks.endTrim();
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

    /** Resolves the same vanilla trim sprite for sidecar geometry using a BOBJ VAO. */
    public Sprite getTrimSprite(ArmorItem item, ArmorTrim trim, boolean leggings)
    {
        return this.armorTrimsAtlas.getSprite(leggings ? trim.getLeggingsModelId(item.getMaterial()) : trim.getGenericModelId(item.getMaterial()));
    }

    private void renderTrim(ModelPart part, RegistryEntry<ArmorMaterial> material, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, ArmorTrim trim, boolean leggings, boolean withGlint)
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
        return this.armorTrimsAtlas.getSprite(spriteId);
    }

    private void renderTrim(ModelPart part, RegistryKey<EquipmentAsset> assetKey, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, ArmorTrim trim, boolean leggings, boolean withGlint)
    {
        Sprite sprite = this.getTrimSprite(assetKey, trim, leggings);
        VertexConsumer trimConsumer = sprite.getTextureSpecificVertexConsumer(vertexConsumers.getBuffer(TexturedRenderLayers.getArmorTrims(trim.pattern().value().decal())));
        VertexConsumer vertexConsumer = withGlint
            ? VertexConsumers.union(trimConsumer, vertexConsumers.getBuffer(RenderLayer.getArmorEntityGlint()))
            : trimConsumer;

        IrisArmorHooks.beginTrim(trim);

        try
        {
            for (float scale : ArmorTrimShells.scales())
            {
                matrices.push();
                matrices.scale(scale, scale, scale);
                part.render(matrices, vertexConsumer, light, OverlayTexture.DEFAULT_UV);
                matrices.pop();
            }
        }
        finally
        {
            IrisArmorHooks.endTrim();
        }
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
