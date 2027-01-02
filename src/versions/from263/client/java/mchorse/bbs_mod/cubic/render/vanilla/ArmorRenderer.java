package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.rendering.armor.ArmorPiece;
import mchorse.bbs_mod.cubic.bend.BendStrips;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.platform.WornTrim;
import mchorse.bbs_mod.rendering.armor.ArmorTrimShells;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.core.component.DataComponents;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ArmorRenderer
{
    private static final Map<String, Identifier> ARMOR_TEXTURE_CACHE = Maps.newHashMap();
    private final ArmorModelSet<HumanoidModel<?>> models;
    private final EquipmentAssetManager equipmentAssets;

    /** @return how a piece of armor is worn in a slot, or {@code null} for what is not armor of that slot */
    private static Equippable wornIn(ItemStack stack, EquipmentSlot slot)
    {
        Equippable equippable = stack.is(Items.ELYTRA) ? null : stack.get(DataComponents.EQUIPPABLE);

        return equippable != null && equippable.slot() == slot && equippable.assetId().isPresent() ? equippable : null;
    }

    private static PalettedTextureManager.Handle unpaletted(Identifier texture)
    {
        Identifier location = texture.withPath(path -> "textures/" + path + ".png");
        return new PalettedTextureManager.Handle()
        {
            @Override
            public Identifier textureLocation()
            {
                return location;
            }

            @Override
            public float getU(float u)
            {
                return u;
            }

            @Override
            public float getV(float v)
            {
                return v;
            }
        };
    }

    public ArmorRenderer(ArmorModelSet<HumanoidModel<?>> models, EquipmentAssetManager equipmentAssets)
    {
        this.models = models;
        this.equipmentAssets = equipmentAssets;
    }

    public void renderArmorSlot(PoseStack matrices, MultiBufferSource vertexConsumers, IEntity entity, EquipmentSlot armorSlot, ArmorType type, int light)
    {
        this.renderArmorSlot(matrices, vertexConsumers, entity, armorSlot, type, light, 1F, false, List.of(), null);
    }

    /**
     * @param alpha the opacity of the form; below the soft threshold the piece is drawn blended, in layers,
     *              queued per cube when the soft queue takes it and live otherwise
     * @param ui    whether this is a preview in the interface, which is never queued
     * @param limbs the soft limb pieces of the bone the armor dresses (it sorts by its own cubes and only keeps clear of the ones it encloses)
     * @param bend  the bend of the limb that wears the armor, or {@code null}
     */
    public void renderArmorSlot(PoseStack matrices, MultiBufferSource vertexConsumers, IEntity entity, EquipmentSlot armorSlot, ArmorType type, int light, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs, BendStrips bend)
    {
        if (!SoftArmorPolicy.isVisible(alpha))
        {
            return;
        }

        ItemStack itemStack = entity.getEquipmentStack(armorSlot);
        Equippable equippable = wornIn(itemStack, armorSlot);

        if (equippable != null)
        {
            boolean innerModel = this.usesInnerModel(armorSlot);
            HumanoidModel<?> bipedModel = this.getModel(armorSlot);
            ModelPart part = this.getRestPart(bipedModel, type);

            this.setAllVisible(bipedModel, true);

            ArmorPiece piece = new ArmorPiece(part, bend);
            String materialName = equippable.assetId().map(k -> k.identifier().getPath()).orElse("unknown");

            if (SoftArmorPolicy.isSoft(alpha) && vertexConsumers instanceof MultiBufferSource.BufferSource immediate)
            {
                this.renderSoft(piece, matrices, immediate, entity, light, alpha, ui, limbs, materialName, equippable.assetId().orElse(null), innerModel, itemStack);

                return;
            }

            DyedItemColor dyed = itemStack.get(DataComponents.DYED_COLOR);
            if (dyed != null)
            {
                int color = dyed.rgb();
                float r = (float)(color >> 16 & 255) / 255.0F;
                float g = (float)(color >> 8 & 255) / 255.0F;
                float b = (float)(color & 255) / 255.0F;

                this.renderArmorParts(piece, matrices, vertexConsumers, light, materialName, innerModel, r, g, b, null);
                this.renderArmorParts(piece, matrices, vertexConsumers, light, materialName, innerModel, 1F, 1F, 1F, "overlay");
            }
            else
            {
                this.renderArmorParts(piece, matrices, vertexConsumers, light, materialName, innerModel, 1F, 1F, 1F, null);
            }

            ArmorTrim trim = itemStack.get(DataComponents.TRIM);
            if (trim != null && equippable.assetId().isPresent())
            {
                this.renderTrim(piece, equippable.assetId().get(), matrices, vertexConsumers, light, trim, innerModel, itemStack.hasFoil());
            }

            if (itemStack.hasFoil())
            {
                this.renderGlint(piece, matrices, vertexConsumers, light);
            }
        }
    }

    private void renderSoft(ArmorPiece piece, PoseStack matrices, MultiBufferSource.BufferSource consumers, IEntity entity, int light, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs, String materialName, ResourceKey<EquipmentAsset> assetKey, boolean innerModel, ItemStack itemStack)
    {
        List<SoftArmorPass.Surface> surfaces = new ArrayList<>();
        DyedItemColor dyed = itemStack.get(DataComponents.DYED_COLOR);
        ArmorTrim trim = itemStack.get(DataComponents.TRIM);
        PalettedTextureManager.Handle trimTexture = null;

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
            trimTexture = this.getTrimTexture(assetKey, trim, innerModel);
        }

        if (SoftArmorDeferred.tryDefer(List.of(piece), matrices, new SoftArmorDeferred.Piece(entity, itemStack, light, alpha, ui, limbs, surfaces, trimTexture, trim == null ? null : new WornTrim(trim), itemStack.hasFoil())))
        {
            return;
        }

        if (trim != null)
        {
            IrisArmorHooks.beginTrim(new WornTrim(trim));
        }

        try
        {
            SoftArmorPass.render(piece, matrices, consumers, light, alpha, surfaces, trimTexture, itemStack.hasFoil());
        }
        finally
        {
            if (trim != null)
            {
                IrisArmorHooks.endTrim();
            }
        }
    }

    /** Adds the cubes of the piece that is worn in a slot, for the geometry modifiers; the stack is placed as for its draw. */
    public void measure(PoseStack matrices, IEntity entity, ArmorType type, String limb, List<GeometryPiece.Part> out)
    {
        ItemStack itemStack = entity.getEquipmentStack(type.slot);

        Equippable equippable = itemStack == null ? null : wornIn(itemStack, type.slot);

        if (equippable != null)
        {
            String materialName = equippable.assetId().get().identifier().getPath();

            DrawnParts.cuboids(out, limb, this.getRestPart(this.getModel(type.slot), type), matrices, (cuboid) -> this.colorOf(itemStack, materialName, this.usesInnerModel(type.slot), cuboid));
        }
    }

    /** What is seen on a cube of a piece, without its trim. */
    private int colorOf(ItemStack stack, String materialName, boolean leggings, ModelPart.Cube cuboid)
    {
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        Identifier base = this.getArmorTexture(materialName, leggings, null);

        return dyed == null ? AverageColors.cuboid(base, cuboid, Colors.WHITE) : AverageColors.together(
            new int[] {AverageColors.cuboid(base, cuboid, dyed.rgb()), AverageColors.cuboid(this.getArmorTexture(materialName, leggings, "overlay"), cuboid, Colors.WHITE)}, new float[] {1F, 1F}
        );
    }

    /** The part of a slot, where the slot of the model says and not where the game would pose it. */
    private ModelPart getRestPart(HumanoidModel bipedModel, ArmorType type)
    {
        ModelPart part = this.getPart(bipedModel, type);

        part.x = part.y = part.z = 0F;
        part.xRot = part.yRot = part.zRot = 0F;
        part.xScale = part.yScale = part.zScale = 1F;

        return part;
    }

    private ModelPart getPart(HumanoidModel bipedModel, ArmorType type)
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

    private void renderArmorParts(ArmorPiece piece, PoseStack matrices, MultiBufferSource vertexConsumers, int light, String materialName, boolean secondTextureLayer, float red, float green, float blue, String overlay)
    {
        VertexConsumer base = vertexConsumers.getBuffer(RenderTypes.armorCutoutNoCull(this.getArmorTexture(materialName, secondTextureLayer, overlay)));
        VertexConsumer vertexConsumer = new RecolorVertexConsumer(base, new Color(red, green, blue, 1F));

        piece.render(matrices, vertexConsumer, light, 1F);
    }

    public PalettedTextureManager.Handle getTrimTexture(ResourceKey<EquipmentAsset> assetKey, ArmorTrim trim, boolean leggings)
    {
        EquipmentClientInfo.LayerType layer = leggings ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
        Identifier texture = trim.pattern().value().assetId();
        Identifier palette = trim.material().value().paletteId();
        for (EquipmentClientInfo.TrimOverride override : this.equipmentAssets.get(assetKey).trimOverrides())
        {
            if (override.predicate().matches(trim))
            {
                texture = override.textureId().orElse(texture);
                palette = override.paletteId().orElse(null);
                break;
            }
        }
        Identifier resolved = texture.withPath(path -> layer.trimAssetPrefix() + "/" + path);
        if (palette == null)
        {
            return unpaletted(resolved);
        }
        return Minecraft.getInstance().getPalettedTextureManager().getOrPrepare(resolved, palette);
    }

    private void renderTrim(ArmorPiece piece, ResourceKey<EquipmentAsset> assetKey, PoseStack matrices, MultiBufferSource vertexConsumers, int light, ArmorTrim trim, boolean leggings, boolean withGlint)
    {
        PalettedTextureManager.Handle texture = this.getTrimTexture(assetKey, trim, leggings);

        IrisArmorHooks.beginTrim(new WornTrim(trim));

        try
        {
            for (float scale : ArmorTrimShells.scales())
            {
                VertexConsumer vertexConsumer = texture.wrap(vertexConsumers.getBuffer(RenderTypes.armorTrim(texture.textureLocation(), trim.pattern().value().decal())));

                piece.render(matrices, vertexConsumer, light, scale);

                if (withGlint)
                {
                    piece.render(matrices, vertexConsumers.getBuffer(RenderTypes.armorEntityGlint()), light, scale);
                }
            }
        }
        finally
        {
            IrisArmorHooks.endTrim();
        }
    }

    private void renderGlint(ArmorPiece piece, PoseStack matrices, MultiBufferSource vertexConsumers, int light)
    {
        piece.render(matrices, vertexConsumers.getBuffer(RenderTypes.armorEntityGlint()), light, 1F);
    }

    private HumanoidModel<?> getModel(EquipmentSlot slot)
    {
        return this.models.get(slot);
    }

    private boolean usesInnerModel(EquipmentSlot slot)
    {
        return slot == EquipmentSlot.LEGS;
    }

    public Identifier getArmorTexture(String materialName, boolean secondLayer, String overlay)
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
