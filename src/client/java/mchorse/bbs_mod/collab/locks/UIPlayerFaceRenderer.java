package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Draws a two-layer player head portrait (base face + hat layer) with a fallback placeholder.
 */
public final class UIPlayerFaceRenderer
{
    private static final int SKIN_SIZE = 64;
    private static final int FACE_U1 = 8;
    private static final int FACE_V1 = 8;
    private static final int FACE_U2 = 16;
    private static final int FACE_V2 = 16;
    private static final int HAT_U1 = 40;
    private static final int HAT_V1 = 8;
    private static final int HAT_U2 = 48;
    private static final int HAT_V2 = 16;

    public static void draw(Batcher2D batcher, String name, UUID uuid, int x, int y, int size)
    {
        if (uuid != null && drawOnline(batcher, uuid, x, y, size))
        {
            return;
        }

        if (name != null && !name.isEmpty() && drawFallback(batcher, name, x, y, size))
        {
            return;
        }

        drawPlaceholder(batcher, x, y, size);
    }

    private static boolean drawOnline(Batcher2D batcher, UUID uuid, int x, int y, int size)
    {
        try
        {
            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc.getNetworkHandler() == null)
            {
                return false;
            }

            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(uuid);

            if (entry == null)
            {
                return false;
            }

            int glId = getTextureGlId(entry.getSkinTextures().body().texturePath());

            if (glId <= 0)
            {
                return false;
            }

            drawFace(batcher, glId, x, y, size);

            return true;
        }
        catch (Exception ignored)
        {
            return false;
        }
    }

    private static boolean drawFallback(Batcher2D batcher, String name, int x, int y, int size)
    {
        UUID offlineUuid = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
        int glId = getTextureGlId(DefaultSkinHelper.getSkinTextures(offlineUuid).body().texturePath());

        if (glId <= 0)
        {
            return false;
        }

        drawFace(batcher, glId, x, y, size);

        return true;
    }

    private static int getTextureGlId(Identifier id)
    {
        AbstractTexture texture = MinecraftClient.getInstance().getTextureManager().getTexture(id);

        return texture == null || texture.getGlTexture() == null ? -1 : ((GlTexture) texture.getGlTexture()).getGlId();
    }

    private static void drawFace(Batcher2D batcher, int glId, int x, int y, int size)
    {
        batcher.texturedBox(glId, -1, x, y, size, size, FACE_U1, FACE_V1, FACE_U2, FACE_V2, SKIN_SIZE, SKIN_SIZE);
        batcher.texturedBox(glId, -1, x, y, size, size, HAT_U1, HAT_V1, HAT_U2, HAT_V2, SKIN_SIZE, SKIN_SIZE);
    }

    private static void drawPlaceholder(Batcher2D batcher, int x, int y, int size)
    {
        batcher.box(x, y, x + size, y + size, Colors.A50 | Colors.GRAY);

        int icon = Math.max(8, size - 4);

        batcher.icon(Icons.USER, Colors.LIGHTER_GRAY, x + (size - icon) / 2, y + (size - icon) / 2);
    }

    private UIPlayerFaceRenderer()
    {}
}
