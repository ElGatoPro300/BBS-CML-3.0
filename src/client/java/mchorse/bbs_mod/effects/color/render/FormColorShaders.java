package mchorse.bbs_mod.effects.color.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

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

    private final Map<Key, Optional<ShaderProgram>> programs = new HashMap<>();

    private record Key(ShaderProgram original, VertexFormat format)
    {}

    public ShaderProgram masked(ShaderProgram original, VertexFormat format)
    {
        if (ColorMaskUniformScope.supports(original.getGlRef()))
        {
            return original;
        }

        return this.programs.computeIfAbsent(new Key(original, format), this::create).orElse(original);
    }

    private Optional<ShaderProgram> create(Key key)
    {
        ResourceManager manager = MinecraftClient.getInstance().getResourceManager();
        String name = key.original().getName();

        try
        {
            Resource descriptor = manager.getResourceOrThrow(Identifier.ofVanilla("shaders/core/" + name + ".json"));
            JsonObject json;

            try (Reader reader = descriptor.getReader())
            {
                json = JsonParser.parseReader(reader).getAsJsonObject();
            }

            Map<Identifier, Resource> generated = new HashMap<>();
            String variant = "bbs_form/" + name + "_" + this.programs.size();
            this.stage(manager, generated, json, "vertex", ".vsh", variant);
            this.stage(manager, generated, json, "fragment", ".fsh", variant);
            generated.put(Identifier.ofVanilla("shaders/core/" + variant + ".json"), resource(descriptor, json.toString()));
            ResourceFactory factory = id -> Optional.ofNullable(generated.get(id)).or(() -> manager.getResource(id));

            return Optional.of(new ShaderProgram(factory, variant, key.format()));
        }
        catch (IOException | IllegalArgumentException failure)
        {
            LoggerFactory.getLogger("BBS/FormColor").warn("Spatial color effects unavailable for {}: {}", name, failure.getMessage());

            return Optional.empty();
        }
    }

    private void stage(ResourceManager manager, Map<Identifier, Resource> generated, JsonObject json,
        String stage, String extension, String variant) throws IOException
    {
        Identifier id = Identifier.of(json.get(stage).getAsString()).withPath(path -> "shaders/core/" + path + extension);
        Resource original = manager.getResourceOrThrow(id);
        String source;

        try (InputStream stream = original.getInputStream())
        {
            source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        Matcher main = MAIN.matcher(source);

        if (!main.find())
        {
            throw new IOException("Unrecognized native main function");
        }

        if (stage.equals("vertex"))
        {
            source = source.substring(0, main.start()) + "out vec3 bbsColorViewPosition;\n"
                + source.substring(main.start(), main.end())
                + "\nbbsColorViewPosition = (ModelViewMat * vec4(Position, 1.0)).xyz;\n" + source.substring(main.end());
        }
        else
        {
            Matcher sample = SAMPLE.matcher(source);

            if (!sample.find())
            {
                throw new IOException("Unrecognized native albedo sample");
            }

            source = source.substring(0, sample.start()) + "bbsApplyColorMask(" + sample.group() + ")" + source.substring(sample.end());
            main = MAIN.matcher(source);
            main.find();
            String includes = "#moj_import <bbs:bbs_color_adjustments.glsl>\n"
                + "#moj_import <bbs:bbs_surface_color.glsl>\n#moj_import <bbs:bbs_color_mask.glsl>\n";
            source = source.substring(0, main.start()) + includes + source.substring(main.start());
        }

        generated.put(Identifier.ofVanilla("shaders/core/" + variant + extension), resource(original, source));
        json.addProperty(stage, variant);
    }

    private static Resource resource(Resource original, String source)
    {
        byte[] bytes = source.getBytes(StandardCharsets.UTF_8);

        return new Resource(original.getPack(), () -> new ByteArrayInputStream(bytes));
    }

    @Override
    public void close()
    {
        this.programs.values().forEach(program -> program.ifPresent(ShaderProgram::close));
        this.programs.clear();
    }
}
