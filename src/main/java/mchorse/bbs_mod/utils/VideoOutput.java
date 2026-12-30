package mchorse.bbs_mod.utils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Name and encoder arguments of an exported video. The video is called like its film, and takes a number when
 * that name is in use, so an export never replaces another one.
 */
public final class VideoOutput
{
    private static final String NAME = "%NAME%";
    private static final int MAX_NAME_LENGTH = 120;

    /** Not allowed in file names; the percent sign would be read as a pattern by the encoder. */
    private static final Pattern FORBIDDEN = Pattern.compile("[\\\\/:*?\"<>|%\\p{Cntrl}]");
    private static final Pattern RESERVED = Pattern.compile("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?");

    public final String name;
    public final List<String> arguments;

    /**
     * @param template encoder arguments, with variables like %NAME% in them
     * @param variables values of the variables, except for the name
     */
    public static VideoOutput create(File folder, String name, String template, Map<String, String> variables)
    {
        List<String> arguments = fillArguments(template, variables);
        String candidate = name;

        for (int i = 2; isTaken(folder, arguments, candidate); i++)
        {
            candidate = name + "_" + i;
        }

        String free = candidate;

        arguments.replaceAll((argument) -> argument.replace(NAME, free));

        return new VideoOutput(free, arguments);
    }

    /**
     * File name for the film with given ID, without its folders.
     *
     * @return an empty string when nothing usable is left
     */
    public static String getFilmName(String filmId)
    {
        if (filmId == null)
        {
            return "";
        }

        String name = FORBIDDEN.matcher(filmId.substring(filmId.lastIndexOf('/') + 1)).replaceAll("_");

        if (name.length() > MAX_NAME_LENGTH)
        {
            int end = Character.isHighSurrogate(name.charAt(MAX_NAME_LENGTH - 1)) ? MAX_NAME_LENGTH - 1 : MAX_NAME_LENGTH;

            name = name.substring(0, end);
        }

        /* Windows drops the dots and spaces at the end */
        name = name.strip().replaceAll("[. ]+$", "");

        /* A dash at the start would be read as an option by the encoder */
        return name.startsWith("-") || RESERVED.matcher(name).matches() ? "_" + name : name;
    }

    /** The variables are filled after splitting, so the spaces in their values don't break an argument in two. */
    private static List<String> fillArguments(String template, Map<String, String> variables)
    {
        List<String> arguments = new ArrayList<>();

        for (String argument : template.trim().split(" "))
        {
            for (Map.Entry<String, String> variable : variables.entrySet())
            {
                argument = argument.replace(variable.getKey(), variable.getValue());
            }

            arguments.add(argument);
        }

        return arguments;
    }

    private static boolean isTaken(File folder, List<String> arguments, String name)
    {
        for (String argument : arguments)
        {
            if (argument.contains(NAME) && isTaken(folder, argument.replace(NAME, name)))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isTaken(File folder, String output)
    {
        File file = new File(output);

        if (!file.isAbsolute())
        {
            file = new File(folder, output);
        }

        int pattern = file.getName().indexOf('%');

        if (pattern < 0)
        {
            return file.exists();
        }

        /* An image sequence (%04d) is many files that begin the same way */
        String prefix = file.getName().substring(0, pattern);
        String[] files = file.getParentFile().list((directory, other) -> other.startsWith(prefix));

        return files != null && files.length > 0;
    }

    private VideoOutput(String name, List<String> arguments)
    {
        this.name = name;
        this.arguments = arguments;
    }
}
