package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.rendering.armor.ArmorPiece;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ElytraAnimationState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.List;

/** Scoped vanilla wing pass, attached to the model's existing chest armor slot. */
public final class ElytraRenderer
{
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/equipment/wings/elytra.png");

    /** How far behind the body they hang, in blocks. */
    private static final double BACK = 0.125D;

    private final ModelPart root = ElytraModel.createLayer().bakeRoot();
    private final ElytraModel model = new ElytraModel(this.root);
    private final HumanoidRenderState state = new HumanoidRenderState();
    private PlayerAnimationEntity entity;
    private ElytraAnimationState flight;
    private int lastAge = Integer.MIN_VALUE;

    /** @param alpha the opacity of the form; a soft form queues the wings per cube */
    public void render(PoseStack matrices, MultiBufferSource consumers, IEntity target, int light, float transition, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs)
    {
        ItemStack stack = target.getEquipmentStack(EquipmentSlot.CHEST);

        if (!stack.is(Items.ELYTRA) || target.getWorld() == null)
        {
            return;
        }

        if (this.entity == null || this.entity.level() != target.getWorld())
        {
            this.entity = new PlayerAnimationEntity(target);
            this.lastAge = Integer.MIN_VALUE;
        }

        this.entity.prepare(target);

        if (this.lastAge == Integer.MIN_VALUE || target.getAge() < this.lastAge || target.getAge() > this.lastAge + 1)
        {
            this.flight = new ElytraAnimationState(this.entity);
        }

        if (this.lastAge != target.getAge())
        {
            this.flight.tick();
        }
        this.lastAge = target.getAge();
        this.state.isCrouching = this.entity.isShiftKeyDown();
        this.state.elytraRotX = this.flight.getRotX(transition);
        this.state.elytraRotY = this.flight.getRotY(transition);
        this.state.elytraRotZ = this.flight.getRotZ(transition);
        this.model.setupAnim(this.state);
        if (!SoftArmorPolicy.isVisible(alpha))
        {
            return;
        }

        matrices.pushPose();

        try
        {
            matrices.translate(0D, 0D, BACK);

            if (SoftArmorPolicy.isSoft(alpha) && SoftArmorDeferred.tryDefer(List.of(new ArmorPiece(this.root, null)), matrices, new SoftArmorDeferred.Piece(target, stack, light, alpha, ui, limbs, List.of(new SoftArmorPass.Surface(this.getTexture(target), 1F, 1F, 1F)), null, null, stack.hasFoil())))
            {
                return;
            }

            VertexConsumer vertices = consumers.getBuffer(RenderTypes.armorCutoutNoCull(this.getTexture(target)));

            this.model.renderToBuffer(matrices, vertices, light, OverlayTexture.NO_OVERLAY, -1);

            if (stack.hasFoil())
            {
                this.model.renderToBuffer(matrices, consumers.getBuffer(RenderTypes.armorCutoutNoCullGlint(this.getTexture(target))), light, OverlayTexture.NO_OVERLAY, -1);
            }
        }
        finally
        {
            matrices.popPose();
        }
    }

    /** Adds the wings as they were drawn last, for the geometry modifiers; the stack is placed as for their draw. */
    public void measure(PoseStack matrices, IEntity target, String limb, List<GeometryPiece.Part> out)
    {
        matrices.pushPose();
        matrices.translate(0D, 0D, BACK);
        DrawnParts.cuboids(out, limb, this.root, matrices, (cuboid) -> AverageColors.cuboid(this.getTexture(target), cuboid, Colors.WHITE));
        matrices.popPose();
    }

    private Identifier getTexture(IEntity target)
    {
        if (target instanceof MCEntity entity && entity.getMcEntity() instanceof AbstractClientPlayer player)
        {
            Identifier wings = player.getSkin().elytra() == null ? null : player.getSkin().elytra().texturePath();
            Identifier cape = player.getSkin().cape() == null ? null : player.getSkin().cape().texturePath();

            if (wings != null)
            {
                return wings;
            }

            if (cape != null && player.isModelPartShown(PlayerModelPart.CAPE))
            {
                return cape;
            }
        }

        return TEXTURE;
    }
}
