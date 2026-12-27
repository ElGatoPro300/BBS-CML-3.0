package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.rendering.armor.ArmorPiece;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.ElytraEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.ElytraFlightController;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

import java.util.List;

/** Scoped vanilla wing pass, attached to the model's existing chest armor slot. */
public final class ElytraRenderer
{
    private static final Identifier TEXTURE = Identifier.ofVanilla("textures/entity/equipment/wings/elytra.png");

    /** How far behind the body they hang, in blocks. */
    private static final double BACK = 0.125D;

    private final ModelPart root = ElytraEntityModel.getTexturedModelData().createModel();
    private final ElytraEntityModel model = new ElytraEntityModel(this.root);
    private final BipedEntityRenderState state = new BipedEntityRenderState();
    private PlayerAnimationEntity entity;
    private ElytraFlightController flight;
    private int lastAge = Integer.MIN_VALUE;

    /** @param alpha the opacity of the form; a soft form queues the wings per cube */
    public void render(MatrixStack matrices, VertexConsumerProvider consumers, IEntity target, int light, float transition, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs)
    {
        ItemStack stack = target.getEquipmentStack(EquipmentSlot.CHEST);

        if (!stack.isOf(Items.ELYTRA) || target.getWorld() == null)
        {
            return;
        }

        if (this.entity == null || this.entity.getEntityWorld() != target.getWorld())
        {
            this.entity = new PlayerAnimationEntity(target);
            this.lastAge = Integer.MIN_VALUE;
        }

        this.entity.prepare(target);

        if (this.lastAge == Integer.MIN_VALUE || target.getAge() < this.lastAge || target.getAge() > this.lastAge + 1)
        {
            this.flight = new ElytraFlightController(this.entity);
        }

        if (this.lastAge != target.getAge())
        {
            this.flight.update();
        }
        this.lastAge = target.getAge();
        this.state.isInSneakingPose = this.entity.isSneaking();
        this.state.leftWingPitch = this.flight.leftWingPitch(transition);
        this.state.leftWingYaw = this.flight.leftWingYaw(transition);
        this.state.leftWingRoll = this.flight.leftWingRoll(transition);
        this.model.setAngles(this.state);
        if (!SoftArmorPolicy.isVisible(alpha))
        {
            return;
        }

        matrices.push();

        try
        {
            matrices.translate(0D, 0D, BACK);

            if (SoftArmorPolicy.isSoft(alpha) && SoftArmorDeferred.tryDefer(List.of(new ArmorPiece(this.root, null)), matrices, new SoftArmorDeferred.Piece(target, stack, light, alpha, ui, limbs, List.of(new SoftArmorPass.Surface(this.getTexture(target), 1F, 1F, 1F)), null, null, stack.hasGlint())))
            {
                return;
            }

            VertexConsumer vertices = ItemRenderer.getItemGlintConsumer(consumers, RenderLayers.armorCutoutNoCull(this.getTexture(target)), false, stack.hasGlint());

            this.model.render(matrices, vertices, light, OverlayTexture.DEFAULT_UV);
        }
        finally
        {
            matrices.pop();
        }
    }

    /** Adds the wings as they were drawn last, for the geometry modifiers; the stack is placed as for their draw. */
    public void measure(MatrixStack matrices, IEntity target, String limb, List<GeometryPiece.Part> out)
    {
        matrices.push();
        matrices.translate(0D, 0D, BACK);
        DrawnParts.cuboids(out, limb, this.root, matrices, (cuboid) -> AverageColors.cuboid(this.getTexture(target), cuboid, Colors.WHITE));
        matrices.pop();
    }

    private Identifier getTexture(IEntity target)
    {
        if (target instanceof MCEntity entity && entity.getMcEntity() instanceof AbstractClientPlayerEntity player)
        {
            Identifier wings = player.getSkin().elytra() == null ? null : player.getSkin().elytra().texturePath();
            Identifier cape = player.getSkin().cape() == null ? null : player.getSkin().cape().texturePath();

            if (wings != null)
            {
                return wings;
            }

            if (cape != null && player.isModelPartVisible(PlayerModelPart.CAPE))
            {
                return cape;
            }
        }

        return TEXTURE;
    }
}
