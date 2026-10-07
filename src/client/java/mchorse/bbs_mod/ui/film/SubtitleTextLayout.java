package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.StringUtils;

import java.util.ArrayList;
import java.util.List;

/** Shared measured content; placement uses the resulting composed surface bounds. */
public record SubtitleTextLayout(List<String> lines, float textWidth, float textHeight,
    Texture image, float imageWidth, float imageHeight, float width, float height, float padding)
{
    public static SubtitleTextLayout measure(Subtitle subtitle, FontRenderer font)
    {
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
        float height = (lines.size() - 1) * subtitle.lineHeight + font.getHeight();
        Texture image = subtitle.image == null ? null : BBSModClient.getTextures().getTexture(subtitle.image);
        if (image == BBSModClient.getTextures().getError() || image != null && image.height <= 0)
        {
            image = null;
        }
        float imageHeight = image == null ? 0F : Math.max(font.getHeight(), subtitle.lineHeight) * subtitle.imageScale;
        float imageWidth = image == null ? 0F : image.width * imageHeight / image.height;
        float padding = Math.max(5F, subtitle.backgroundOffset + subtitle.shadow + 1F);
        return new SubtitleTextLayout(List.copyOf(lines), width, height, image, imageWidth, imageHeight,
            width + (imageHeight > 0F ? imageWidth + 6F : 0F), Math.max(height, imageHeight), padding);
    }
}
