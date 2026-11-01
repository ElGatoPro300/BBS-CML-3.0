package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/** Fixed image bounds prevent layout jumps as network images become available. */
public final class UINewsImage extends UIElement
{
    private final NewsService service;
    private final String url;

    public UINewsImage(NewsService service, String url, int height)
    {
        this.service = service;
        this.url = url;
        this.h(height);
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, BBSSettings.surfaceRecessed());
        Link link = this.service.image(this.url);
        Texture texture = link == null ? null : BBSModClient.getTextures().getTexture(link);

        if (texture == null || texture.width <= 0 || texture.height <= 0)
        {
            context.batcher.icon(Icons.NEWSPAPER, Colors.GRAY, this.area.mx(), this.area.my(), 0.5F, 0.5F);
        }
        else
        {
            float scale = Math.min(this.area.w / (float) texture.width, this.area.h / (float) texture.height);
            float width = texture.width * scale;
            float height = texture.height * scale;
            context.batcher.fullTexturedBox(texture, this.area.mx() - width / 2F,
                this.area.my() - height / 2F, width, height);
        }

        super.render(context);
    }
}
