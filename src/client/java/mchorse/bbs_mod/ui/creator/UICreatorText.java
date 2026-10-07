package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.CompoundKey;
import mchorse.bbs_mod.l10n.keys.FormatKey;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.l10n.keys.LangKey;
import mchorse.bbs_mod.ui.UIKeys;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** Preserves localized labels across project metadata and generated Java; literal user content remains literal. */
public final class UICreatorText
{
    private UICreatorText()
    {}

    public static void write(MapType data, String field, IKey label)
    {
        data.remove(field + "_key");
        data.remove(field + "_format");
        data.remove(field + "_parts");
        data.putString(field, label.get());

        if (label instanceof LangKey lang)
        {
            data.putString(field + "_key", lang.key);
        }
        else if (label instanceof FormatKey format)
        {
            MapType formatted = new MapType();
            write(formatted, "base", format.lang);
            ListType arguments = new ListType();

            for (Object argument : format.args)
            {
                MapType value = new MapType();
                write(value, "value", argument instanceof IKey key ? key : IKey.constant(String.valueOf(argument)));
                value.putString("kind", argument == null ? "null" : argument instanceof IKey ? "key" : argument.getClass().getSimpleName());
                arguments.add(value);
            }

            formatted.put("arguments", arguments);
            data.put(field + "_format", formatted);
        }
        else if (label instanceof CompoundKey compound)
        {
            ListType parts = new ListType();

            for (IKey key : compound.keys)
            {
                MapType part = new MapType();
                write(part, "value", key);
                parts.add(part);
            }

            data.put(field + "_parts", parts);
        }
    }

    public static IKey read(MapType data, String field, IKey fallback)
    {
        if (data.has(field + "_format"))
        {
            MapType formatted = data.getMap(field + "_format");
            ListType arguments = formatted.getList("arguments");
            Object[] values = new Object[arguments.size()];

            for (int i = 0; i < values.length; i++)
            {
                MapType argument = arguments.getMap(i);
                IKey value = read(argument, "value", IKey.EMPTY);
                values[i] = switch (argument.getString("kind"))
                {
                    case "key" -> value;
                    case "null" -> null;
                    case "Byte" -> Byte.valueOf(value.get());
                    case "Short" -> Short.valueOf(value.get());
                    case "Integer" -> Integer.valueOf(value.get());
                    case "Long" -> Long.valueOf(value.get());
                    case "Float" -> Float.valueOf(value.get());
                    case "Double" -> Double.valueOf(value.get());
                    case "Boolean" -> Boolean.valueOf(value.get());
                    case "Character" -> value.get().charAt(0);
                    default -> value.get();
                };
            }

            return read(formatted, "base", fallback).format(values);
        }

        if (data.has(field + "_parts"))
        {
            List<IKey> keys = new ArrayList<>();
            ListType parts = data.getList(field + "_parts");

            for (int i = 0; i < parts.size(); i++)
            {
                keys.add(read(parts.getMap(i), "value", IKey.EMPTY));
            }

            return IKey.comp(keys);
        }

        String key = data.getString(field + "_key", "");

        if (!key.isEmpty())
        {
            return L10n.lang(key);
        }

        return data.has(field) ? IKey.raw(data.getString(field)) : fallback;
    }

    public static String expression(IKey label)
    {
        if (label instanceof FormatKey format)
        {
            List<String> arguments = new ArrayList<>();

            for (Object argument : format.args)
            {
                if (argument instanceof IKey key)
                {
                    arguments.add(expression(key));
                }
                else if (argument == null)
                {
                    arguments.add("(Object) null");
                }
                else if (argument instanceof Character)
                {
                    arguments.add("\"" + escape(argument.toString()) + "\".charAt(0)");
                }
                else if (argument instanceof Number || argument instanceof Boolean)
                {
                    arguments.add(argument.getClass().getSimpleName() + ".valueOf(\"" + escape(argument.toString()) + "\")");
                }
                else
                {
                    arguments.add("\"" + escape(argument.toString()) + "\"");
                }
            }

            return expression(format.lang) + ".format(" + String.join(", ", arguments) + ")";
        }

        if (label instanceof CompoundKey compound)
        {
            List<String> parts = new ArrayList<>();

            for (IKey key : compound.keys)
            {
                parts.add(expression(key));
            }

            return "IKey.comp(java.util.List.of(" + String.join(", ", parts) + "))";
        }

        if (label instanceof LangKey lang)
        {
            for (Field field : UIKeys.class.getFields())
            {
                if (field.getType() != IKey.class)
                {
                    continue;
                }

                try
                {
                    if (field.get(null) instanceof LangKey candidate && candidate.key.equals(lang.key))
                    {
                        return "UIKeys." + field.getName();
                    }
                }
                catch (IllegalAccessException e)
                {
                    throw new IllegalStateException("Cannot inspect UI localization keys", e);
                }
            }

            return "L10n.lang(\"" + escape(lang.key) + "\")";
        }

        return "IKey.raw(\"" + escape(label.get()) + "\")";
    }

    private static String escape(String text)
    {
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }
}
