package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.client.render.DeferredWorldDraws;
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

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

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

    public static boolean renderPlayer(AbstractClientPlayer player, LivingEntityRenderState state, float g, PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i)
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
                /* Captured now: the inventory override only applies while the GUI submits this player. */
                boolean inventory = RenderSystem.outputColorTextureOverride != null;

                /* Forms draw immediately, which must happen inside the main pass since 26.2. */
                DeferredWorldDraws.run(matrixStack, (stack) -> renderPlayerMorph(player, morph, state, stack, i, g, inventory));
            }

            return true;
        }

        return false;
    }

    private static void renderPlayerMorph(AbstractClientPlayer player, Morph morph, LivingEntityRenderState state, PoseStack matrixStack, int light, float transition, boolean inventory)
    {
        try (WorldRenderScope scope = new WorldRenderScope(); RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            depth.prepare();

            float bodyYaw = state.bodyRot;
            int overlay = OverlayTexture.pack(OverlayTexture.u(0F), OverlayTexture.v(player.hurtTime > 0 || player.deathTime > 0));
            IEntity target = inventory ? new InventoryMorphEntity(morph.entity, state) : morph.entity;

            /* The modifiers of a live form run on the clock of the entity, as the Step and the Trail do */
            LiveModifierClock.set(player.tickCount + transition);

            /* A Step Interpolation holds the drawn position and angles: the copies of a Trail follow the held movement */
            StepLiveHold.Plan plan = StepLiveHold.plan(morph.getForm(), player, transition);

            CopyLiveRenderer.renderCopies(morph.getForm(), new FormRenderingContext()
                .set(FormRenderType.ENTITY, target, matrixStack, light, overlay, transition)
                .camera(Minecraft.getInstance().gameRenderer.getMainCamera()), player, matrixStack, transition, plan);

            /* The entity is put back after the draw */
            StepLiveHold.Frame held = plan == null ? null : plan.begin();

            try
            {
                if (held != null)
                {
                    bodyYaw = Lerps.lerp(player.yBodyRotO, player.yBodyRot, transition);
                }

                matrixStack.pushPose();

                try
                {
                    if (held != null)
                    {
                        matrixStack.translate(held.dx, held.dy, held.dz);
                    }

                    matrixStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));

                    /* The inventory draws the same form in another pose */
                    if (target == morph.entity && !morph.entity.isRenderingInUI())
                    {
                        LiveMotion.begin(morph.getForm(), player, transition, held, bodyYaw);
                    }

                    FormUtilsClient.render(morph.getForm(), new FormRenderingContext()
                        .set(FormRenderType.ENTITY, target, matrixStack, light, overlay, held == null ? transition : held.partial)
                        .camera(Minecraft.getInstance().gameRenderer.getMainCamera())
                        .stepGroups(plan == null ? null : plan.stepGroups()));
                }
                finally
                {
                    matrixStack.popPose();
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

    public static boolean renderLivingEntity(LivingEntity livingEntity, float f, float g, PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i, int o)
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
            /* Forms draw immediately, which must happen inside the main pass since 26.2. */
            DeferredWorldDraws.run(matrixStack, (stack) ->
            {
                try (RenderPassState.Depth depth = new RenderPassState.Depth())
                {
                    depth.prepare();

                    float bodyYaw = f;

                    /* The modifiers of a live form run on the clock of the entity, as the Step and the Trail do */
                    LiveModifierClock.set(livingEntity.tickCount + g);

                    /* A Step Interpolation holds the drawn position and angles: the copies of a Trail follow the held movement */
                    StepLiveHold.Plan plan = StepLiveHold.plan(form, livingEntity, g);

                    CopyLiveRenderer.renderCopies(form, new FormRenderingContext()
                        .set(FormRenderType.ENTITY, owner.entity, stack, i, o, g)
                        .camera(Minecraft.getInstance().gameRenderer.getMainCamera()), livingEntity, stack, g, plan);

                    /* The entity is put back after the draw */
                    StepLiveHold.Frame held = plan == null ? null : plan.begin();

                    try
                    {
                        if (held != null)
                        {
                            bodyYaw = Lerps.lerp(livingEntity.yBodyRotO, livingEntity.yBodyRot, g);
                        }

                        stack.pushPose();

                        if (held != null)
                        {
                            stack.translate(held.dx, held.dy, held.dz);
                        }

                        stack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));

                        LiveMotion.begin(form, livingEntity, g, held, bodyYaw);
                        FormUtilsClient.render(form, new FormRenderingContext()
                            .set(FormRenderType.ENTITY, owner.entity, stack, i, o, held == null ? g : held.partial)
                            .camera(Minecraft.getInstance().gameRenderer.getMainCamera())
                            .stepGroups(plan == null ? null : plan.stepGroups()));

                        stack.popPose();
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
            });

            return true;
        }

        return false;
    }
}
