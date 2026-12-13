package mchorse.bbs_mod.utils.skin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;

/** Finds where the skin of a player is, asking Mojang by the name of the player. */
public class MojangApiClient
{
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 10000;
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private static final String PROFILE_ENDPOINT = "https://api.mojang.com/users/profiles/minecraft/";
    private static final String SESSION_ENDPOINT = "https://sessionserver.mojang.com/session/minecraft/profile/";

    public String getSkinUrlFromName(String playerName) throws IOException
    {
        if (!PLAYER_NAME.matcher(playerName).matches())
        {
            throw new IOException("Not a player name: " + playerName);
        }

        String uuid = JsonParser.parseString(this.httpGet(PROFILE_ENDPOINT + playerName)).getAsJsonObject().get("id").getAsString();
        JsonObject profile = JsonParser.parseString(this.httpGet(SESSION_ENDPOINT + uuid)).getAsJsonObject();
        String encoded = profile.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
        JsonObject textures = JsonParser.parseString(new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8)).getAsJsonObject();

        return textures.getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
    }

    private String httpGet(String address) throws IOException
    {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();

        connection.setRequestMethod("GET");
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);

        if (connection.getResponseCode() != 200)
        {
            throw new IOException("No skin found for " + address);
        }

        try (InputStream stream = connection.getInputStream())
        {
            return new String(stream.readNBytes(MAX_RESPONSE_BYTES), StandardCharsets.UTF_8);
        }
    }
}
