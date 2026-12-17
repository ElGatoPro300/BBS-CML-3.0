package mchorse.bbs_mod.ui.structurepicker;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/** Displays the live world capture inside a 16:9 viewport and hosts the shared BBS gizmo. */
public class UIStructurePickerPreview extends UIElement
{
    private final Area viewport = new Area();
    private final StructurePickerWorldGizmo gizmo;

    public UIStructurePickerPreview(Runnable onChanged)
    {
        this.gizmo = new StructurePickerWorldGizmo(this, onChanged);
        this.add(this.gizmo.getTransformHost());
    }

    public StructurePickerWorldGizmo getGizmo()
    {
        return this.gizmo;
    }

    public Area getViewport()
    {
        return this.viewport;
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

        if (BBSRendering.isCustomSize())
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
}
