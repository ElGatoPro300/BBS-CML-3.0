package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.StringUtils;

import java.util.Arrays;
import java.util.List;

/**
 * Adapter enabling 2D placement, sizing, alignment and context operations on {@link SubtitleClip}.
 */
public class SubtitlePlaceable implements IPlaceable2D
{
    private final SubtitleClip clip;
    private final UIFilmPanel panel;

    public SubtitlePlaceable(SubtitleClip clip, UIFilmPanel panel)
    {
        this.clip = clip;
        this.panel = panel;
    }

    private float getContentWidth(FontRenderer font)
    {
        String label = StringUtils.processColoredText(this.clip.title.get());
        int maxWidth = this.clip.maxWidth.get();
        List<String> strings = maxWidth <= 10 ? Arrays.asList(label) : font.wrap(label, maxWidth);

        int textW = 0;

        for (String string : strings)
        {
            textW = Math.max(textW, font.getWidth(string.trim()));
        }

        int lineHeight = this.clip.lineHeight.get();
        float imgW = 0F;
        float imgH = 0F;
        float gap = 6F;

        if (this.clip.image.get() != null && BBSModClient.getTextures().has(this.clip.image.get()))
        {
            Texture imgTex = BBSModClient.getTextures().getTexture(this.clip.image.get());

            if (imgTex != null && imgTex != BBSModClient.getTextures().getError())
            {
                int base = lineHeight > 0 ? lineHeight : font.getHeight();

                imgH = Math.max(0F, base * this.clip.imageScale.get());

                if (imgTex.height > 0)
                {
                    imgW = imgTex.width * (imgH / (float) imgTex.height);
                }
            }
        }

        return textW + (imgH > 0 ? (gap + imgW) : 0F);
    }

    private float getContentHeight(FontRenderer font)
    {
        String label = StringUtils.processColoredText(this.clip.title.get());
        int maxWidth = this.clip.maxWidth.get();
        List<String> strings = maxWidth <= 10 ? Arrays.asList(label) : font.wrap(label, maxWidth);

        int lineHeight = this.clip.lineHeight.get();
        int textH = (strings.size() - 1) * lineHeight + font.getHeight();

        float imgH = 0F;

        if (this.clip.image.get() != null && BBSModClient.getTextures().has(this.clip.image.get()))
        {
            Texture imgTex = BBSModClient.getTextures().getTexture(this.clip.image.get());

            if (imgTex != null && imgTex != BBSModClient.getTextures().getError())
            {
                int base = lineHeight > 0 ? lineHeight : font.getHeight();

                imgH = Math.max(0F, base * this.clip.imageScale.get());
            }
        }

        return Math.max(textH, imgH);
    }

    @Override
    public Area getScreenBounds(Area viewport, int filmWidth, int filmHeight)
    {
        if (viewport.w <= 0 || viewport.h <= 0)
        {
            return new Area();
        }

        /* Prefer exact geometry recorded by renderer during last draw */
        Subtitle sub = this.clip.getSubtitle();

        if (sub != null && sub.box.isValid())
        {
            int boxX = (int) Math.round(viewport.x + (sub.box.x / sub.box.unitWidth) * viewport.w);
            int boxY = (int) Math.round(viewport.y + (sub.box.y / sub.box.unitHeight) * viewport.h);
            int boxW = Math.max(12, (int) Math.round((sub.box.w / sub.box.unitWidth) * viewport.w));
            int boxH = Math.max(12, (int) Math.round((sub.box.h / sub.box.unitHeight) * viewport.h));

            return new Area(boxX, boxY, boxW, boxH);
        }

        /* Fallback if clip has not been rendered to screen yet */
        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();

        if (canvasW <= 0 || canvasH <= 0)
        {
            return new Area();
        }

        FontRenderer font = Batcher2D.getDefaultTextRenderer();
        float contentW = this.getContentWidth(font);
        float contentH = this.getContentHeight(font);
        float scale = this.clip.size.get();

        float fw = Math.max(10, (contentW + 10) * scale);
        float fh = Math.max(10, (contentH + 10) * scale);

        float originX = canvasW * this.clip.windowX.get() + this.clip.x.get();
        float originY = canvasH * this.clip.windowY.get() + this.clip.y.get();

        float leftX = originX - fw * this.clip.anchorX.get();
        float topY = originY - fh * this.clip.anchorY.get();

        int boxX = (int) Math.round(viewport.x + (leftX / (float) canvasW) * viewport.w);
        int boxY = (int) Math.round(viewport.y + (topY / (float) canvasH) * viewport.h);
        int boxW = Math.max(12, (int) Math.round((fw / (float) canvasW) * viewport.w));
        int boxH = Math.max(12, (int) Math.round((fh / (float) canvasH) * viewport.h));

        return new Area(boxX, boxY, boxW, boxH);
    }

    @Override
    public void setScreenPos(int screenX, int screenY, Area viewport, int filmWidth, int filmHeight)
    {
        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();
        Subtitle sub = this.clip.getSubtitle();

        if (sub != null && sub.box.isValid())
        {
            canvasW = (int) sub.box.unitWidth;
            canvasH = (int) sub.box.unitHeight;
        }

        if (canvasW <= 0 || canvasH <= 0 || viewport.w <= 0 || viewport.h <= 0)
        {
            return;
        }

        Area bounds = this.getScreenBounds(viewport, filmWidth, filmHeight);
        float anchorX = this.clip.anchorX.get();
        float anchorY = this.clip.anchorY.get();

        float screenOriginX = screenX + bounds.w * anchorX;
        float screenOriginY = screenY + bounds.h * anchorY;

        float normOriginX = (screenOriginX - viewport.x) / (float) viewport.w;
        float normOriginY = (screenOriginY - viewport.y) / (float) viewport.h;

        float targetOriginX = normOriginX * canvasW;
        float targetOriginY = normOriginY * canvasH;

        int newOffsetX = (int) Math.round(targetOriginX - canvasW * this.clip.windowX.get());
        int newOffsetY = (int) Math.round(targetOriginY - canvasH * this.clip.windowY.get());

        this.clip.x.set(newOffsetX);
        this.clip.y.set(newOffsetY);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.editMultiple(this.clip.x, (v) -> v.set(newOffsetX));
            this.panel.cameraEditor.editMultiple(this.clip.y, (v) -> v.set(newOffsetY));
        }

        this.notifyUpdate();
    }

    @Override
    public void setScreenSize(int screenW, int screenH, Area viewport, int filmWidth, int filmHeight)
    {
        Area currentBounds = this.getScreenBounds(viewport, filmWidth, filmHeight);

        if (currentBounds.w <= 0 || currentBounds.h <= 0)
        {
            return;
        }

        float scaleRatio = (float) screenW / (float) currentBounds.w;
        this.setScale(this.clip.size.get() * scaleRatio);
    }

    @Override
    public float getScale()
    {
        return this.clip.size.get();
    }

    @Override
    public void setScale(float scale)
    {
        float newSize = Math.max(1F, scale);

        this.clip.size.set(newSize);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.editMultiple(this.clip.size, (v) -> v.set(newSize));
        }

        this.notifyUpdate();
    }

    @Override
    public void setScale(float sx, float sy)
    {
        float curSize = this.clip.size.get();
        float target = sx != curSize ? sx : sy;

        this.setScale(target);
    }

    @Override
    public void center(boolean horizontal, boolean vertical)
    {
        if (horizontal)
        {
            this.clip.windowX.set(0.5F);
            this.clip.x.set(0);
            this.clip.anchorX.set(0.5F);

            if (this.panel != null && this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.editMultiple(this.clip.windowX, (v) -> v.set(0.5F));
                this.panel.cameraEditor.editMultiple(this.clip.x, (v) -> v.set(0));
                this.panel.cameraEditor.editMultiple(this.clip.anchorX, (v) -> v.set(0.5F));
            }
        }

        if (vertical)
        {
            this.clip.windowY.set(0.5F);
            this.clip.y.set(0);
            this.clip.anchorY.set(0.5F);

            if (this.panel != null && this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.editMultiple(this.clip.windowY, (v) -> v.set(0.5F));
                this.panel.cameraEditor.editMultiple(this.clip.y, (v) -> v.set(0));
                this.panel.cameraEditor.editMultiple(this.clip.anchorY, (v) -> v.set(0.5F));
            }
        }

        this.notifyUpdate();
    }

    @Override
    public void alignHorizontal(float windowX, float anchorX)
    {
        this.clip.windowX.set(windowX);
        this.clip.x.set(0);
        this.clip.anchorX.set(anchorX);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.editMultiple(this.clip.windowX, (v) -> v.set(windowX));
            this.panel.cameraEditor.editMultiple(this.clip.x, (v) -> v.set(0));
            this.panel.cameraEditor.editMultiple(this.clip.anchorX, (v) -> v.set(anchorX));
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public void alignVertical(float windowY, float anchorY)
    {
        this.clip.windowY.set(windowY);
        this.clip.y.set(0);
        this.clip.anchorY.set(anchorY);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.editMultiple(this.clip.windowY, (v) -> v.set(windowY));
            this.panel.cameraEditor.editMultiple(this.clip.y, (v) -> v.set(0));
            this.panel.cameraEditor.editMultiple(this.clip.anchorY, (v) -> v.set(anchorY));
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public void flip(boolean horizontal, boolean vertical)
    {
        if (horizontal)
        {
            boolean newImageRight = !this.clip.imageRight.get();
            float newAnchorX = 1F - this.clip.anchorX.get();

            this.clip.imageRight.set(newImageRight);
            this.clip.anchorX.set(newAnchorX);

            if (this.panel != null && this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.editMultiple(this.clip.imageRight, (v) -> v.set(newImageRight));
                this.panel.cameraEditor.editMultiple(this.clip.anchorX, (v) -> v.set(newAnchorX));
            }
        }

        if (vertical)
        {
            float newAnchorY = 1F - this.clip.anchorY.get();

            this.clip.anchorY.set(newAnchorY);

            if (this.panel != null && this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.editMultiple(this.clip.anchorY, (v) -> v.set(newAnchorY));
            }
        }

        this.notifyUpdate();
    }

    @Override
    public void resetScale()
    {
        this.clip.size.set(10F);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.editMultiple(this.clip.size, (v) -> v.set(10F));
        }

        this.notifyUpdate();
    }

    @Override
    public void resetTransform()
    {
        this.clip.size.set(10F);
        this.clip.windowX.set(0.5F);
        this.clip.windowY.set(0.5F);
        this.clip.x.set(0);
        this.clip.y.set(0);
        this.clip.anchorX.set(0.5F);
        this.clip.anchorY.set(0.5F);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.editMultiple(this.clip.size, (v) -> v.set(10F));
            this.panel.cameraEditor.editMultiple(this.clip.windowX, (v) -> v.set(0.5F));
            this.panel.cameraEditor.editMultiple(this.clip.windowY, (v) -> v.set(0.5F));
            this.panel.cameraEditor.editMultiple(this.clip.x, (v) -> v.set(0));
            this.panel.cameraEditor.editMultiple(this.clip.y, (v) -> v.set(0));
            this.panel.cameraEditor.editMultiple(this.clip.anchorX, (v) -> v.set(0.5F));
            this.panel.cameraEditor.editMultiple(this.clip.anchorY, (v) -> v.set(0.5F));
        }

        this.notifyUpdate();
    }

    @Override
    public void setAnchor(float ax, float ay)
    {
        Subtitle sub = this.clip.getSubtitle();
        float unitW = 0F;
        float unitH = 0F;

        if (sub != null && sub.box.isValid())
        {
            unitW = sub.box.w;
            unitH = sub.box.h;
        }
        else
        {
            FontRenderer font = Batcher2D.getDefaultTextRenderer();
            float contentW = this.getContentWidth(font);
            float contentH = this.getContentHeight(font);
            float scale = this.clip.size.get();

            unitW = Math.max(10, (contentW + 10) * scale);
            unitH = Math.max(10, (contentH + 10) * scale);
        }

        float oldAnchorX = this.clip.anchorX.get();
        float oldAnchorY = this.clip.anchorY.get();

        int newX = (int) Math.round(this.clip.x.get() + (ax - oldAnchorX) * unitW);
        int newY = (int) Math.round(this.clip.y.get() + (ay - oldAnchorY) * unitH);

        this.clip.anchorX.set(ax);
        this.clip.anchorY.set(ay);
        this.clip.x.set(newX);
        this.clip.y.set(newY);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.editMultiple(this.clip.anchorX, (v) -> v.set(ax));
            this.panel.cameraEditor.editMultiple(this.clip.anchorY, (v) -> v.set(ay));
            this.panel.cameraEditor.editMultiple(this.clip.x, (v) -> v.set(newX));
            this.panel.cameraEditor.editMultiple(this.clip.y, (v) -> v.set(newY));
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public float getAnchorX()
    {
        return this.clip.anchorX.get();
    }

    @Override
    public float getAnchorY()
    {
        return this.clip.anchorY.get();
    }

    @Override
    public Object getSource()
    {
        return this.clip;
    }

    @Override
    public String getIdentifier()
    {
        String title = this.clip.title.get();

        if (title != null && !title.trim().isEmpty())
        {
            return title.trim();
        }

        return "Subtitle";
    }

    @Override
    public int getLayer()
    {
        return this.clip.layer.get();
    }

    @Override
    public int getRenderOrder()
    {
        return 0;
    }

    private void notifyUpdate()
    {
        if (this.panel != null)
        {
            if (this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.fillData();
            }

            if (this.panel.getRunner() != null)
            {
                this.panel.getRunner().setup(this.panel.getCamera(), 0F);
            }
        }
    }
}
