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
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.rendering.armor.HeadItemSpace;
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

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import java.util.HashMap;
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
    private final MatrixCache bones;
    private PlayerAnimationEntity itemEntity;
    private final Map<ResolvableProfile, Supplier<PlayerSkin>> skins = new WeakHashMap<>();
    private final Map<SkullBlock.Type, SkullModelBase> skullModels = new HashMap<>();

    public HeadSlotRenderer(MatrixCache bones)
    {
        this.bones = bones;
    }

    public void render(IEntity target, ModelInstance model, PoseStack stack, Color color, boolean ui, int overlay, int light)
    {
        ItemStack itemStack = target.getEquipmentStack(EquipmentSlot.HEAD);

        if (itemStack == null || itemStack.isEmpty() || this.isHeadArmor(itemStack))
        {
            return;
        }

        Matrix4f matrix = this.headMatrix(model);

        if (matrix == null)
        {
            return;
        }

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        stack.pushPose();
        MatrixStackUtils.multiply(stack, matrix);
        /* The bone matrix is in the attachment space of the cubic model, the same one armor corrects. */
        stack.rotate(Axis.XP.rotationDegrees(180F));

        SoftItemDraw.run(target, itemStack, color.a, ui, stack, (placed) ->
        {
            CustomVertexConsumerProvider.hijackVertexFormat((l) -> GlStateManager._enableBlend(0));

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
        });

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
        PlayerAnimationState state = target.getPlayerAnimationState();
        boolean offHand = slot == EquipmentSlot.OFFHAND;

        if (!itemStack.is(Items.SPYGLASS) || !state.has(PlayerAnimationState.USING_ITEM) || state.has(PlayerAnimationState.USING_OFFHAND) != offHand
            || PlayerAnimationAdapter.getUseAction(target) != ItemUseAnimation.SPYGLASS || target.getHandSwingProgress(0F) != 0F)
        {
            return false;
        }

        Matrix4f matrix = this.headMatrix(model);

        if (matrix == null)
        {
            return false;
        }

        float transition = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float pitch = Mth.lerp(transition, target.getPrevPitch(), target.getPitch());
        boolean leftArm = state.has(PlayerAnimationState.LEFT_HANDED) != offHand;
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        stack.pushPose();
        MatrixStackUtils.multiply(stack, matrix);
        /* The bone is pitched by the real look pitch; the spyglass follows it only inside the vanilla limits. */
        stack.rotate(Axis.XP.rotationDegrees(HeadItemSpace.clampSpyglassPitch(pitch) - pitch));
        stack.translate(0F, HeadItemSpace.SPYGLASS_EYE_Y, 0F);
        stack.scale(HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE);
        stack.translate(leftArm ? HeadItemSpace.SPYGLASS_ARM_BIAS : -HeadItemSpace.SPYGLASS_ARM_BIAS, HeadItemSpace.SPYGLASS_LIFT, 0F);
        stack.rotate(Axis.ZP.rotationDegrees(180F));

        SoftItemDraw.run(target, itemStack, color.a, ui, stack, (placed) ->
        {
            CustomVertexConsumerProvider.hijackVertexFormat((l) -> GlStateManager._enableBlend(0));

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
        });

        stack.popPose();
        GlStateManager._enableDepthTest();

        return true;
    }

    /** Armor in the head slot is drawn by the armor pass. */
    private boolean isHeadArmor(ItemStack stack)
    {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);

        return equippable != null && equippable.slot() == EquipmentSlot.HEAD;
    }

    private Matrix4f headMatrix(ModelInstance model)
    {
        Matrix4f matrix = this.bones.get(model.getHeadBone()).attachment();

        if (matrix == null)
        {
            ArmorSlot helmet = model.armorSlots.get(ArmorType.HELMET);

            if (helmet != null)
            {
                matrix = this.bones.get(helmet.group).attachment();
            }
        }

        return matrix;
    }

    private void renderItem(IEntity target, ModelInstance model, ItemStack itemStack, PoseStack stack, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        stack.translate(0F, HeadItemSpace.ITEM_LIFT, 0F);
        stack.scale(HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE, -HeadItemSpace.ITEM_SCALE);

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

        /* Skull models now submit in the same centered head space as the vanilla head layer. */
        stack.scale(HeadItemSpace.SKULL_SCALE, HeadItemSpace.SKULL_SCALE, HeadItemSpace.SKULL_SCALE);

        FormRenderCommands.get().render(queue -> SkullBlockRenderer.submitSkull(this.skullAnimation(target, transition), stack, queue, light, skullModel, layer, 0, null));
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
