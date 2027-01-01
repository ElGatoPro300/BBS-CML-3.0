package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.render.ItemRenderHelper;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.rendering.armor.HeadItemSpace;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.SkullBlock;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * What a model form wears in the head slot that is not armor: mob and player
 * skulls, and any other item or block, as the head feature of a vanilla living
 * entity renderer. It is drawn live, like held items, on the matrix of the head
 * bone of the model.
 */
public final class HeadSlotRenderer
{
    /** A skull, in the space it is given to the game in to draw it. */
    private static final AABB SKULL = new AABB(0.25D, 0D, 0.25D, 0.5D, 0.5D, 0.5D);

    private final MatrixCache bones;
    private final ModelFormGeometry geometry;
    private PlayerAnimationEntity itemEntity;
    private final Map<ResolvableProfile, Supplier<PlayerSkin>> skins = new WeakHashMap<>();
    private final Map<SkullBlock.Type, SkullModelBase> skullModels = new HashMap<>();

    public HeadSlotRenderer(MatrixCache bones, ModelFormGeometry geometry)
    {
        this.bones = bones;
        this.geometry = geometry;
    }

    public void render(IEntity target, ModelInstance model, PoseStack stack, Color color, boolean ui, int overlay, int light)
    {
        ItemStack itemStack = target.getEquipmentStack(EquipmentSlot.HEAD);

        if (itemStack == null || itemStack.isEmpty() || this.isHeadArmor(itemStack))
        {
            return;
        }

        String head = this.headBone(model);

        if (head == null)
        {
            return;
        }

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        stack.pushPose();

        GeometryStream stream = this.geometry.shape(stack, head, this.bones.get(head).attachment(), null);

        this.placeOnHead(stack, head);

        consumers.deforming(stream, () -> SoftItemDraw.run(target, itemStack, color.a, ui, stack, (placed) -> GlintLayers.fadedBy(color.a, () ->
        {
            CustomVertexConsumerProvider.hijackVertexFormat((l) -> GlStateManager._enableBlend());

            try
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(color));

                if (itemStack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof AbstractSkullBlock skull)
                {
                    this.renderSkull(target, itemStack, skull, placed, consumers, light);
                }
                else
                {
                    this.renderItem(target, model, itemStack, placed, consumers, light, overlay);
                }

                consumers.endBatch();
            }
            finally
            {
                consumers.setSubstitute(null);
                CustomVertexConsumerProvider.clearRunnables();
            }
        })));

        stack.popPose();
        GlStateManager._enableDepthTest();
    }

    /**
     * An active spyglass is drawn at the eye on the head bone, following the look pitch, instead of in the hand: the
     * arm is posed to the eye, so a hand-parented spyglass would slide through it.
     *
     * @return whether it was drawn; {@code false} leaves it to the held item pass
     */
    public boolean renderSpyglass(IEntity target, ModelInstance model, PoseStack stack, EquipmentSlot slot, ItemStack itemStack, Color color, boolean ui, int overlay, int light)
    {
        if (!this.showsSpyglass(target, model, slot, itemStack))
        {
            return false;
        }

        String head = this.headBone(model);
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        stack.pushPose();

        GeometryStream stream = this.geometry.shape(stack, head, this.bones.get(head).attachment(), null);

        this.placeSpyglass(stack, head, target, slot);

        consumers.deforming(stream, () -> SoftItemDraw.run(target, itemStack, color.a, ui, stack, (placed) ->
        {
            CustomVertexConsumerProvider.hijackVertexFormat((l) -> GlStateManager._enableBlend());

            try
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(color));
                this.drawItem(target, model, itemStack, placed, consumers, light, overlay);
                consumers.endBatch();
            }
            finally
            {
                consumers.setSubstitute(null);
                CustomVertexConsumerProvider.clearRunnables();
            }
        }));

        stack.popPose();
        GlStateManager._enableDepthTest();

        return true;
    }

    /** Whether what is held in a hand is a spyglass in use, which is drawn at the eye. */
    boolean showsSpyglass(IEntity target, ModelInstance model, EquipmentSlot slot, ItemStack itemStack)
    {
        PlayerAnimationState state = target.getPlayerAnimationState();

        return itemStack.is(Items.SPYGLASS) && state.has(PlayerAnimationState.USING_ITEM) && state.has(PlayerAnimationState.USING_OFFHAND) == (slot == EquipmentSlot.OFFHAND)
            && PlayerAnimationAdapter.getUseAction(target) == ItemUseAnimation.SPYGLASS && target.getHandSwingProgress(0F) == 0F && this.headBone(model) != null;
    }

    private void placeSpyglass(PoseStack stack, String head, IEntity target, EquipmentSlot slot)
    {
        float transition = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float pitch = Mth.lerp(transition, target.getPrevPitch(), target.getPitch());
        boolean leftArm = target.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED) != (slot == EquipmentSlot.OFFHAND);

        MatrixStackUtils.multiply(stack, this.bones.get(head).attachment());
        /* The bone is pitched by the real look pitch; the spyglass follows it only inside the vanilla limits. */
        stack.mulPose(Axis.XP.rotationDegrees(HeadItemSpace.clampSpyglassPitch(pitch) - pitch));
        stack.translate(0F, HeadItemSpace.SPYGLASS_EYE_Y, 0F);
        stack.scale(HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE);
        stack.translate(leftArm ? HeadItemSpace.SPYGLASS_ARM_BIAS : -HeadItemSpace.SPYGLASS_ARM_BIAS, HeadItemSpace.SPYGLASS_LIFT, 0F);
        stack.mulPose(Axis.ZP.rotationDegrees(180F));
    }

    private void placeOnHead(PoseStack stack, String head)
    {
        MatrixStackUtils.multiply(stack, this.bones.get(head).attachment());
        /* The bone matrix is in the attachment space of the cubic model, the same one armor corrects. */
        stack.mulPose(Axis.XP.rotationDegrees(180F));
    }

    private void placeSkull(PoseStack stack)
    {
        stack.scale(HeadItemSpace.SKULL_SCALE, -HeadItemSpace.SKULL_SCALE, -HeadItemSpace.SKULL_SCALE);
        stack.translate(HeadItemSpace.SKULL_OFFSET, 0F, HeadItemSpace.SKULL_OFFSET);
    }

    private void placeItem(PoseStack stack)
    {
        stack.translate(0F, HeadItemSpace.ITEM_LIFT, 0F);
        stack.scale(HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE);
    }

    /** Adds what is drawn on the head, when it goes with a limb, for the geometry modifiers. */
    void measure(IEntity target, ModelInstance model, String limb, List<GeometryPiece.Part> out)
    {
        String head = this.headBone(model);

        if (head == null || !LimbGeometrySource.limbOf(model, head).equals(limb))
        {
            return;
        }

        ItemStack worn = target.getEquipmentStack(EquipmentSlot.HEAD);

        if (worn != null && !worn.isEmpty() && !this.isHeadArmor(worn))
        {
            PoseStack stack = new PoseStack();

            this.placeOnHead(stack, head);

            if (worn.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof AbstractSkullBlock)
            {
                this.placeSkull(stack);
                DrawnParts.add(out, limb, SKULL, stack.last().pose());
            }
            else
            {
                this.placeItem(stack);
                DrawnParts.item(out, limb, worn, target.getWorld(), this.itemEntity(target), ItemDisplayContext.HEAD, false, stack);
            }
        }

        for (EquipmentSlot slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND))
        {
            ItemStack held = target.getEquipmentStack(slot);

            if (held != null && this.showsSpyglass(target, model, slot, held))
            {
                PoseStack stack = new PoseStack();

                this.placeSpyglass(stack, head, target, slot);
                DrawnParts.item(out, limb, held, target.getWorld(), this.itemEntity(target), ItemDisplayContext.HEAD, false, stack);
            }
        }
    }

    /** Armor in the head slot is drawn by the armor pass. */
    private boolean isHeadArmor(ItemStack stack)
    {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);

        return equippable != null && equippable.slot() == EquipmentSlot.HEAD;
    }

    /** @return the bone that carries what is on the head, or {@code null} when the model has none */
    private String headBone(ModelInstance model)
    {
        if (this.bones.get(model.getHeadBone()).attachment() != null)
        {
            return model.getHeadBone();
        }

        ArmorSlot helmet = model.armorSlots.get(ArmorType.HELMET);

        return helmet != null && this.bones.get(helmet.group).attachment() != null ? helmet.group : null;
    }

    private void renderItem(IEntity target, ModelInstance model, ItemStack itemStack, PoseStack stack, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        this.placeItem(stack);
        this.drawItem(target, model, itemStack, stack, consumers, light, overlay);
    }

    /** Draws the item with the head transformation mode at the current placement. */
    private void drawItem(IEntity target, ModelInstance model, ItemStack itemStack, PoseStack stack, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        LivingEntity entity = this.itemEntity(target);

        /* Sodium + color consumer quirk: some items need a zero-size oak button first. */
        if (model.model instanceof BOBJModel)
        {
            stack.pushPose();
            stack.scale(0F, 0F, 0F);
            ItemRenderHelper.renderItem(new ItemStack(Items.OAK_BUTTON), ItemDisplayContext.HEAD, stack, light, overlay, target.getWorld(), null, true);
            consumers.endBatch();
            stack.popPose();
        }

        ItemRenderHelper.renderItem(itemStack, ItemDisplayContext.HEAD, stack, light, overlay, target.getWorld(), null, true);
    }

    private void renderSkull(IEntity target, ItemStack itemStack, AbstractSkullBlock skull, PoseStack stack, CustomVertexConsumerProvider consumers, int light)
    {
        SkullBlock.Type type = skull.getType();
        SkullModelBase skullModel = this.skullModel(type);

        if (skullModel == null)
        {
            return;
        }

        float transition = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        ResolvableProfile profile = itemStack.get(DataComponents.PROFILE);
        RenderType layer;

        if (profile != null && type == SkullBlock.Types.PLAYER)
        {
            PlayerSkin skin = this.skins.computeIfAbsent(profile, (key) -> Minecraft.getInstance().getSkinManager().createLookup(key.partialProfile(), false)).get().with(profile.skinPatch());
            layer = SkullBlockRenderer.getPlayerSkinRenderType(skin.body().texturePath());
        }
        else
        {
            layer = SkullBlockRenderer.getSkullRenderType(type, null);
        }

        this.placeSkull(stack);

        FormRenderCommands.get().render(queue -> SkullBlockRenderer.submitSkull(null, HeadItemSpace.SKULL_YAW, this.skullAnimation(target, transition), stack, queue, light, skullModel, layer, 0, null));
    }

    /** The limb animation the vanilla head feature feeds a dragon or piglin skull, from the vehicle when it is a living one. */
    private float skullAnimation(IEntity target, float transition)
    {
        if (target instanceof MCEntity mc && mc.getMcEntity() instanceof LivingEntity living)
        {
            LivingEntity source = living.getVehicle() instanceof LivingEntity vehicle ? vehicle : living;

            return source.walkAnimation.position(transition);
        }

        return target.getLimbPos(transition);
    }

    private LivingEntity itemEntity(IEntity target)
    {
        if (target.getWorld() == null)
        {
            return null;
        }

        if (this.itemEntity == null || this.itemEntity.level() != target.getWorld())
        {
            this.itemEntity = new PlayerAnimationEntity(target);
        }

        this.itemEntity.prepare(target);

        return this.itemEntity;
    }

    private SkullModelBase skullModel(SkullBlock.Type type)
    {
        return this.skullModels.computeIfAbsent(type, (key) -> SkullBlockRenderer.createModel(Minecraft.getInstance().getEntityModels(), key));
    }
}
