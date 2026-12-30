package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.text.render.FontMetrics;
import mchorse.bbs_mod.text.render.StyledTextArt;
import mchorse.bbs_mod.text.style.StyledText;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.text.style.TextLayout;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared measured content; placement uses the resulting composed surface bounds.
 *
 * @param art the letters of a text with a style, or {@code null} when the lines are drawn as the game does
 */
public record SubtitleTextLayout(StyledTextArt art, List<String> lines, float textWidth, float textHeight,
    Texture image, float imageWidth, float imageHeight, float width, float height, float padding)
{
    public static SubtitleTextLayout measure(Subtitle subtitle, FontRenderer font)
    {
        if (!subtitle.style.isPlain())
        {
            TextLayout layout = StyledText.layout(StyledText.letters(subtitle.label, subtitle.font, subtitle.style), subtitle.style, subtitle.maxWidth, subtitle.lineHeight, subtitle.alignment, new FontMetrics());

            return measure(subtitle, font, new StyledTextArt(layout, subtitle.style, 0F, 0F), List.of(), layout.getWidth(), layout.getHeight());
        }

        List<String> lines = new ArrayList<>();
        String label = StringUtils.processColoredText(subtitle.label);
        for (String paragraph : label.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1))
        {
            if (subtitle.maxWidth > 0 && !paragraph.isEmpty())
            {
                lines.addAll(font.wrap(paragraph, Math.max(1, subtitle.maxWidth)));
            }
            else
            {
                lines.add(paragraph);
            }
        }
        if (lines.isEmpty())
        {
            lines.add("");
        }
        float width = 0F;
        for (String line : lines)
        {
            width = Math.max(width, font.getWidth(line));
        }

        return measure(subtitle, font, null, lines, width, (lines.size() - 1) * subtitle.lineHeight + font.getHeight());
    }

    private static SubtitleTextLayout measure(Subtitle subtitle, FontRenderer font, StyledTextArt art, List<String> lines, float width, float height)
    {
        Texture image = subtitle.image == null ? null : BBSModClient.getTextures().getTexture(subtitle.image);
        if (image == BBSModClient.getTextures().getError() || image != null && image.height <= 0)
        {
            image = null;
        }
        float imageHeight = image == null ? 0F : Math.max(font.getHeight(), subtitle.lineHeight) * subtitle.imageScale;
        float imageWidth = image == null ? 0F : image.width * imageHeight / image.height;
        float padding = Math.max(5F, subtitle.backgroundOffset + 1F);

        for (TextLayer layer : TextLayer.of(subtitle.style))
        {
            padding = Math.max(padding, layer.reach() + 1F);
        }

        return new SubtitleTextLayout(art, List.copyOf(lines), width, height, image, imageWidth, imageHeight,
            width + (imageHeight > 0F ? imageWidth + 6F : 0F), Math.max(height, imageHeight), padding);
    }
}
