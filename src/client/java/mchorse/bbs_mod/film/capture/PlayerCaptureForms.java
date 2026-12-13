package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.entity.player.PlayerEntity;

import com.mojang.authlib.GameProfile;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The form of a player captured in a take: a mob form of the vanilla player (its name, uuid and
 * arm model), or an editable Steve / Alex model form that wears the skin of the player. The skin
 * of a model form is looked up in the skins folder first, and downloaded from Mojang when it is
 * not there, so the form shows it as soon as it arrives.
 */
public final class PlayerCaptureForms
{
    private static final String SKINS_FOLDER = "models/playerskins";
    private static final String SESSION_URL = "https://sessionserver.mojang.com/session/minecraft/profile/";

    private PlayerCaptureForms()
    {}

    public static Form create(PlayerEntity target, boolean modelForm)
    {
        if (target == null)
        {
            return null;
        }

        return modelForm ? createModelForm(target) : createMobForm(target);
    }

    private static boolean isSlim(PlayerEntity target)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client.getNetworkHandler() == null)
        {
            return false;
        }

        PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(target.getUuid());

        return entry != null && entry.getSkinTextures().model() == SkinTextures.Model.SLIM;
    }

    private static MobForm createMobForm(PlayerEntity target)
    {
        MobForm form = new MobForm();
        GameProfile profile = target.getGameProfile();

        form.mobID.set("minecraft:player");
        form.mobNBT.set(EntityFormCapture.lookNbt(target));
        form.playerName.set(profile.getName() == null ? "" : profile.getName());
        form.playerUuid.set(profile.getId() == null ? "" : profile.getId().toString());
        form.slim.set(isSlim(target));

        return form;
    }

    private static ModelForm createModelForm(PlayerEntity target)
    {
        ModelForm form = new ModelForm();
        GameProfile profile = target.getGameProfile();
        File file = skinFile(profile.getName());

        form.model.set(isSlim(target) ? "player/alex" : "player/steve");

        if (file != null && file.isFile())
        {
            form.texture.set(BBSMod.getProvider().getLink(file));
        }
        else if (file != null && profile.getId() != null)
        {
            downloadSkin(profile.getId(), file, form);
        }

        return form;
    }

    private static File skinFile(String name)
    {
        /* The name comes from the server: only what a player name can hold becomes part of a path */
        return name == null || !name.matches("[A-Za-z0-9_]{1,16}") ? null : new File(BBSMod.getAssetsPath(SKINS_FOLDER), name + ".png");
    }

    /** Downloads the skin away from the game thread and puts it on the form once it is saved. */
    private static void downloadSkin(UUID uuid, File file, ModelForm form)
    {
        CompletableFuture.runAsync(() ->
        {
            try
            {
                byte[] bytes = readUrl(skinUrl(uuid));

                file.getParentFile().mkdirs();
                Files.write(file.toPath(), bytes);

                MinecraftClient.getInstance().execute(() ->
                {
                    Link link = BBSMod.getProvider().getLink(file);

                    if (link != null)
                    {
                        form.texture.set(link);
                    }
                });
            }
            catch (Exception exception)
            {
                /* No skin: the form keeps the default one */
            }
        });
    }

    private static String skinUrl(UUID uuid) throws Exception
    {
        String text = new String(readUrl(SESSION_URL + uuid.toString().replace("-", "")), StandardCharsets.UTF_8);
        JsonObject profile = JsonParser.parseString(text).getAsJsonObject();
        String encoded = profile.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
        JsonObject textures = JsonParser.parseString(new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8)).getAsJsonObject();

        return textures.getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
    }

    private static byte[] readUrl(String address) throws Exception
    {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();

        connection.setRequestMethod("GET");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(15000);

        try (InputStream stream = connection.getInputStream())
        {
            return stream.readAllBytes();
        }
    }
}
