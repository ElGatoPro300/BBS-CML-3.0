package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.StringUtils;

import org.joml.Vector2i;

import java.util.function.Supplier;

/** Stable footer keeps coordinates and zoom out of the painting surface. */
public final class UITextureEditorStatus extends UIElement
{
    private final Supplier<UITextureEditor> current;

    public UITextureEditorStatus(Supplier<UITextureEditor> current)
    {
        this.current = current;
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, TextureEditorStyle.bar());
        UITextureEditor editor = this.current.get();
        if (editor != null)
        {
            int y = this.area.my() - context.batcher.getFont().getHeight() / 2;
            String size = editor.session().project.width.get() + " × " + editor.session().project.height.get();
            if (editor.area.isInside(context))
            {
                Vector2i pixel = editor.getHoverPixel(context.mouseX, context.mouseY);
                size += "   (" + pixel.x + ", " + pixel.y + ")";
            }
            context.batcher.text(size, this.area.x + 8, y, TextureEditorStyle.TEXT);
            String name = context.batcher.getFont().limitToWidth(StringUtils.fileName(editor.getTexture().path), Math.max(1, this.area.w / 3));
            context.batcher.text(name, this.area.mx() - context.batcher.getFont().getWidth(name) / 2, y, TextureEditorStyle.TEXT);
            String zoom = Math.round(editor.scaleX.getZoom() * 100D) + "%";
            context.batcher.text(zoom, this.area.ex() - context.batcher.getFont().getWidth(zoom) - 8, y, TextureEditorStyle.TEXT);
        }
        super.render(context);
    }
}
