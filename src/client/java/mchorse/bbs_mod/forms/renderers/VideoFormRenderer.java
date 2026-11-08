package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.video.VideoPlayer;

/** Uses the existing image-plane pipeline, including picking, crop and lighting. */
public class VideoFormRenderer extends BillboardFormRenderer<VideoForm>
{
    private final Object previewOwner = new Object();
    private boolean preview;
    private float ticks;

    public VideoFormRenderer(VideoForm form)
    {
        super(form);
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        this.ticks = Float.isNaN(context.animationTick)
            ? (context.entity == null ? 0F : context.entity.getAge()) + context.getTransition()
            : context.animationTick + context.getTransition();
        super.render3D(context);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        this.ticks = 0F;
        this.preview = true;

        try
        {
            super.renderInUI(context, x1, y1, x2, y2);
        }
        finally
        {
            this.preview = false;
        }
    }

    /** The frames of a video change: there are no pixels to cut the outline to, so it is the whole rectangle (a live texture needs a test in the shader). */
    @Override
    protected Link outlineTexture()
    {
        return null;
    }

    @Override
    protected Texture getTexture(float transition)
    {
        if (this.form.texture.get() == null)
        {
            BBSModClient.getVideos().release(this.preview ? this.previewOwner : this);
            return BBSModClient.getTextures().getTexture(Link.assets("textures/error.png"));
        }

        VideoPlayer player = BBSModClient.getVideos().getPlayer(this.preview ? this.previewOwner : this, this.form.texture.get());

        if (player == null)
        {
            return null;
        }

        float seconds = this.form.getVideoSeconds(this.ticks, player.getDuration());

        if (player.isValid() && player.getFps() > 0F)
        {
            seconds = Math.min(seconds, Math.max(0F, player.getDuration() - 1F / player.getFps()));
        }

        return player.getFrame(seconds);
    }
}
