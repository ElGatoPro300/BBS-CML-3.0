package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlOverrides;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3x2fStack;

import org.lwjgl.opengl.GL11;

import java.util.function.BooleanSupplier;

/** Displays the world capture or the item's actual inventory rendering inside a 16:9 frame. */
public class UIItemEditorPreview extends UIElement
{
    private final Area viewport = new Area();
    private final ItemStack stack;
    private final BooleanSupplier inventory;
    private final ItemEditorGizmo gizmo = new ItemEditorGizmo(this);

    public UIItemEditorPreview(ItemStack stack, BooleanSupplier inventory)
    {
        this.stack = stack;
        this.inventory = inventory;
    }

    public ItemEditorGizmo getGizmo()
    {
        return this.gizmo;
    }

    public boolean isEditedStack(ItemStack stack)
    {
        return this.stack == stack;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        return this.gizmo.mouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        return this.gizmo.mouseReleased(context);
    }

    public Area getViewport()
    {
        return this.viewport;
    }

    @Override
    public void resize()
    {
        super.resize();

        int units = Math.max(0, Math.min((this.area.w - 16) / 16, (this.area.h - 16) / 9));
        int width = units * 16;
        int height = units * 9;

        this.viewport.set(this.area.mx() - width / 2, this.area.my() - height / 2, width, height);
    }

    @Override
    public void render(UIContext context)
    {
        Area view = this.viewport;

        if (view.w <= 0 || view.h <= 0)
        {
            return;
        }

        if (this.inventory.getAsBoolean())
        {
            this.renderInventory(context);
        }
        else if (BBSRendering.isCustomSize())
        {
            Texture texture = BBSRendering.getTexture();

            if (texture.width > 0 && texture.height > 0)
            {
                context.batcher.texturedBox(texture.id, Colors.WHITE, view.x, view.y, view.w, view.h,
                    0, texture.height, texture.width, 0, texture.width, texture.height);
            }
        }

        context.batcher.outline(view.x - 1, view.y - 1, view.ex() + 1, view.ey() + 1, BBSSettings.primaryColor(Colors.A100));
        this.gizmo.render(context);
        super.render(context);
    }

    private void renderInventory(UIContext context)
    {
        if (this.stack.isEmpty())
        {
            return;
        }

        GuiGraphicsExtractor draw = context.batcher.getContext();
        Matrix3x2fStack matrices = draw.pose();
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        float scale = Math.min((this.viewport.w - 24) / (float) ItemInventoryPreview.WIDTH,
            (this.viewport.h - 24) / (float) ItemInventoryPreview.HEIGHT);
        float originX = this.viewport.mx() - ItemInventoryPreview.WIDTH * scale / 2F;
        float originY = this.viewport.my() - ItemInventoryPreview.HEIGHT * scale / 2F;

        context.batcher.flush();
        context.batcher.clip(this.viewport, context);
        boolean openGl = GlState.isOpenGl();
        int previousDepthFunction = openGl ? GL11.glGetInteger(GL11.GL_DEPTH_FUNC) : 0;
        boolean previousDepthTest = openGl && GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean previousDepthMask = !openGl || GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean previousUI = consumers.isUI();
        /* The other backends keep the depth test as an override of GlState: the one in place is given back as it was */
        GlOverrides previousOverrides = GlOverrides.capture();

        matrices.pushMatrix();

        try
        {
            matrices.translate(originX, originY);
            matrices.scale(scale, scale);
            ItemInventoryPreview.background(draw);
            /* UI layers use GL_ALWAYS. Keep real depth throughout the model and its attachments. */
            consumers.setUI(false);
            GlState._enableDepthTest();
            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            GlState._depthMask(true);
            DepthConvention.clearDepth();
            ItemInventoryPreview.items(draw, this.stack, originX, originY, scale);

            Minecraft client = Minecraft.getInstance();

            if (client.player != null && context.menu.main.getChildren(UIFormPalette.class).isEmpty())
            {
                int slot = client.player.getInventory().selected;
                float slotCenterX = originX + (8F + slot * 18F + 8F) * scale;
                float slotBottomY = originY + (142F + 16F) * scale;

                this.gizmo.captureInventory(slotCenterX, slotBottomY, scale, context);
            }
        }
        finally
        {
            consumers.setUI(previousUI);
            matrices.popMatrix();
            context.batcher.unclip(context);
            GlState._depthMask(previousDepthMask);

            if (!openGl)
            {
                previousOverrides.restore();
            }
            else
            {
                GlState._depthFunc(previousDepthFunction);

                if (previousDepthTest)
                {
                    GlState._enableDepthTest();
                }
                else
                {
                    GlState._disableDepthTest();
                }
            }
        }
    }
}
