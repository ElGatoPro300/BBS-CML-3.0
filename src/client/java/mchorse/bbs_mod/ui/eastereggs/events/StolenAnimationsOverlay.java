package mchorse.bbs_mod.ui.eastereggs.events;

import mchorse.bbs_mod.eastereggs.events.StolenAnimationsState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.eastereggs.IEasterEggOverlay;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;

import org.joml.Matrix3x2fStack;

import mchorse.bbs_mod.graphics.GlState;

/**
 * Ominous emerald-green cinematic easter egg overlay triggered when importing a project:
 * displays the emerald hooded iron mask and reveals "All of you have lived stolen animations..."
 */
public class StolenAnimationsOverlay implements IEasterEggOverlay
{
    private static final Link EMBLEM_TEXTURE = Link.assets("textures/emerald_mask.png");

    private static final int EMERALD_WHITE = 0xFFE4FFF0;
    private static final int EMERALD_BRIGHT = 0xFF40F598;
    private static final int EMERALD_DEEP = 0xFF0B6E3B;
    private static final int VEIL_DARK = 0xFF031009;
    private static final int TEXT_SHADOW = 0xFF021A0E;

    private final StolenAnimationsState state = new StolenAnimationsState();

    @Override
    public void trigger()
    {
        this.state.trigger(System.nanoTime());
        this.playOminousSound();
    }

    @Override
    public void stop()
    {
        this.state.stop();
    }

    @Override
    public void render(UIRenderingContext context, int width, int height)
    {
        StolenAnimationsState.Snapshot snapshot = this.state.sample(System.nanoTime());

        if (snapshot == null || width <= 0 || height <= 0)
        {
            return;
        }

        Batcher2D batcher = context.batcher;
        Matrix3x2fStack matrices = batcher.getContext().pose();
        float alpha = snapshot.masterAlpha();

        GlState._enableBlend(0);
        GlState._blendFuncSeparate(770, 771, 1, 0);

        /* Ominous dark emerald vignette across top & bottom */
        batcher.gradientVBox(0, 0, width, height * 0.45F, Colors.setA(VEIL_DARK, alpha * 0.72F), Colors.setA(VEIL_DARK, alpha * 0.18F));
        batcher.gradientVBox(0, height * 0.45F, width, height, Colors.setA(VEIL_DARK, alpha * 0.18F), Colors.setA(VEIL_DARK, alpha * 0.65F));

        this.drawRisingEmbers(batcher, width, height, snapshot);

        float cx = Math.round(width * 0.5F);
        float emblemY = Math.round(Math.max(66F, height * 0.22F));
        float emblemSize = Math.round(58F * snapshot.emblemScale());
        float emblemHalf = Math.round(emblemSize * 0.5F);

        /* Pulsing emerald halo behind the pixel-art mask */
        batcher.dropCircleShadow(
            Math.round(cx),
            Math.round(emblemY),
            Math.round(emblemHalf * 1.45F),
            Math.round(emblemHalf * 0.85F),
            24,
            Colors.setA(EMERALD_BRIGHT, alpha * 0.42F * snapshot.pulse()),
            0
        );

        Texture texture = context.getTextures().getTexture(EMBLEM_TEXTURE);
        batcher.fullTexturedBox(texture, Colors.setA(Colors.WHITE, alpha), Math.round(cx - emblemHalf), Math.round(emblemY - emblemHalf), emblemSize, emblemSize);

        /* Dramatic emerald divider lines + slow quote reveal */
        this.drawQuoteBlock(batcher, matrices, cx, emblemY + emblemHalf + 18F, width, snapshot);
    }

    private void drawRisingEmbers(Batcher2D batcher, int width, int height, StolenAnimationsState.Snapshot snapshot)
    {
        for (int i = 0; i < StolenAnimationsState.EMBER_COUNT; i++)
        {
            float yf = StolenAnimationsState.emberYFactor(i, snapshot.elapsed());

            if (yf < 0.02F || yf > 0.98F)
            {
                continue;
            }

            float xf = StolenAnimationsState.emberXFactor(i, snapshot.elapsed());
            float x = Math.round(xf * width);
            float y = Math.round(yf * height);
            float size = StolenAnimationsState.emberSize(i);
            float emberAlpha = snapshot.masterAlpha() * (0.45F + 0.35F * (float) Math.sin(snapshot.elapsed() * 4F + i));
            int color = Colors.setA((i % 2 == 0) ? EMERALD_BRIGHT : EMERALD_WHITE, emberAlpha);

            batcher.box(x, y, x + size, y + size, color);
        }
    }

    private void drawQuoteBlock(Batcher2D batcher, Matrix3x2fStack matrices, float cx, float topY, int screenWidth, StolenAnimationsState.Snapshot snapshot)
    {
        String fullQuote = UIKeys.ACHIEVEMENTS_STOLEN_ANIMATIONS_QUOTE.get();
        int visibleChars = Math.min(fullQuote.length(), Math.round(fullQuote.length() * snapshot.quoteProgress()));
        String revealed = fullQuote.substring(0, visibleChars);

        FontRenderer font = batcher.getFont();
        float scale = 1.35F;
        int fullW = Math.round(font.getWidth(fullQuote) * scale);
        float maxW = Math.min(screenWidth - 48F, Math.max(220F, fullW + 44F));
        float halfLine = (maxW * 0.5F) * snapshot.lineExpand();
        float alpha = snapshot.masterAlpha();

        int lineEdge = Colors.setA(EMERALD_DEEP, 0F);
        int lineMid = Colors.setA(EMERALD_BRIGHT, alpha * 0.85F);

        /* Subtle dark emerald plate behind quote for crisp contrast */
        batcher.gradientHBox(cx - halfLine, topY, cx, topY + 26F, 0, Colors.setA(VEIL_DARK, alpha * 0.72F));
        batcher.gradientHBox(cx, topY, cx + halfLine, topY + 26F, Colors.setA(VEIL_DARK, alpha * 0.72F), 0);

        /* Top & bottom glowing emerald lines */
        batcher.gradientHBox(cx - halfLine, topY, cx, topY + 1.5F, lineEdge, lineMid);
        batcher.gradientHBox(cx, topY, cx + halfLine, topY + 1.5F, lineMid, lineEdge);
        batcher.gradientHBox(cx - halfLine, topY + 25F, cx, topY + 26.5F, lineEdge, lineMid);
        batcher.gradientHBox(cx, topY + 25F, cx + halfLine, topY + 26.5F, lineMid, lineEdge);

        if (!revealed.isEmpty())
        {
            matrices.pushMatrix();
            matrices.translate(cx, topY + 8F);
            matrices.scale(scale, scale);

            /* Keep quote centered by full width so letters don't jitter as they type in */
            float tx = -font.getWidth(fullQuote) * 0.5F;
            batcher.text(revealed, tx + 1F, 1F, Colors.setA(TEXT_SHADOW, alpha), false);
            batcher.text(revealed, tx, 0F, Colors.setA(EMERALD_WHITE, alpha), false);

            matrices.popMatrix();
        }
    }

    private void playOminousSound()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc == null || mc.getSoundManager() == null)
        {
            return;
        }

        mc.getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.END_PORTAL_SPAWN), 0.55F, 0.42F));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.BEACON_DEACTIVATE), 0.65F, 0.55F));
    }
}
