package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.ShownItems;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Live animated preview card for vanilla Minecraft particles: loops all resource-pack
 * sprite frames, tints dust/entity-effect particles using live arguments, or draws
 * a 3x block/item icon when the particle uses a block or item stack.
 */
public final class UIVanillaParticlePreview extends UIElement
{
    private static final int SURFACE_BG = 0xff0d1118;
    private static final int INVALID_COLOR = 0xffff6b6b;
    private static final float FRAMES_PER_SECOND = 8F;
    private static final int MAX_SPRITE_DRAW_SIZE = 72;

    private final UIIcon playPause;

    private List<Link> frames = List.of();
    private ItemStack previewStack = ItemStack.EMPTY;
    private int primaryColor = Colors.WHITE;
    private int secondaryColor = Colors.WHITE;
    private boolean validEffect = true;
    private boolean playing = true;
    private float frameCursor;
    private long lastNanos;

    public UIVanillaParticlePreview()
    {
        super();

        this.playPause = new UIIcon(() -> this.playing ? Icons.PAUSE : Icons.PLAY, (b) ->
        {
            this.playing = !this.playing;
            this.lastNanos = System.nanoTime();
        });
        this.playPause.tooltip(UIKeys.PRESETS_PREVIEW_PLAY_PAUSE, Direction.LEFT);
        this.playPause.relative(this).x(1F, -22).y(2).wh(20, 20);
        this.playPause.setVisible(false);

        this.add(this.playPause);
    }

    public void setParticle(Identifier id, String arguments)
    {
        ParticleSettings settings = new ParticleSettings();

        settings.particle = id;
        settings.arguments = arguments == null ? "" : arguments;

        ParticleOptions effect = VanillaParticleEffects.resolve(settings);

        this.validEffect = id == null || effect != null;
        this.frames = VanillaParticleEffects.textures(id);
        this.primaryColor = VanillaParticleEffects.previewColor(settings);
        this.secondaryColor = VanillaParticleEffects.previewSecondaryColor(settings);
        this.previewStack = effect instanceof ItemParticleOption item ? ShownItems.of(item)
            : effect instanceof BlockParticleOption block ? new ItemStack(block.getState().getBlock())
            : ItemStack.EMPTY;

        this.frameCursor = 0F;
        this.lastNanos = System.nanoTime();
        this.playPause.setVisible(this.frames.size() > 1 || this.primaryColor != this.secondaryColor);
    }

    @Override
    public void render(UIContext context)
    {
        this.tickAnimation();

        int x = this.area.x;
        int y = this.area.y;
        int w = this.area.w;
        int h = this.area.h;

        context.batcher.box(x, y, x + w, y + h, SURFACE_BG);
        context.batcher.iconArea(Icons.CHECKBOARD, x + 2, y + 2, Math.max(0, w - 4), Math.max(0, h - 4));
        context.batcher.box(x + 2, y + 2, x + w - 2, y + h - 2, 0xaa0d1118);

        int tint = this.sampleTint();
        int frameIndex = this.frames.isEmpty() ? 0 : ((int) this.frameCursor) % this.frames.size();

        if (!this.previewStack.isEmpty())
        {
            this.renderScaledStack(context, x + w / 2, y + (h - 14) / 2);
        }
        else if (!this.frames.isEmpty())
        {
            Texture texture = context.render.getTextures().getTexture(this.frames.get(frameIndex));

            if (texture != null && texture.width > 0 && texture.height > 0)
            {
                int maxDraw = Math.min(MAX_SPRITE_DRAW_SIZE, Math.max(16, Math.min(w - 20, h - 30)));
                float scale = Math.min(maxDraw / (float) texture.width, maxDraw / (float) texture.height);
                float drawW = texture.width * scale;
                float drawH = texture.height * scale;
                float drawX = x + (w - drawW) / 2F;
                float drawY = y + (h - 14 - drawH) / 2F;

                context.batcher.fullTexturedBox(texture, tint, drawX, drawY, drawW, drawH);
            }
        }
        else
        {
            context.batcher.icon(Icons.PARTICLE, tint, x + (w - 16) / 2, y + (h - 30) / 2);
        }

        this.renderStatusBadge(context, frameIndex);

        int border = this.validEffect ? Colors.A25 : INVALID_COLOR;

        context.batcher.outline(x, y, x + w, y + h, border);

        super.render(context);
    }

    private void tickAnimation()
    {
        boolean animated = this.frames.size() > 1 || this.primaryColor != this.secondaryColor;

        if (!animated || !this.playing)
        {
            return;
        }

        long now = System.nanoTime();

        if (this.lastNanos == 0L)
        {
            this.lastNanos = now;
        }

        float deltaSec = Math.min(0.1F, Math.max(0F, (now - this.lastNanos) / 1_000_000_000F));

        this.lastNanos = now;
        this.frameCursor += deltaSec * FRAMES_PER_SECOND;
    }

    private int sampleTint()
    {
        if (this.primaryColor == this.secondaryColor)
        {
            return this.primaryColor;
        }

        float phase = (float) (0.5D - 0.5D * Math.cos(this.frameCursor * 0.45D));

        return lerpRgb(this.primaryColor, this.secondaryColor, phase);
    }

    private static int lerpRgb(int a, int b, float t)
    {
        int ar = (a >> 16) & 0xff;
        int ag = (a >> 8) & 0xff;
        int ab = a & 0xff;
        int br = (b >> 16) & 0xff;
        int bg = (b >> 8) & 0xff;
        int bb = b & 0xff;

        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);

        return 0xff000000 | (r << 16) | (g << 8) | bl;
    }

    private void renderScaledStack(UIContext context, int centerX, int centerY)
    {
        GuiGraphicsExtractor graphics = context.batcher.getContext();

        GuiMatrices.push(graphics);
        GuiMatrices.translate(graphics, centerX, centerY);
        GuiMatrices.scale(graphics, 3F, 3F);
        context.batcher.getContext().item(this.previewStack, -8, -8);
        GuiMatrices.pop(graphics);
    }

    private void renderStatusBadge(UIContext context, int frameIndex)
    {
        FontRenderer font = context.batcher.getFont();
        String badge;
        int color = Colors.LIGHTEST_GRAY;

        if (!this.validEffect)
        {
            badge = UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_PREVIEW_INVALID.get();
            color = INVALID_COLOR;
        }
        else if (!this.previewStack.isEmpty())
        {
            badge = UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_PREVIEW_ITEM.get();
        }
        else if (this.frames.size() > 1)
        {
            badge = UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_PREVIEW_FRAME.format(frameIndex + 1, this.frames.size()).get();
        }
        else
        {
            badge = UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_PREVIEW_STATIC.get();
        }

        int barTop = this.area.ey() - 16;

        context.batcher.box(this.area.x + 1, barTop, this.area.ex() - 1, this.area.ey() - 1, 0xbb0a0e15);
        context.batcher.textShadow(badge, this.area.x + 6, barTop + (15 - font.getHeight()) / 2, color);
    }
}
