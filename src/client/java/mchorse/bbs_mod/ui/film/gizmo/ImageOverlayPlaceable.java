package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.hud.HudOverlayClip;
import mchorse.bbs_mod.camera.clips.misc.IImageOverlayClip;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.VideoClip;
import mchorse.bbs_mod.camera.clips.misc.VideoOverlay;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.video.VideoPlayer;

/**
 * Adapter enabling 2D placement, sizing, alignment and context operations on {@link IImageOverlayClip}
 * (including ImageClip and VideoClip).
 */
public class ImageOverlayPlaceable implements IPlaceable2D
{
    private final IImageOverlayClip clip;
    private final UIFilmPanel panel;

    public ImageOverlayPlaceable(IImageOverlayClip clip, UIFilmPanel panel)
    {
        this.clip = clip;
        this.panel = panel;
    }

    private float getClipTick()
    {
        if (this.panel != null && this.clip instanceof Clip filmClip)
        {
            return this.panel.getCursor() - filmClip.tick.get();
        }

        return 0F;
    }

    private double getDouble(KeyframeChannel<Double> channel, ValueDouble uniform, double fallback)
    {
        if (!this.clip.getUseKeyframes().get())
        {
            return uniform.get();
        }

        if (channel.isEmpty())
        {
            return this.clip.getUniformSeeded().get() ? uniform.get() : fallback;
        }

        return channel.interpolate(this.getClipTick(), fallback);
    }

    private void writeDouble(KeyframeChannel<Double> channel, ValueDouble uniform, double value)
    {
        if (this.clip.getUseKeyframes().get())
        {
            float tick = this.getClipTick();

            this.clip.ensureChannelsSeeded(tick);
            channel.insert(tick, value);
        }
        else
        {
            if (this.panel != null && this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.editMultiple(uniform, (val) -> val.set(value));
            }
            else
            {
                uniform.set(value);
            }
        }
    }

    @Override
    public Area getScreenBounds(Area viewport, int filmWidth, int filmHeight)
    {
        if (viewport.w <= 0 || viewport.h <= 0)
        {
            return new Area();
        }

        ImageOverlay overlay = this.clip.getOverlay();

        if (overlay != null && overlay.box.isValid())
        {
            int boxX = (int) Math.round(viewport.x + (overlay.box.x / overlay.box.unitWidth) * viewport.w);
            int boxY = (int) Math.round(viewport.y + (overlay.box.y / overlay.box.unitHeight) * viewport.h);
            int boxW = Math.max(12, (int) Math.round((overlay.box.w / overlay.box.unitWidth) * viewport.w));
            int boxH = Math.max(12, (int) Math.round((overlay.box.h / overlay.box.unitHeight) * viewport.h));

            return new Area(boxX, boxY, boxW, boxH);
        }

        /* Fallback if clip has not been drawn to screen yet */
        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();

        if (canvasW <= 0 || canvasH <= 0)
        {
            return new Area();
        }

        float widthVal = (float) this.getDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, 75D);
        float heightVal = (float) this.getDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, 75D);
        float anchorX = (float) this.getDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, 0.5D);
        float anchorY = (float) this.getDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, 0.5D);
        float windowX = (float) this.getDouble(this.clip.getChannelWindowX(), this.clip.getUniform().windowX, 0.5D);
        float windowY = (float) this.getDouble(this.clip.getChannelWindowY(), this.clip.getUniform().windowY, 0.5D);
        float offsetX = (float) this.getDouble(this.clip.getChannelX(), this.clip.getUniform().x, 0D);
        float offsetY = (float) this.getDouble(this.clip.getChannelY(), this.clip.getUniform().y, 0D);

        float fw = Math.max(10F, (widthVal / 100F) * canvasW);
        float fh = Math.max(10F, (heightVal / 100F) * canvasH);

        float originX = canvasW * windowX + offsetX;
        float originY = canvasH * windowY + offsetY;

        float leftX = originX - fw * anchorX;
        float topY = originY - fh * anchorY;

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
        ImageOverlay overlay = this.clip.getOverlay();

        if (overlay != null && overlay.box.isValid())
        {
            canvasW = (int) overlay.box.unitWidth;
            canvasH = (int) overlay.box.unitHeight;
        }

        if (canvasW <= 0 || canvasH <= 0 || viewport.w <= 0 || viewport.h <= 0)
        {
            return;
        }

        Area bounds = this.getScreenBounds(viewport, filmWidth, filmHeight);
        float anchorX = (float) this.getDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, 0.5D);
        float anchorY = (float) this.getDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, 0.5D);
        float windowX = (float) this.getDouble(this.clip.getChannelWindowX(), this.clip.getUniform().windowX, 0.5D);
        float windowY = (float) this.getDouble(this.clip.getChannelWindowY(), this.clip.getUniform().windowY, 0.5D);

        float screenOriginX = screenX + bounds.w * anchorX;
        float screenOriginY = screenY + bounds.h * anchorY;

        float normOriginX = (screenOriginX - viewport.x) / (float) viewport.w;
        float normOriginY = (screenOriginY - viewport.y) / (float) viewport.h;

        float targetOriginX = normOriginX * canvasW;
        float targetOriginY = normOriginY * canvasH;

        double newOffsetX = targetOriginX - canvasW * windowX;
        double newOffsetY = targetOriginY - canvasH * windowY;

        this.writeDouble(this.clip.getChannelX(), this.clip.getUniform().x, newOffsetX);
        this.writeDouble(this.clip.getChannelY(), this.clip.getUniform().y, newOffsetY);

        this.notifyUpdate();
    }

    @Override
    public void setScreenBounds(int screenX, int screenY, int screenW, int screenH, Area viewport, int filmWidth, int filmHeight)
    {
        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();
        ImageOverlay overlay = this.clip.getOverlay();

        if (overlay != null && overlay.box.isValid())
        {
            canvasW = (int) overlay.box.unitWidth;
            canvasH = (int) overlay.box.unitHeight;
        }

        if (canvasW <= 0 || canvasH <= 0 || viewport.w <= 0 || viewport.h <= 0)
        {
            return;
        }

        double newWidthPercent = Math.max(0.1D, ((double) screenW / (double) viewport.w) * 100D);
        double newHeightPercent = Math.max(0.1D, ((double) screenH / (double) viewport.h) * 100D);

        float anchorX = (float) this.getDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, 0.5D);
        float anchorY = (float) this.getDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, 0.5D);
        float windowX = (float) this.getDouble(this.clip.getChannelWindowX(), this.clip.getUniform().windowX, 0.5D);
        float windowY = (float) this.getDouble(this.clip.getChannelWindowY(), this.clip.getUniform().windowY, 0.5D);

        float screenOriginX = screenX + screenW * anchorX;
        float screenOriginY = screenY + screenH * anchorY;

        float normOriginX = (screenOriginX - viewport.x) / (float) viewport.w;
        float normOriginY = (screenOriginY - viewport.y) / (float) viewport.h;

        float targetOriginX = normOriginX * canvasW;
        float targetOriginY = normOriginY * canvasH;

        double newOffsetX = targetOriginX - canvasW * windowX;
        double newOffsetY = targetOriginY - canvasH * windowY;

        this.writeDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, newWidthPercent);
        this.writeDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, newHeightPercent);
        this.writeDouble(this.clip.getChannelX(), this.clip.getUniform().x, newOffsetX);
        this.writeDouble(this.clip.getChannelY(), this.clip.getUniform().y, newOffsetY);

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

        float scaleRatioX = (float) screenW / (float) currentBounds.w;
        float scaleRatioY = (float) screenH / (float) currentBounds.h;

        this.setScale(this.getScaleX() * scaleRatioX, this.getScaleY() * scaleRatioY);
    }

    @Override
    public float getScale()
    {
        return (float) this.getDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, 75D);
    }

    @Override
    public float getScaleX()
    {
        return (float) this.getDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, 75D);
    }

    @Override
    public float getScaleY()
    {
        return (float) this.getDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, 75D);
    }

    @Override
    public void setScale(float scale)
    {
        float curW = this.getScaleX();
        float curH = this.getScaleY();
        float newW = Math.max(1F, scale);

        if (this.clip.getUniformSize().get() && curW > 0F)
        {
            float ratio = newW / curW;
            float newH = Math.max(1F, curH * ratio);

            this.writeDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, newW);
            this.writeDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, newH);
        }
        else
        {
            this.writeDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, newW);
        }

        this.notifyUpdate();
    }

    @Override
    public void setScale(float sx, float sy)
    {
        float newW = Math.max(1F, sx);
        float newH = Math.max(1F, sy);

        if (this.clip.getUniformSize().get())
        {
            float curW = this.getScaleX();
            float curH = this.getScaleY();

            if (sx != curW && curW > 0F)
            {
                float ratio = newW / curW;

                newH = Math.max(1F, curH * ratio);
            }
            else if (sy != curH && curH > 0F)
            {
                float ratio = newH / curH;

                newW = Math.max(1F, curW * ratio);
            }
        }

        this.writeDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, newW);
        this.writeDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, newH);

        this.notifyUpdate();
    }

    @Override
    public void center(boolean horizontal, boolean vertical)
    {
        if (horizontal)
        {
            this.writeDouble(this.clip.getChannelWindowX(), this.clip.getUniform().windowX, 0.5D);
            this.writeDouble(this.clip.getChannelX(), this.clip.getUniform().x, 0D);
            this.writeDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, 0.5D);
        }

        if (vertical)
        {
            this.writeDouble(this.clip.getChannelWindowY(), this.clip.getUniform().windowY, 0.5D);
            this.writeDouble(this.clip.getChannelY(), this.clip.getUniform().y, 0D);
            this.writeDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, 0.5D);
        }

        this.notifyUpdate();
    }

    @Override
    public void alignHorizontal(float windowX, float anchorX)
    {
        this.writeDouble(this.clip.getChannelWindowX(), this.clip.getUniform().windowX, windowX);
        this.writeDouble(this.clip.getChannelX(), this.clip.getUniform().x, 0D);
        this.writeDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, anchorX);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public void alignVertical(float windowY, float anchorY)
    {
        this.writeDouble(this.clip.getChannelWindowY(), this.clip.getUniform().windowY, windowY);
        this.writeDouble(this.clip.getChannelY(), this.clip.getUniform().y, 0D);
        this.writeDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, anchorY);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public void flip(boolean horizontal, boolean vertical)
    {
        if (horizontal)
        {
            double curRotY = this.getDouble(this.clip.getChannelRotationY(), this.clip.getUniform().rotationY, 0D);
            double newRotY = (curRotY + 180D) % 360D;

            this.writeDouble(this.clip.getChannelRotationY(), this.clip.getUniform().rotationY, newRotY);
        }

        if (vertical)
        {
            double curRotX = this.getDouble(this.clip.getChannelRotationX(), this.clip.getUniform().rotationX, 0D);
            double newRotX = (curRotX + 180D) % 360D;

            this.writeDouble(this.clip.getChannelRotationX(), this.clip.getUniform().rotationX, newRotX);
        }

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public double getOriginalAspectRatio()
    {
        if (this.clip instanceof HudOverlayClip hud)
        {
            return hud.getHudLayout().nativeWidth / (double) hud.getHudLayout().nativeHeight;
        }

        ImageOverlay overlay = this.clip.getOverlay();

        if (overlay instanceof VideoOverlay videoOverlay && videoOverlay.video != null)
        {
            VideoPlayer player = BBSModClient.getVideos().get(videoOverlay.video);

            if (player != null)
            {
                player.ensureProbed();

                if (player.getWidth() > 0 && player.getHeight() > 0)
                {
                    return (double) player.getWidth() / (double) player.getHeight();
                }
            }
        }
        else if (overlay != null && overlay.texture != null)
        {
            Texture tex = BBSModClient.getTextures().getTexture(overlay.texture);

            if (tex != null && tex.width > 0 && tex.height > 0)
            {
                return (double) tex.width / (double) tex.height;
            }
        }

        if (this.clip instanceof ImageClip imageClip && imageClip.texture.get() != null)
        {
            Texture tex = BBSModClient.getTextures().getTexture(imageClip.texture.get());

            if (tex != null && tex.width > 0 && tex.height > 0)
            {
                return (double) tex.width / (double) tex.height;
            }
        }
        else if (this.clip instanceof VideoClip videoClip && videoClip.audio.get() != null)
        {
            VideoPlayer player = BBSModClient.getVideos().get(videoClip.audio.get());

            if (player != null)
            {
                player.ensureProbed();

                if (player.getWidth() > 0 && player.getHeight() > 0)
                {
                    return (double) player.getWidth() / (double) player.getHeight();
                }
            }
        }

        return 0D;
    }

    public static double[] computeFit75(int texW, int texH, int canvasW, int canvasH)
    {
        if (texW <= 0 || texH <= 0 || canvasW <= 0 || canvasH <= 0)
        {
            return new double[] { 75D, 75D };
        }

        double aspectCanvas = (double) canvasW / (double) canvasH;
        double aspectTex = (double) texW / (double) texH;

        double wPercent;
        double hPercent;

        if (aspectTex >= aspectCanvas)
        {
            wPercent = 75D;
            hPercent = 75D * (aspectCanvas / aspectTex);
        }
        else
        {
            hPercent = 75D;
            wPercent = 75D * (aspectTex / aspectCanvas);
        }

        return new double[] { wPercent, hPercent };
    }

    @Override
    public void resetScale()
    {
        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();

        if (canvasW <= 0 || canvasH <= 0)
        {
            canvasW = 1920;
            canvasH = 1080;
        }

        int origW = 0;
        int origH = 0;

        ImageOverlay overlay = this.clip.getOverlay();

        if (overlay instanceof VideoOverlay videoOverlay && videoOverlay.video != null)
        {
            VideoPlayer player = BBSModClient.getVideos().get(videoOverlay.video);

            if (player != null)
            {
                player.ensureProbed();
                origW = player.getWidth();
                origH = player.getHeight();
            }
        }
        else if (overlay != null && overlay.texture != null)
        {
            Texture tex = BBSModClient.getTextures().getTexture(overlay.texture);

            if (tex != null)
            {
                origW = tex.width;
                origH = tex.height;
            }
        }

        if (this.clip instanceof HudOverlayClip hud)
        {
            origW = hud.getHudLayout().nativeWidth;
            origH = hud.getHudLayout().nativeHeight;
        }

        if (origW <= 0 || origH <= 0)
        {
            if (this.clip instanceof ImageClip imageClip && imageClip.texture.get() != null)
            {
                Texture tex = BBSModClient.getTextures().getTexture(imageClip.texture.get());

                if (tex != null)
                {
                    origW = tex.width;
                    origH = tex.height;
                }
            }
            else if (this.clip instanceof VideoClip videoClip && videoClip.audio.get() != null)
            {
                VideoPlayer player = BBSModClient.getVideos().get(videoClip.audio.get());

                if (player != null)
                {
                    player.ensureProbed();
                    origW = player.getWidth();
                    origH = player.getHeight();
                }
            }
        }

        double[] fit = computeFit75(origW, origH, canvasW, canvasH);

        this.writeDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, fit[0]);
        this.writeDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, fit[1]);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    public void applyNativeSize()
    {
        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();

        if (canvasW <= 0 || canvasH <= 0)
        {
            canvasW = 1920;
            canvasH = 1080;
        }

        int origW = 0;
        int origH = 0;

        ImageOverlay overlay = this.clip.getOverlay();

        if (overlay instanceof VideoOverlay videoOverlay && videoOverlay.video != null)
        {
            VideoPlayer player = BBSModClient.getVideos().get(videoOverlay.video);

            if (player != null)
            {
                player.ensureProbed();
                origW = player.getWidth();
                origH = player.getHeight();
            }
        }
        else if (overlay != null && overlay.texture != null)
        {
            Texture tex = BBSModClient.getTextures().getTexture(overlay.texture);

            if (tex != null)
            {
                origW = tex.width;
                origH = tex.height;
            }
        }

        if (this.clip instanceof HudOverlayClip hud)
        {
            origW = hud.getHudLayout().nativeWidth;
            origH = hud.getHudLayout().nativeHeight;
        }

        if (origW <= 0 || origH <= 0)
        {
            if (this.clip instanceof ImageClip imageClip && imageClip.texture.get() != null)
            {
                Texture tex = BBSModClient.getTextures().getTexture(imageClip.texture.get());

                if (tex != null)
                {
                    origW = tex.width;
                    origH = tex.height;
                }
            }
            else if (this.clip instanceof VideoClip videoClip && videoClip.audio.get() != null)
            {
                VideoPlayer player = BBSModClient.getVideos().get(videoClip.audio.get());

                if (player != null)
                {
                    player.ensureProbed();
                    origW = player.getWidth();
                    origH = player.getHeight();
                }
            }
        }

        if (origW > 0 && origH > 0)
        {
            double widthPercent = ((double) origW / (double) canvasW) * 100D;
            double heightPercent = ((double) origH / (double) canvasH) * 100D;

            this.writeDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, widthPercent);
            this.writeDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, heightPercent);

            if (this.panel != null && this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.markLastUndoNoMerging();
            }

            this.notifyUpdate();
        }
    }

    @Override
    public void resetTransform()
    {
        this.resetScale();
        this.writeDouble(this.clip.getChannelWindowX(), this.clip.getUniform().windowX, 0.5D);
        this.writeDouble(this.clip.getChannelWindowY(), this.clip.getUniform().windowY, 0.5D);
        this.writeDouble(this.clip.getChannelX(), this.clip.getUniform().x, 0D);
        this.writeDouble(this.clip.getChannelY(), this.clip.getUniform().y, 0D);
        this.writeDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, 0.5D);
        this.writeDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, 0.5D);
        this.writeDouble(this.clip.getChannelRotation(), this.clip.getUniform().rotation, 0D);
        this.writeDouble(this.clip.getChannelRotationX(), this.clip.getUniform().rotationX, 0D);
        this.writeDouble(this.clip.getChannelRotationY(), this.clip.getUniform().rotationY, 0D);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public void setAnchor(float ax, float ay)
    {
        ImageOverlay overlay = this.clip.getOverlay();
        float fw = 0F;
        float fh = 0F;

        if (overlay != null && overlay.box.isValid())
        {
            fw = overlay.box.w;
            fh = overlay.box.h;
        }
        else
        {
            int canvasW = UISubtitleRenderer.getCanvasWidth();
            int canvasH = UISubtitleRenderer.getCanvasHeight();
            float widthVal = (float) this.getDouble(this.clip.getChannelWidth(), this.clip.getUniform().width, 100D);
            float heightVal = (float) this.getDouble(this.clip.getChannelHeight(), this.clip.getUniform().height, 100D);

            fw = (widthVal / 100F) * canvasW;
            fh = (heightVal / 100F) * canvasH;
        }

        float oldAnchorX = (float) this.getDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, 0.5D);
        float oldAnchorY = (float) this.getDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, 0.5D);
        double oldX = this.getDouble(this.clip.getChannelX(), this.clip.getUniform().x, 0D);
        double oldY = this.getDouble(this.clip.getChannelY(), this.clip.getUniform().y, 0D);

        double newX = oldX + (ax - oldAnchorX) * fw;
        double newY = oldY + (ay - oldAnchorY) * fh;

        this.writeDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, ax);
        this.writeDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, ay);
        this.writeDouble(this.clip.getChannelX(), this.clip.getUniform().x, newX);
        this.writeDouble(this.clip.getChannelY(), this.clip.getUniform().y, newY);

        if (this.panel != null && this.panel.cameraEditor != null)
        {
            this.panel.cameraEditor.markLastUndoNoMerging();
        }

        this.notifyUpdate();
    }

    @Override
    public float getAnchorX()
    {
        return (float) this.getDouble(this.clip.getChannelAnchorX(), this.clip.getUniform().anchorX, 0.5D);
    }

    @Override
    public float getAnchorY()
    {
        return (float) this.getDouble(this.clip.getChannelAnchorY(), this.clip.getUniform().anchorY, 0.5D);
    }

    @Override
    public Object getSource()
    {
        return this.clip;
    }

    @Override
    public String getIdentifier()
    {
        String id = this.clip.getIdentifier();

        if (id != null && !id.trim().isEmpty())
        {
            return id.trim();
        }

        if (this.clip instanceof Clip filmClip)
        {
            String title = filmClip.title.get();

            if (title != null && !title.trim().isEmpty())
            {
                return title.trim();
            }

            int index = 1;

            if (this.panel != null && this.panel.getData() != null)
            {
                for (Clip c : this.panel.getData().camera.get())
                {
                    if (c == filmClip)
                    {
                        break;
                    }

                    if (c instanceof IImageOverlayClip)
                    {
                        index++;
                    }
                }
            }

            return "#" + index;
        }

        return "";
    }

    @Override
    public int getLayer()
    {
        if (this.clip instanceof Clip filmClip)
        {
            return filmClip.layer.get();
        }

        return 0;
    }

    @Override
    public int getRenderOrder()
    {
        ImageOverlay overlay = this.clip.getOverlay();

        if (overlay != null)
        {
            return overlay.renderOrder;
        }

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
