package mchorse.bbs_mod.utils.skin;

import mchorse.bbs_mod.BBSMod;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/** Where the skins of players are kept, so a form of a player can use them. */
public final class SkinManager
{
    private static final String SKINS_SUBPATH = "models/playerskins";

    private SkinManager()
    {}

    public static File getSkinsFolder()
    {
        return BBSMod.getAssetsPath(SKINS_SUBPATH);
    }

    public static File getSkinFile(String playerName)
    {
        return new File(getSkinsFolder(), playerName + ".png");
    }

    public static void saveSkin(String playerName, byte[] bytes) throws IOException
    {
        /* The name comes from a command or from a packet: it must stay a file name inside the skins folder */
        if (!playerName.matches("[A-Za-z0-9_.+-]{1,64}") || playerName.contains(".."))
        {
            throw new IOException("Not a name for a skin: " + playerName);
        }

        if (bytes.length > SkinDownloader.MAX_BYTES)
        {
            throw new IOException("The skin is too big");
        }

        File folder = getSkinsFolder();

        if (!folder.exists())
        {
            folder.mkdirs();
        }

        Files.write(getSkinFile(playerName).toPath(), bytes);
    }
}
