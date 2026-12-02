package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Per-keyframe texture tweening parameters.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public class TextureTweenSettings extends ValueGroup
{
    public static final String KEY_MODE = "texture_tween_mode";
    public static final String KEY_ORIGIN_X = "texture_tween_origin_x";
    public static final String KEY_ORIGIN_Y = "texture_tween_origin_y";
    public static final String KEY_ORIGIN_Z = "texture_tween_origin_z";
    public static final String KEY_FLASH = "texture_tween_flash";
    public static final String KEY_FLASH_COLOR = "texture_tween_flash_color";
    public static final String KEY_REPLACE = "texture_tween_replace";
    public static final String KEY_REVERSE = "texture_tween_reverse";
    public static final String KEY_BLOCK_SIZE = "texture_tween_block_size";
    public static final String KEY_PBR_GLOW = "texture_tween_pbr_glow";
    public static final String KEY_PBR_GLOW_STRENGTH = "texture_tween_pbr_glow_strength";
    public static final String KEY_PBR_FORMAT = "texture_tween_pbr_format";
    public static final String KEY_EDGE_HARDNESS = "texture_tween_edge_hardness";

    public static final int DEFAULT_MODE = TextureTweenMode.DIRECT_REPLACEMENT;
    public static final float DEFAULT_ORIGIN = 0.5F;
    public static final int DEFAULT_FLASH_COLOR = 0xFFFFFF;
    public static final int DEFAULT_BLOCK_SIZE = 1;
    public static final float DEFAULT_PBR_GLOW_STRENGTH = 1F;
    public static final int DEFAULT_PBR_FORMAT = TextureTweenPbrFormat.BOTH;
    public static final float DEFAULT_EDGE_HARDNESS = 0F;

    private final ValueInt mode = new ValueInt(KEY_MODE, DEFAULT_MODE, TextureTweenMode.COLOR_BLEND, TextureTweenMode.DIRECT_REPLACEMENT);
    private final ValueFloat originX = new ValueFloat(KEY_ORIGIN_X, DEFAULT_ORIGIN, 0F, 1F);
    private final ValueFloat originY = new ValueFloat(KEY_ORIGIN_Y, DEFAULT_ORIGIN, 0F, 1F);
    private final ValueFloat originZ = new ValueFloat(KEY_ORIGIN_Z, DEFAULT_ORIGIN, 0F, 1F);
    private final ValueBoolean flash = new ValueBoolean(KEY_FLASH, false);
    private final ValueInt flashColor = new ValueInt(KEY_FLASH_COLOR, DEFAULT_FLASH_COLOR).color();
    private final ValueBoolean replace = new ValueBoolean(KEY_REPLACE, false);
    private final ValueBoolean reverse = new ValueBoolean(KEY_REVERSE, false);
    private final ValueInt blockSize = new ValueInt(KEY_BLOCK_SIZE, DEFAULT_BLOCK_SIZE, 1, 64);
    private final ValueBoolean pbrGlow = new ValueBoolean(KEY_PBR_GLOW, false);
    private final ValueFloat pbrGlowStrength = new ValueFloat(KEY_PBR_GLOW_STRENGTH, DEFAULT_PBR_GLOW_STRENGTH, 0F, 2F);
    private final ValueInt pbrFormat = new ValueInt(KEY_PBR_FORMAT, DEFAULT_PBR_FORMAT, TextureTweenPbrFormat.LAB_PBR, TextureTweenPbrFormat.BOTH);
    private final ValueFloat edgeHardness = new ValueFloat(KEY_EDGE_HARDNESS, DEFAULT_EDGE_HARDNESS, 0F, 1F);

    public TextureTweenSettings()
    {
        super("texture_tween");

        this.add(this.mode);
        this.add(this.originX);
        this.add(this.originY);
        this.add(this.originZ);
        this.add(this.flash);
        this.add(this.flashColor);
        this.add(this.replace);
        this.add(this.reverse);
        this.add(this.blockSize);
        this.add(this.pbrGlow);
        this.add(this.pbrGlowStrength);
        this.add(this.pbrFormat);
        this.add(this.edgeHardness);
    }

    public static TextureTweenSettings of(Keyframe<?> keyframe)
    {
        return keyframe == null ? null : keyframe.getTextureTweenSettings();
    }

    public int getMode()
    {
        return TextureTweenMode.clamp(this.mode.get());
    }

    public void setMode(int mode)
    {
        this.mode.set(TextureTweenMode.clamp(mode));
    }

    public float getOriginX()
    {
        return clamp01(this.originX.get());
    }

    public void setOriginX(float originX)
    {
        this.originX.set(clamp01(originX));
    }

    public float getOriginY()
    {
        return clamp01(this.originY.get());
    }

    public void setOriginY(float originY)
    {
        this.originY.set(clamp01(originY));
    }

    public float getOriginZ()
    {
        return clamp01(this.originZ.get());
    }

    public void setOriginZ(float originZ)
    {
        this.originZ.set(clamp01(originZ));
    }

    public boolean isFlash()
    {
        return this.flash.get();
    }

    public void setFlash(boolean flash)
    {
        this.flash.set(flash);
    }

    public int getFlashColor()
    {
        return this.flashColor.get() & 0xFFFFFF;
    }

    public void setFlashColor(int flashColor)
    {
        this.flashColor.set(flashColor & 0xFFFFFF);
    }

    public boolean isReplace()
    {
        return this.replace.get();
    }

    public void setReplace(boolean replace)
    {
        this.replace.set(replace);
    }

    public boolean isReverse()
    {
        return this.reverse.get();
    }

    public void setReverse(boolean reverse)
    {
        this.reverse.set(reverse);
    }

    public int getBlockSize()
    {
        return clampBlockSize(this.blockSize.get());
    }

    public void setBlockSize(int blockSize)
    {
        this.blockSize.set(clampBlockSize(blockSize));
    }

    public boolean isPbrGlow()
    {
        return this.pbrGlow.get();
    }

    public void setPbrGlow(boolean pbrGlow)
    {
        this.pbrGlow.set(pbrGlow);
    }

    public float getPbrGlowStrength()
    {
        return clampGlowStrength(this.pbrGlowStrength.get());
    }

    public void setPbrGlowStrength(float pbrGlowStrength)
    {
        this.pbrGlowStrength.set(clampGlowStrength(pbrGlowStrength));
    }

    public int getPbrFormat()
    {
        return TextureTweenPbrFormat.clamp(this.pbrFormat.get());
    }

    public void setPbrFormat(int pbrFormat)
    {
        this.pbrFormat.set(TextureTweenPbrFormat.clamp(pbrFormat));
    }

    /** @return how sharp the edge of the dissipation is, from 0 (the soft band) to 1 (pixel-hard) */
    public float getEdgeHardness()
    {
        return clamp01(this.edgeHardness.get());
    }

    public void setEdgeHardness(float edgeHardness)
    {
        this.edgeHardness.set(clamp01(edgeHardness));
    }

    /** These settings as the generator takes them. */
    public TextureTweenStyle style()
    {
        return new TextureTweenStyle(
            this.getMode(),
            this.isReverse(),
            this.getBlockSize(),
            this.isFlash(),
            this.getFlashColor(),
            this.isPbrGlow(),
            this.getPbrGlowStrength(),
            TextureTweenPbrFormat.writesLabPbr(this.getPbrFormat()) ? 1F : 0F,
            TextureTweenPbrFormat.writesSeusPbr(this.getPbrFormat()) ? 1F : 0F,
            this.isReplace(),
            this.getOriginX(),
            this.getOriginY(),
            this.getOriginZ(),
            this.getEdgeHardness()
        );
    }

    public void copyFrom(TextureTweenSettings other)
    {
        if (other == null)
        {
            return;
        }

        this.preNotify();
        this.copyValues(other);
        this.postNotify();
    }

    public void copyValues(TextureTweenSettings other)
    {
        if (other == null)
        {
            return;
        }

        this.mode.set(other.getMode());
        this.originX.set(other.getOriginX());
        this.originY.set(other.getOriginY());
        this.originZ.set(other.getOriginZ());
        this.flash.set(other.isFlash());
        this.flashColor.set(other.getFlashColor());
        this.replace.set(other.isReplace());
        this.reverse.set(other.isReverse());
        this.blockSize.set(other.getBlockSize());
        this.pbrGlow.set(other.isPbrGlow());
        this.pbrGlowStrength.set(other.getPbrGlowStrength());
        this.pbrFormat.set(other.getPbrFormat());
        this.edgeHardness.set(other.getEdgeHardness());
    }

    public boolean isDefault()
    {
        return this.getMode() == DEFAULT_MODE
            && Float.compare(this.getOriginX(), DEFAULT_ORIGIN) == 0
            && Float.compare(this.getOriginY(), DEFAULT_ORIGIN) == 0
            && Float.compare(this.getOriginZ(), DEFAULT_ORIGIN) == 0
            && !this.isFlash()
            && this.getFlashColor() == DEFAULT_FLASH_COLOR
            && !this.isReplace()
            && !this.isReverse()
            && this.getBlockSize() == DEFAULT_BLOCK_SIZE
            && !this.isPbrGlow()
            && Float.compare(this.getPbrGlowStrength(), DEFAULT_PBR_GLOW_STRENGTH) == 0
            && this.getPbrFormat() == DEFAULT_PBR_FORMAT
            && Float.compare(this.getEdgeHardness(), DEFAULT_EDGE_HARDNESS) == 0;
    }

    public void writeToKeyframeData(MapType data)
    {
        data.putInt(KEY_MODE, this.getMode());
        data.putFloat(KEY_ORIGIN_X, this.getOriginX());
        data.putFloat(KEY_ORIGIN_Y, this.getOriginY());
        data.putFloat(KEY_ORIGIN_Z, this.getOriginZ());
        data.putBool(KEY_FLASH, this.isFlash());
        data.putString(KEY_FLASH_COLOR, new Color().set(this.getFlashColor(), false).stringify(false));
        data.putBool(KEY_REPLACE, this.isReplace());
        data.putBool(KEY_REVERSE, this.isReverse());
        data.putInt(KEY_BLOCK_SIZE, this.getBlockSize());
        data.putBool(KEY_PBR_GLOW, this.isPbrGlow());
        data.putFloat(KEY_PBR_GLOW_STRENGTH, this.getPbrGlowStrength());
        data.putInt(KEY_PBR_FORMAT, this.getPbrFormat());
        data.putFloat(KEY_EDGE_HARDNESS, this.getEdgeHardness());
    }

    public void readFromKeyframeData(MapType data)
    {
        if (data.has(KEY_MODE))
        {
            this.mode.set(TextureTweenMode.clamp(data.getInt(KEY_MODE)));
        }

        if (data.has(KEY_ORIGIN_X))
        {
            this.originX.set(clamp01(data.getFloat(KEY_ORIGIN_X)));
        }

        if (data.has(KEY_ORIGIN_Y))
        {
            this.originY.set(clamp01(data.getFloat(KEY_ORIGIN_Y)));
        }

        if (data.has(KEY_ORIGIN_Z))
        {
            this.originZ.set(clamp01(data.getFloat(KEY_ORIGIN_Z)));
        }

        if (data.has(KEY_FLASH))
        {
            this.flash.set(data.getBool(KEY_FLASH));
        }

        if (data.has(KEY_FLASH_COLOR))
        {
            this.flashColor.set(parseFlashColor(data));
        }

        if (data.has(KEY_REPLACE))
        {
            this.replace.set(data.getBool(KEY_REPLACE));
        }

        if (data.has(KEY_REVERSE))
        {
            this.reverse.set(data.getBool(KEY_REVERSE));
        }

        if (data.has(KEY_BLOCK_SIZE))
        {
            this.blockSize.set(clampBlockSize(data.getInt(KEY_BLOCK_SIZE)));
        }

        if (data.has(KEY_PBR_GLOW))
        {
            this.pbrGlow.set(data.getBool(KEY_PBR_GLOW));
        }

        if (data.has(KEY_PBR_GLOW_STRENGTH))
        {
            this.pbrGlowStrength.set(clampGlowStrength(data.getFloat(KEY_PBR_GLOW_STRENGTH)));
        }

        if (data.has(KEY_PBR_FORMAT))
        {
            this.pbrFormat.set(TextureTweenPbrFormat.clamp(data.getInt(KEY_PBR_FORMAT)));
        }

        if (data.has(KEY_EDGE_HARDNESS))
        {
            this.edgeHardness.set(clamp01(data.getFloat(KEY_EDGE_HARDNESS)));
        }
    }

    public boolean sameValues(TextureTweenSettings other)
    {
        if (other == null)
        {
            return false;
        }

        return this.getMode() == other.getMode()
            && Float.compare(this.getOriginX(), other.getOriginX()) == 0
            && Float.compare(this.getOriginY(), other.getOriginY()) == 0
            && Float.compare(this.getOriginZ(), other.getOriginZ()) == 0
            && this.isFlash() == other.isFlash()
            && this.getFlashColor() == other.getFlashColor()
            && this.isReplace() == other.isReplace()
            && this.isReverse() == other.isReverse()
            && this.getBlockSize() == other.getBlockSize()
            && this.isPbrGlow() == other.isPbrGlow()
            && Float.compare(this.getPbrGlowStrength(), other.getPbrGlowStrength()) == 0
            && this.getPbrFormat() == other.getPbrFormat()
            && Float.compare(this.getEdgeHardness(), other.getEdgeHardness()) == 0;
    }

    private static int parseFlashColor(MapType data)
    {
        String stringValue = data.getString(KEY_FLASH_COLOR);

        if (stringValue != null && !stringValue.isEmpty())
        {
            return Colors.parse(stringValue, DEFAULT_FLASH_COLOR) & 0xFFFFFF;
        }

        return data.getInt(KEY_FLASH_COLOR, DEFAULT_FLASH_COLOR) & 0xFFFFFF;
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }

    private static int clampBlockSize(int value)
    {
        return Math.max(1, Math.min(64, value));
    }

    private static float clampGlowStrength(float value)
    {
        return Math.max(0F, Math.min(2F, value));
    }
}
