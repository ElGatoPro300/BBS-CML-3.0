package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.step.StepLiveHold;
import mchorse.bbs_mod.modifiers.trail.CopyLiveRenderer;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.selectors.ISelectorOwnerProvider;
import mchorse.bbs_mod.selectors.SelectorOwner;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.systems.RenderSystem;

public class MorphRenderer
{
    private static boolean hidePlayerForFilm;

    /**
     * Film editor session flag: when true, skip vanilla player body if the
     * active morph is a non-player {@link MobForm}.
     */
    public static void setHidePlayerForFilm(boolean hide)
    {
        hidePlayerForFilm = hide;
    }

    public static boolean isHidePlayerForFilm()
    {
        return hidePlayerForFilm;
    }

    public static boolean renderPlayer(AbstractClientPlayerEntity player, LivingEntityRenderState state, float g, MatrixStack matrixStack, VertexConsumerProvider vertexConsumerProvider, int i)
    {
        if (hidePlayerForFilm)
        {
            if (FormUtilsClient.getCurrentForm() instanceof MobForm form && !form.isPlayer())
            {
                return true;
            }
        }

        Morph morph = Morph.getMorph(player);

        if (morph != null && morph.getForm() != null)
        {
            if (canRender())
            {
                try (WorldRenderScope scope = new WorldRenderScope(); RenderPassState.Depth depth = new RenderPassState.Depth())
                {
                    depth.prepare();

                    float bodyYaw = state.bodyYaw;
                    int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(player.hurtTime > 0 || player.deathTime > 0));

                    IEntity target = RenderSystem.outputColorTextureOverride == null
                        ? morph.entity : new InventoryMorphEntity(morph.entity, state);

                    /* The modifiers of a live form run on the clock of the entity, as the Step and the Trail do */
                    LiveModifierClock.set(player.age + g);

                    /* A Step Interpolation holds the drawn position and angles: the copies of a Trail follow the held movement */
                    StepLiveHold.Plan plan = StepLiveHold.plan(morph.getForm(), player, g);

                    CopyLiveRenderer.renderCopies(morph.getForm(), new FormRenderingContext()
                        .set(FormRenderType.ENTITY, target, matrixStack, i, overlay, g)
                        .camera(MinecraftClient.getInstance().gameRenderer.getCamera()), player, matrixStack, g, plan);

                    /* The entity is put back after the draw */
                    StepLiveHold.Frame held = plan == null ? null : plan.begin();

                    try
                    {
                        if (held != null)
                        {
                            bodyYaw = Lerps.lerp(player.lastBodyYaw, player.bodyYaw, g);
                        }

                        matrixStack.push();

                        try
                        {
                            if (held != null)
                            {
                                matrixStack.translate(held.dx, held.dy, held.dz);
                            }

                            matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));

                            /* The inventory draws the same form in another pose */
                            if (target == morph.entity && !morph.entity.isRenderingInUI())
                            {
                                LiveMotion.begin(morph.getForm(), player, g, held, bodyYaw);
                            }

                            FormUtilsClient.render(morph.getForm(), new FormRenderingContext()
                                .set(FormRenderType.ENTITY, target, matrixStack, i, overlay, held == null ? g : held.partial)
                                .camera(MinecraftClient.getInstance().gameRenderer.getCamera())
                                .stepGroups(plan == null ? null : plan.stepGroups()));
                        }
                        finally
                        {
                            matrixStack.pop();
                        }
                    }
                    finally
                    {
                        MotionBakes.end(morph.getForm());
                        LiveModifierClock.clear();

                        if (held != null)
                        {
                            held.restore();
                        }
                    }
                }
            }

            return true;
        }

        return false;
    }

    private static boolean canRender()
    {
        UIBaseMenu menu = UIScreen.getCurrentMenu();
        
        if (menu instanceof UIDashboard dashboard)
        {
            UIDashboardPanel panel = dashboard.getPanels().panel;

            if (panel instanceof UIMorphingPanel morphingPanel)
            {
                return !morphingPanel.palette.editor.isEditing();
            }
        }

        return true;
    }

    public static boolean renderLivingEntity(LivingEntity livingEntity, float f, float g, MatrixStack matrixStack, VertexConsumerProvider vertexConsumerProvider, int i, int o)
    {
        if (!(livingEntity instanceof ISelectorOwnerProvider))
        {
            return false;
        }

        SelectorOwner owner = ((ISelectorOwnerProvider) livingEntity).getOwner();

        owner.check();

        Form form = owner.getForm();

        if (form != null)
        {
            try (RenderPassState.Depth depth = new RenderPassState.Depth())
            {
                depth.prepare();

                float bodyYaw = f;

                /* The modifiers of a live form run on the clock of the entity, as the Step and the Trail do */
                LiveModifierClock.set(livingEntity.age + g);

                /* A Step Interpolation holds the drawn position and angles: the copies of a Trail follow the held movement */
                StepLiveHold.Plan plan = StepLiveHold.plan(form, livingEntity, g);

                CopyLiveRenderer.renderCopies(form, new FormRenderingContext()
                    .set(FormRenderType.ENTITY, owner.entity, matrixStack, i, o, g)
                    .camera(MinecraftClient.getInstance().gameRenderer.getCamera()), livingEntity, matrixStack, g, plan);

                /* The entity is put back after the draw */
                StepLiveHold.Frame held = plan == null ? null : plan.begin();

                try
                {
                    if (held != null)
                    {
                        bodyYaw = Lerps.lerp(livingEntity.lastBodyYaw, livingEntity.bodyYaw, g);
                    }

                    matrixStack.push();

                    if (held != null)
                    {
                        matrixStack.translate(held.dx, held.dy, held.dz);
                    }

                    matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));

                    LiveMotion.begin(form, livingEntity, g, held, bodyYaw);
                    FormUtilsClient.render(form, new FormRenderingContext()
                        .set(FormRenderType.ENTITY, owner.entity, matrixStack, i, o, held == null ? g : held.partial)
                        .camera(MinecraftClient.getInstance().gameRenderer.getCamera())
                        .stepGroups(plan == null ? null : plan.stepGroups()));

                    matrixStack.pop();
                }
                finally
                {
                    MotionBakes.end(form);
                    LiveModifierClock.clear();

                    if (held != null)
                    {
                        held.restore();
                    }
                }
            }

            return true;
        }

        return false;
    }
}
