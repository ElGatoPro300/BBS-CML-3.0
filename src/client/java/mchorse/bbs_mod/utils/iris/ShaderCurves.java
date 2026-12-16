package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.Pair;

import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ShaderCurves
{
    private static final Map<String, ShaderVariable> VARIABLE_MAP = new HashMap<>();

    private static final Set<String> prohibitedVariables = new HashSet<>();
    private static final Set<String> prohibitedConstIdentifiers = new HashSet<>();

    public static final String BRIGHTNESS = "brightness";
    public static final String SUN_ROTATION = "sun_rotation";
    public static final String WEATHER = "weather";

    public static final String UNIFORM_IDENTIFIER = "bbs_";

    static
    {
        /* photon & Hysteria */
        prohibitedVariables.add("WATER_WAVE_ITERATIONS");
        prohibitedConstIdentifiers.add("get_luminance_from_exposure");
        prohibitedConstIdentifiers.add("get_exposure_from_luminance");
    }

    public static void reset()
    {
        VARIABLE_MAP.clear();
    }

    /**
     * Register a shader option already converted into an Iris 1.12 realtime uniform
     * ({@code realtime.properties} / {@code settingsUniform_*}).
     */
    public static void registerRealtimeVariable(String name, float defaultValue, boolean integer)
    {
        if (!BBSSettings.shaderCurvesEnabled.get() || name == null || name.isEmpty())
        {
            return;
        }

        VARIABLE_MAP.putIfAbsent(name, new ShaderVariable(name, defaultValue, integer, true));
    }

    /**
     * Look up a registered shader-curve variable by pack option name.
     */
    public static ShaderVariable getVariable(String name)
    {
        return name == null ? null : VARIABLE_MAP.get(name);
    }

    /**
     * Look up by map key when the key type is not statically {@link String}.
     */
    public static ShaderVariable getVariable(Object name)
    {
        return name instanceof String string ? VARIABLE_MAP.get(string) : null;
    }

    /**
     * Unmodifiable view of registered shader-curve variables.
     */
    public static Collection<ShaderVariable> getVariables()
    {
        return Collections.unmodifiableCollection(VARIABLE_MAP.values());
    }

    public static void finishLoading()
    {}

    /**
     * Clear per-frame uniform overrides after all camera passes of the frame have read them.
     */
    public static void endFrame()
    {
        for (ShaderVariable variable : VARIABLE_MAP.values())
        {
            variable.value = null;
        }
    }

    public static String processSource(String source)
    {
        if (!BBSSettings.shaderCurvesEnabled.get())
        {
            return source;
        }

        Map<String, ShaderVariable> variables = parseVariables(source);

        if (!variables.isEmpty())
        {
            removeIrrelevantVariables(source, variables);

            source = replaceMacroReferences(source, variables);
            source = removeConstFromRelevantVariables(source);
            source = insertUniforms(source, variables);

            for (ShaderVariable value : variables.values())
            {
                VARIABLE_MAP.putIfAbsent(value.name, value);
            }
        }

        return source;
    }

    private static void removeIrrelevantVariables(String source, Map<String, ShaderVariable> variables)
    {
        /* Remove irrelevant variables */
        List<String> filter = BBSRendering.getShadersSliderOptions();
        boolean allFloats = BBSSettings.shaderCurvesAllFloats == null || BBSSettings.shaderCurvesAllFloats.get();

        if (allFloats)
        {
            /* GLSL only requires compile-time constants for integers (array sizes, loop bounds);
             * floats are safe to drive via uniforms even when not marked as sliders. */
            variables.values().removeIf((v) -> v.integer && !filter.contains(v.name));
        }
        else
        {
            variables.values().removeIf((v) -> !filter.contains(v.name));
        }

        for (String prohibitedVariable : prohibitedVariables)
        {
            variables.remove(prohibitedVariable);
        }

        variables.keySet().removeIf((name) ->
        {
            ShaderVariable existing = VARIABLE_MAP.get(name);

            return existing != null && existing.realtime;
        });

        int index = 0;

        while ((index = source.indexOf("#", index + 1)) != -1)
        {
            int newLine = source.indexOf('\n', index);

            if (newLine >= 0)
            {
                String substr = source.substring(index, newLine);

                /* Only #if / #elif evaluate numeric macro values at compile time;
                 * #ifdef / #ifndef only test macro existence and stay valid with uniforms. */
                boolean valueConditional = (substr.startsWith("#if") && !substr.startsWith("#ifdef") && !substr.startsWith("#ifndef"))
                    || substr.startsWith("#elif");

                if (valueConditional)
                {
                    variables.values().removeIf((v) -> containsIdentifier(substr, v.name));
                }
                else if (substr.startsWith("#define"))
                {
                    final int WHITESPACE = 0, CHARACTERS = 1;
                    int iindex = 7;
                    int state = 0;
                    int switches = 0;

                    while (iindex < newLine - index)
                    {
                        char c = substr.charAt(iindex);

                        if (state == WHITESPACE && Character.isWhitespace(c))
                        {
                            state = CHARACTERS;
                            switches += 1;
                        }
                        else if (Character.isWhitespace(c))
                        {
                            state = WHITESPACE;
                        }

                        if (switches == 2)
                        {
                            break;
                        }

                        iindex += 1;
                    }

                    final String subsubstr = substr.substring(iindex);

                    variables.values().removeIf((v) -> containsIdentifier(subsubstr, v.name));
                }
            }
        }
    }

    private static boolean containsIdentifier(String haystack, String identifier)
    {
        int from = 0;

        while ((from = haystack.indexOf(identifier, from)) != -1)
        {
            int end = from + identifier.length();
            boolean leftOk = from == 0 || !isIdentifierPart(haystack.charAt(from - 1));
            boolean rightOk = end >= haystack.length() || !isIdentifierPart(haystack.charAt(end));

            if (leftOk && rightOk)
            {
                return true;
            }

            from = end;
        }

        return false;
    }

    private static Map<String, ShaderVariable> parseVariables(String source)
    {
        Map<String, ShaderVariable> variables = new HashMap<>();
        Pattern definePattern = Pattern.compile("^\\s*(?!//)\\s*#define +([\\w_]+) +(-?[\\d.]+) *// *(\\[|OptionAnnotatedSource)");
        int index = 0;

        while ((index = source.indexOf("#define", index)) != -1)
        {
            int newLine = source.indexOf("\n", index);

            if (newLine == -1)
            {
                newLine = source.length();
            }

            int lastNewLine = source.lastIndexOf('\n', index);
            String define = source.substring(lastNewLine != -1 ? lastNewLine : index, newLine).trim();
            Matcher matcher = definePattern.matcher(define);

            if (matcher.find())
            {
                String name = matcher.group(1);
                String defaultValue = matcher.group(2);
                boolean integer = !defaultValue.contains(".");
                ShaderVariable variable = new ShaderVariable(name, defaultValue, integer);

                variables.putIfAbsent(variable.name, variable);
            }

            index = newLine;
        }

        return variables;
    }

    private static String replaceMacroReferences(String source, Map<String, ShaderVariable> variables)
    {
        StringBuilder out = new StringBuilder(source.length());
        int length = source.length();
        int i = 0;
        boolean macro = false;

        while (i < length)
        {
            char c = source.charAt(i);

            if (c == '#') macro = true;
            if (c == '\n') macro = false;

            if (isIdentifierStart(c) && !macro)
            {
                int start = i;
                int j = i + 1;

                while (j < length && isIdentifierPart(source.charAt(j)))
                {
                    j++;
                }

                String identifier = source.substring(start, j);
                String replacement = variables.containsKey(identifier) ? UNIFORM_IDENTIFIER  + identifier : identifier;

                out.append(replacement);

                i = j;
            }
            else
            {
                out.append(c);

                i++;
            }
        }

        return out.toString();
    }

    private static boolean isIdentifierStart(char c)
    {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isIdentifierPart(char c)
    {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static String removeConstFromRelevantVariables(String source)
    {
        Pair<String, Set<String>> pair = removeConst(source, (s) -> s.contains("bbs_"));
        Set<String> deconst = pair.b;

        source = pair.a;

        for (String constIdentifier : prohibitedConstIdentifiers)
        {
            deconst.add(constIdentifier);
        }

        while (!deconst.isEmpty())
        {
            final Set<String> finalDeconst = deconst;

            pair = removeConst(source, (s) ->
            {
                for (String string : finalDeconst)
                {
                    if (s.contains(string)) return true;
                }

                return false;
            });
            source = pair.a;
            deconst = pair.b;
        }

        return source;
    }

    private static Pair<String, Set<String>> removeConst(String source, Function<String, Boolean> function)
    {
        Set<String> deconst = new HashSet<>();
        StringBuilder builder = new StringBuilder();
        int index = 0;
        int lastIndex = 0;

        while ((index = source.indexOf("const ", index + 1)) != -1)
        {
            int semicolon = source.indexOf(';', index);

            if (semicolon >= 0)
            {
                String substr = source.substring(index, semicolon);

                if (substr.indexOf('{') == -1 && function.apply(substr))
                {
                    builder.append(source, lastIndex, index);
                    builder.append(source, index + 6, semicolon);

                    int equals = substr.indexOf('=');
                    String sub = substr.substring(0, equals).trim();

                    equals = sub.lastIndexOf(' ');
                    sub = sub.substring(equals).trim();

                    deconst.add(sub);
                }
                else
                {
                    builder.append(source, lastIndex, semicolon);
                }
            }

            lastIndex = semicolon;
        }

        builder.append(source, lastIndex, source.length());

        return new Pair<>(builder.toString(), deconst);
    }

    private static String insertUniforms(String source, Map<String, ShaderVariable> variables)
    {
        int version = source.indexOf("#version");
        int nextNewLine = source.indexOf('\n', version);
        StringBuilder sb = new StringBuilder();

        for (ShaderVariable variable : variables.values())
        {
            sb.append(variable.toUniformDeclaration());
            sb.append('\n');
        }

        return source.substring(0, nextNewLine + 1) + sb + source.substring(nextNewLine + 1);
    }

    public static void addUniforms(List<CachedUniform> list)
    {
        BBSRendering.addUniforms(list, VARIABLE_MAP);
    }

    public static class ShaderVariable
    {
        public String name = "";
        public String uniformName = "";
        public boolean integer;
        public boolean realtime;
        public float defaultValue;
        public Float value;

        public ShaderVariable(String name, String defaultValue, boolean integer)
        {
            this(name, Float.parseFloat(defaultValue), integer, false);
        }

        public ShaderVariable(String name, float defaultValue, boolean integer, boolean realtime)
        {
            this.name = name;
            this.uniformName = realtime ? "settingsUniform_" + name : UNIFORM_IDENTIFIER + name;
            this.defaultValue = defaultValue;
            this.integer = integer;
            this.realtime = realtime;
        }

        public String toUniformDeclaration()
        {
            return "uniform " + (this.integer ? "int" : "float") + " " + this.uniformName + ";";
        }

        public float getValue()
        {
            return this.value == null ? this.defaultValue : this.value;
        }
    }
}
