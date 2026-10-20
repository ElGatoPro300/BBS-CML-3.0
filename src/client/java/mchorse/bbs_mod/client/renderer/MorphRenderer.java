package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.client.render.DeferredWorldDraws;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.OffscreenTarget;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.selectors.ISelectorOwnerProvider;
import mchorse.bbs_mod.selectors.SelectorOwner;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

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
                /* GUI entity pictures include creative inventory and embedded previews. */
                IEntity entity = OffscreenTarget.current() != null ? new InventoryMorphEntity(morph.entity, state) : morph.entity;
                float bodyYaw = state.bodyRot;

                /* Forms draw immediately, which must happen inside the main pass since 26.2. */
                DeferredWorldDraws.run(matrixStack, (stack) -> renderPlayerMorph(player, morph, entity, bodyYaw, stack, i, g));
            }

            return true;
        }

        return false;
    }

    private static void renderPlayerMorph(AbstractClientPlayer player, Morph morph, IEntity entity, float bodyYaw, PoseStack matrixStack, int light, float transition)
    {
        try (WorldRenderScope scope = new WorldRenderScope())
        {
            GlStateManager._enableDepthTest();

            int overlay = OverlayTexture.pack(OverlayTexture.u(0F), OverlayTexture.v(player.hurtTime > 0 || player.deathTime > 0));

            matrixStack.pushPose();
            try
            {
                matrixStack.rotate(Axis.YP.rotationDegrees(-bodyYaw));
                FormUtilsClient.render(morph.getForm(), new FormRenderingContext()
                    .set(FormRenderType.ENTITY, entity, matrixStack, light, overlay, transition)
                    .camera(Minecraft.getInstance().gameRenderer.mainCamera()));
            }
            finally
            {
                matrixStack.popPose();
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
                GlStateManager._enableDepthTest();

                stack.pushPose();
                stack.rotate(Axis.YP.rotationDegrees(-f));

                FormUtilsClient.render(form, new FormRenderingContext()
                    .set(FormRenderType.ENTITY, owner.entity, stack, i, o, g)
                    .camera(Minecraft.getInstance().gameRenderer.mainCamera()));

                stack.popPose();

                GlStateManager._disableDepthTest();
            });

            return true;
        }

        return false;
    }
}
