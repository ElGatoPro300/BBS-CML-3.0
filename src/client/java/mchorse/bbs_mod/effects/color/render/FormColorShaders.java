package mchorse.bbs_mod.effects.color.render;

import net.minecraft.client.gl.ShaderProgram;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Scoped variants of native programs preserve their lighting, alpha tests and vertex formats. */
public final class FormColorShaders implements AutoCloseable
{
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{");
    private static final Pattern SAMPLE = Pattern.compile("texture\\(\\s*Sampler0\\s*,\\s*(texCoord0|texCoord)\\s*\\)");

    private final Map<Key, Optional<ShaderProgram>> programs = new HashMap<>();

    private record Key(ShaderProgram original, VertexFormat format)
    {}

    public ShaderProgram masked(ShaderProgram original, VertexFormat format)
    {
        return original;
    }

    @Override
    public void close()
    {
        this.programs.clear();
    }
}
