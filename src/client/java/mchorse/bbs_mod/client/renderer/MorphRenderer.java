package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.selectors.ISelectorOwnerProvider;
import mchorse.bbs_mod.selectors.SelectorOwner;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.opengl.GlStateManager;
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
                try (WorldRenderScope scope = new WorldRenderScope())
                {
                    GlStateManager._enableDepthTest();

                    float bodyYaw = state.bodyYaw;
                    int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(player.hurtTime > 0 || player.deathTime > 0));

                    matrixStack.push();
                    try
                    {
                        matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));
                        FormUtilsClient.render(morph.getForm(), new FormRenderingContext()
                            .set(FormRenderType.ENTITY, RenderSystem.outputColorTextureOverride == null
                                ? morph.entity : new InventoryMorphEntity(morph.entity, state), matrixStack, i, overlay, g)
                            .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));
                    }
                    finally
                    {
                        matrixStack.pop();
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
            GlStateManager._enableDepthTest();

            float bodyYaw = f;

            matrixStack.push();
            matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));

            FormUtilsClient.render(form, new FormRenderingContext()
                .set(FormRenderType.ENTITY, owner.entity, matrixStack, i, o, g)
                .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));

            matrixStack.pop();

            GlStateManager._disableDepthTest();

            return true;
        }

        return false;
    }
}
