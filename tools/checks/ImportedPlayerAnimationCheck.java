import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.MolangHelper;
import mchorse.bbs_mod.cubic.animation.PlayerMolangQueries;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Loads and samples the private experiment without opening Minecraft or an OpenGL window. */
public class ImportedPlayerAnimationCheck
{
    private static final Pattern QUERIES = Pattern.compile("(?i)\\b(?:q|query)\\.([a-z_][a-z0-9_]*)");

    public static void main(String[] args) throws Exception
    {
        Path modelPath;
        if (args.length > 0)
        {
            modelPath = Path.of(args[0]);
        }
        else
        {
            JsonObject storage = JsonParser.parseString(Files.readString(Path.of("run/config/bbs/storage.json"))).getAsJsonObject();
            modelPath = Path.of(storage.getAsJsonObject("library").get("path").getAsString())
                .resolve("assets/models/player/steve_as112_experimental/model.bbs.json");
        }
        MolangParser parser = new MolangParser();
        MolangHelper.registerVars(parser);
        PlayerMolangQueries.DEFAULT.apply(parser);
        Set<String> supported = new LinkedHashSet<>(parser.variables.keySet());
        supported.addAll(parser.functions.keySet());
        MapType raw = DataToString.mapFromString(Files.readString(modelPath));
        if (raw == null)
        {
            throw new AssertionError("The model is not valid BBS data");
        }
        Set<String> expressions = new LinkedHashSet<>();
        collect(raw.getMap("animations"), expressions);
        Map<String, String> rejected = new LinkedHashMap<>();
        Set<String> unresolved = new LinkedHashSet<>();
        for (String expression : expressions)
        {
            Matcher matcher = QUERIES.matcher(expression);
            while (matcher.find())
            {
                String name = "query." + matcher.group(1).toLowerCase(Locale.ROOT);
                if (!supported.contains(name))
                {
                    unresolved.add(name);
                }
            }
            try
            {
                parser.parseExpression(expression);
            }
            catch (Exception error)
            {
                rejected.put(expression, error.getMessage());
            }
        }
        CubicLoader.LoadingInfo loaded;
        try (InputStream stream = Files.newInputStream(modelPath))
        {
            loaded = new CubicLoader().load(parser, stream, modelPath.toString());
        }
        if (loaded.model == null || loaded.animations == null)
        {
            throw new AssertionError("The model or its animations failed to load");
        }
        int samples = 0;
        for (Animation animation : loaded.animations.getAll())
        {
            for (float phase : new float[] {0F, 0.25F, 0.5F, 0.75F, 1.25F})
            {
                loaded.model.resetPose();
                loaded.model.apply(null, animation, animation.getLengthInTicks() * phase, 1F, 0F, false);
                for (ModelGroup group : loaded.model.getAllGroups())
                {
                    if (!group.current.translate.isFinite() || !group.current.rotate.isFinite() || !group.current.scale.isFinite())
                    {
                        throw new AssertionError("Invalid transform: " + animation.id + "/" + group.id + " at " + phase);
                    }
                }
                samples++;
            }
        }
        JsonObject report = new JsonObject();
        report.addProperty("model", modelPath.toString());
        report.addProperty("animations", loaded.animations.getAll().size());
        report.addProperty("finite_pose_samples", samples);
        report.addProperty("unique_expressions", expressions.size());
        report.add("unparsed_expressions", new Gson().toJsonTree(rejected));
        report.add("unsupported_queries", new Gson().toJsonTree(unresolved));
        Path output = Path.of("build/imported-player-validation.json");
        Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(report));
        System.out.println("PASS: " + loaded.animations.getAll().size() + " animations loaded; " + samples + " finite pose samples");
        System.out.println("Compatibility: " + rejected.size() + " unparsed expressions; " + unresolved.size() + " unsupported queries; " + output);
    }

    private static void collect(MapType animations, Set<String> expressions)
    {
        for (String name : animations.keys())
        {
            MapType groups = animations.getMap(name).getMap("groups");
            for (String bone : groups.keys())
            {
                MapType channels = groups.getMap(bone);
                for (String channel : channels.keys())
                {
                    for (BaseType frame : channels.getList(channel))
                    {
                        ListType values = frame.asList();
                        for (int index = 2; index < values.size(); index++)
                        {
                            if (values.get(index).isString())
                            {
                                expressions.add(values.get(index).asString());
                            }
                        }
                    }
                }
            }
        }
    }
}
