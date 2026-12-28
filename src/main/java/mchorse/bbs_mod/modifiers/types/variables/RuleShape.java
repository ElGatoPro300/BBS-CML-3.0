package mchorse.bbs_mod.modifiers.types.variables;

/**
 * An expression that reads one variable and nothing else of the author, as a menu writes it: what is before the name and what is after it. Zero-UI.
 */
public record RuleShape(String before, String after)
{
    /** The variable as it is. */
    public static final RuleShape VALUE = new RuleShape("var.", "");

    public String write(String name)
    {
        return this.before + name + this.after;
    }

    /** @return the name of the variable an expression of this shape reads, or {@code null} when it is another one */
    public String read(String expression)
    {
        String text = expression.trim();

        if (text.length() <= this.before.length() + this.after.length() || !text.startsWith(this.before) || !text.endsWith(this.after))
        {
            return null;
        }

        String name = text.substring(this.before.length(), text.length() - this.after.length());

        return VariableNames.isIdentifier(name) ? name : null;
    }
}
