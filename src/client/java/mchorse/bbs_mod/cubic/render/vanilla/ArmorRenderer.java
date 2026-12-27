package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.rendering.armor.ArmorPiece;
import mchorse.bbs_mod.cubic.bend.BendStrips;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.rendering.armor.ArmorTrimShells;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.model.ModelPart;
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
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.trim.ArmorTrim;
import net.minecraft.registry.entry.RegistryEntry;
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
        this.renderArmorSlot(matrices, vertexConsumers, entity, armorSlot, type, light, 1F, false, List.of(), null);
    }

    /**
     * @param alpha the opacity of the form; below the soft threshold the piece is drawn blended, in layers,
     *              queued per cube when the soft queue takes it and live otherwise
     * @param ui    whether this is a preview in the interface, which is never queued
     * @param limbs the soft limb pieces of the bone the armor dresses (it sorts by its own cubes and only keeps clear of the ones it encloses)
     * @param bend  the bend of the limb that wears the armor, or {@code null}
     */
    public void renderArmorSlot(MatrixStack matrices, VertexConsumerProvider vertexConsumers, IEntity entity, EquipmentSlot armorSlot, ArmorType type, int light, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs, BendStrips bend)
    {
        if (!SoftArmorPolicy.isVisible(alpha))
        {
            return;
        }

        ItemStack itemStack = entity.getEquipmentStack(armorSlot);
        Item item = itemStack.getItem();

        if (item instanceof ArmorItem armorItem)
        {
            if (armorItem.getSlotType() == armorSlot)
            {
                boolean innerModel = this.usesInnerModel(armorSlot);
                BipedEntityModel bipedModel = this.getModel(armorSlot);
                ModelPart part = this.getRestPart(bipedModel, type);

                bipedModel.setVisible(true);

                ArmorPiece piece = new ArmorPiece(part, bend);

                if (SoftArmorPolicy.isSoft(alpha) && vertexConsumers instanceof VertexConsumerProvider.Immediate immediate)
                {
                    this.renderSoft(piece, matrices, immediate, entity, light, alpha, ui, limbs, armorItem, innerModel, itemStack);

                    return;
                }

                DyedColorComponent dyed = itemStack.get(DataComponentTypes.DYED_COLOR);
                if (dyed != null)
                {
                    int color = dyed.rgb();
                    float r = (float)(color >> 16 & 255) / 255.0F;
                    float g = (float)(color >> 8 & 255) / 255.0F;
                    float b = (float)(color & 255) / 255.0F;

                    this.renderArmorParts(piece, matrices, vertexConsumers, light, armorItem, innerModel, r, g, b, null);
                    this.renderArmorParts(piece, matrices, vertexConsumers, light, armorItem, innerModel, 1F, 1F, 1F, "overlay");
                }
                else
                {
                    this.renderArmorParts(piece, matrices, vertexConsumers, light, armorItem, innerModel, 1F, 1F, 1F, null);
                }

                ArmorTrim trim = itemStack.get(DataComponentTypes.TRIM);
                boolean hasGlint = itemStack.hasGlint();

                if (trim != null)
                {
                    /* The trim glint rides on the trim shells (union) instead of a second scaled
                     * part draw, which would desync from them and z-fight. The base armor keeps
                     * its own glint at scale 1. */
                    this.renderTrim(piece, armorItem.getMaterial(), matrices, vertexConsumers, light, trim, innerModel, hasGlint);
                }

                if (hasGlint)
                {
                    this.renderGlint(piece, matrices, vertexConsumers, light);
                }
            }
        }
    }

    private void renderSoft(ArmorPiece piece, MatrixStack matrices, VertexConsumerProvider.Immediate consumers, IEntity entity, int light, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs, ArmorItem armorItem, boolean innerModel, ItemStack itemStack)
    {
        List<SoftArmorPass.Surface> surfaces = new ArrayList<>();
        DyedColorComponent dyed = itemStack.get(DataComponentTypes.DYED_COLOR);
        ArmorTrim trim = itemStack.get(DataComponentTypes.TRIM);
        Sprite sprite = null;

        if (dyed != null)
        {
            int color = dyed.rgb();

            surfaces.add(new SoftArmorPass.Surface(this.getArmorTexture(armorItem, innerModel, null), (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F));
            surfaces.add(new SoftArmorPass.Surface(this.getArmorTexture(armorItem, innerModel, "overlay"), 1F, 1F, 1F));
        }
        else
        {
            surfaces.add(new SoftArmorPass.Surface(this.getArmorTexture(armorItem, innerModel, null), 1F, 1F, 1F));
        }

        if (trim != null)
        {
            sprite = this.armorTrimsAtlas.getSprite(innerModel ? trim.getLeggingsModelId(armorItem.getMaterial()) : trim.getGenericModelId(armorItem.getMaterial()));
        }

        if (SoftArmorDeferred.tryDefer(List.of(piece), matrices, new SoftArmorDeferred.Piece(entity, itemStack, light, alpha, ui, limbs, surfaces, sprite, trim, itemStack.hasGlint())))
        {
            return;
        }

        if (trim != null)
        {
            IrisArmorHooks.beginTrim(trim);
        }

        try
        {
            SoftArmorPass.render(piece, matrices, consumers, light, alpha, surfaces, sprite, itemStack.hasGlint());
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
    public void measure(MatrixStack matrices, IEntity entity, ArmorType type, String limb, List<GeometryPiece.Part> out)
    {
        ItemStack itemStack = entity.getEquipmentStack(type.slot);

        if (itemStack != null && itemStack.getItem() instanceof ArmorItem armorItem && armorItem.getSlotType() == type.slot)
        {
            DrawnParts.cuboids(out, limb, this.getRestPart(this.getModel(type.slot), type), matrices, (cuboid) -> this.colorOf(itemStack, armorItem, this.usesInnerModel(type.slot), cuboid));
        }
    }

    /** What is seen on a cube of a piece, without its trim. */
    private int colorOf(ItemStack stack, ArmorItem item, boolean leggings, ModelPart.Cuboid cuboid)
    {
        DyedColorComponent dyed = stack.get(DataComponentTypes.DYED_COLOR);
        Identifier base = this.getArmorTexture(item, leggings, null);

        return dyed == null ? AverageColors.cuboid(base, cuboid, Colors.WHITE) : AverageColors.together(
            new int[] {AverageColors.cuboid(base, cuboid, dyed.rgb()), AverageColors.cuboid(this.getArmorTexture(item, leggings, "overlay"), cuboid, Colors.WHITE)}, new float[] {1F, 1F}
        );
    }

    /** The part of a slot, where the slot of the model says and not where the game would pose it. */
    private ModelPart getRestPart(BipedEntityModel bipedModel, ArmorType type)
    {
        ModelPart part = this.getPart(bipedModel, type);

        part.pivotX = part.pivotY = part.pivotZ = 0F;
        part.pitch = part.yaw = part.roll = 0F;
        part.xScale = part.yScale = part.zScale = 1F;

        return part;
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

    private void renderArmorParts(ArmorPiece piece, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, ArmorItem item, boolean secondTextureLayer, float red, float green, float blue, String overlay)
    {
        VertexConsumer base = vertexConsumers.getBuffer(RenderLayer.getArmorCutoutNoCull(this.getArmorTexture(item, secondTextureLayer, overlay)));
        VertexConsumer vertexConsumer = new RecolorVertexConsumer(base, new Color(red, green, blue, 1F));

        piece.render(matrices, vertexConsumer, light, 1F);
    }

    /** Resolves the same vanilla trim sprite for sidecar geometry using a BOBJ VAO. */
    public Sprite getTrimSprite(ArmorItem item, ArmorTrim trim, boolean leggings)
    {
        return this.armorTrimsAtlas.getSprite(leggings ? trim.getLeggingsModelId(item.getMaterial()) : trim.getGenericModelId(item.getMaterial()));
    }

    private void renderTrim(ArmorPiece piece, RegistryEntry<ArmorMaterial> material, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, ArmorTrim trim, boolean leggings, boolean withGlint)
    {
        Sprite sprite = this.armorTrimsAtlas.getSprite(leggings ? trim.getLeggingsModelId(material) : trim.getGenericModelId(material));
        VertexConsumer trimConsumer = sprite.getTextureSpecificVertexConsumer(vertexConsumers.getBuffer(TexturedRenderLayers.getArmorTrims(trim.getPattern().value().decal())));
        VertexConsumer vertexConsumer = withGlint
            ? VertexConsumers.union(trimConsumer, vertexConsumers.getBuffer(RenderLayer.getArmorEntityGlint()))
            : trimConsumer;

        /* The scale is baked into the vertices: the draw is deferred, so a GL polygon offset
         * set here would not stick until the buffer is flushed. */
        IrisArmorHooks.beginTrim(trim);

        try
        {
            for (float scale : ArmorTrimShells.scales())
            {
                piece.render(matrices, vertexConsumer, light, scale);
            }
        }
        finally
        {
            IrisArmorHooks.endTrim();
        }
    }

    private void renderGlint(ArmorPiece piece, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light)
    {
        piece.render(matrices, vertexConsumers.getBuffer(RenderLayer.getArmorEntityGlint()), light, 1F);
    }

    private BipedEntityModel getModel(EquipmentSlot slot)
    {
        return this.usesInnerModel(slot) ? this.innerModel : this.outerModel;
    }

    private boolean usesInnerModel(EquipmentSlot slot)
    {
        return slot == EquipmentSlot.LEGS;
    }

    private Identifier getArmorTexture(ArmorItem item, boolean secondLayer, String overlay)
    {
        String materialName = item.getMaterial().getKey().map(k -> k.getValue().getPath()).orElse("unknown");
        String id = "textures/models/armor/" + materialName + "_layer_" + (secondLayer ? 2 : 1) + (overlay == null ? "" : "_" + overlay) + ".png";

        Identifier found = ARMOR_TEXTURE_CACHE.get(id);
        if (found == null)
        {
            found = Identifier.of("minecraft", id);
            ARMOR_TEXTURE_CACHE.put(id, found);
        }

        return found;
    }
}
