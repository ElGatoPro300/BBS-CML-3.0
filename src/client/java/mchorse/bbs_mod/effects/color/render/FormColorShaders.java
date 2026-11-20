package mchorse.bbs_mod.effects.color.render;

import net.minecraft.client.Minecraft;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Scoped variants of native programs preserve their lighting, alpha tests and vertex formats. */
public final class FormColorShaders implements AutoCloseable
{
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{");
    private static final Pattern SAMPLE = Pattern.compile("texture\\(\\s*Sampler0\\s*,\\s*(texCoord0|texCoord)\\s*\\)");

    private final Map<Key, Optional<GlProgram>> programs = new HashMap<>();

    private record Key(GlProgram original, VertexFormat format)
    {}

    public GlProgram masked(GlProgram original, VertexFormat format)
    {
        return original;
    }

    @Override
    public void close()
    {
        this.programs.clear();
    }
}
