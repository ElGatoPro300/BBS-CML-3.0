package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIProgressBarRenderer;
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
        Texture texture = link == null ? null : BBSModClient.getTextures().getTextureAsync(link);

        if (texture == null || texture.width <= 0 || texture.height <= 0)
        {
            context.batcher.icon(Icons.NEWSPAPER, Colors.GRAY, this.area.mx(), this.area.my(), 0.5F, 0.5F);

            boolean downloading = this.service.isImageDownloading(this.url);
            boolean loadingGpu = link != null && BBSModClient.getTextures().isTextureLoading(link);

            if ((downloading || loadingGpu) && this.area.w > 60)
            {
                FontRenderer font = context.batcher.getFont();
                String statusText = font.limitToWidth((downloading
                    ? UIKeys.NEWS_STATUS_DOWNLOADING
                    : UIKeys.NEWS_STATUS_LOADING).get(), this.area.w - 24);
                int barW = Math.min(180, this.area.w - 24);

                context.batcher.text(statusText, this.area.mx() - font.getWidth(statusText) / 2, this.area.ey() - 22, Colors.LIGHTER_GRAY, true);
                UIProgressBarRenderer.renderCentered(context, this.area.mx(), this.area.ey() - 10, barW, -1F);
            }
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
