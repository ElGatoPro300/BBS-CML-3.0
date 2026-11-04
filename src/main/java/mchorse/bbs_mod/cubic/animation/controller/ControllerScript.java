package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.math.Operation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Immutable Bedrock control-flow AST; numeric functions reuse the existing MoLang engine. */
public final class ControllerScript
{
    private static final Pattern TOKEN = Pattern.compile("\\s*(?:([0-9]+(?:\\.[0-9]*)?(?:[eE][+-]?[0-9]+)?|\\.[0-9]+)|([a-zA-Z_][a-zA-Z_0-9.]*)|('(?:\\\\.|[^'\\\\])*'|\"(?:\\\\.|[^\"\\\\])*\")|(->|\\?\\?|&&|\\|\\||==|!=|<=|>=|[{}(),;?:=+*/%!<>-]))");
    private final List<String> tokens = new ArrayList<>();
    private final Node root;
    private final boolean complex;
    private int cursor;

    @FunctionalInterface
    private interface Node
    {
        Object eval(ControllerContext context);
    }

    private record Flow(Object value, String kind)
    {
    }
    private record VariableNode(String name) implements Node
    {
        @Override
        public Object eval(ControllerContext context)
        {
            return context.get(this.name);
        }
    }

    private static int precedence(String operator)
    {
        return switch (operator)
        {
            case "->" -> 9;
            case "=" -> 0;
            case "?" -> 1;
            case "??" -> 2;
            case "||" -> 3;
            case "&&" -> 4;
            case "==", "!=" -> 5;
            case "<", "<=", ">", ">=" -> 6;
            case "+", "-" -> 7;
            case "*", "/", "%" -> 8;
            default -> -1;
        };
    }

    private static Object binary(String operator, Node a, Node b, ControllerContext context)
    {
        Object left = a.eval(context);
        if (operator.equals("->")) return left instanceof ControllerContext ? b.eval((ControllerContext) left) : 0D;
        if (operator.equals("??")) return left == null ? b.eval(context) : left;
        if (operator.equals("&&")) return ControllerContext.truth(left) && ControllerContext.truth(b.eval(context)) ? 1D : 0D;
        if (operator.equals("||")) return ControllerContext.truth(left) || ControllerContext.truth(b.eval(context)) ? 1D : 0D;
        Object right = b.eval(context);
        if (operator.equals("==") || operator.equals("!="))
        {
            boolean equal = left instanceof String || right instanceof String ? Objects.equals(left, right) : Operation.equals(ControllerContext.number(left), ControllerContext.number(right));
            return equal == operator.equals("==") ? 1D : 0D;
        }
        double x = ControllerContext.number(left);
        double y = ControllerContext.number(right);
        return switch (operator)
        {
            case "+" -> x + y;
            case "-" -> x - y;
            case "*" -> x * y;
            case "/" -> y == 0D ? 0D : x / y;
            case "%" -> y == 0D ? 0D : x % y;
            case "<" -> x < y ? 1D : 0D;
            case "<=" -> x <= y ? 1D : 0D;
            case ">" -> x > y ? 1D : 0D;
            case ">=" -> x >= y ? 1D : 0D;
            default -> throw new IllegalArgumentException("Unknown operator: " + operator);
        };
    }

    public ControllerScript(String source)
    {
        Matcher matcher = TOKEN.matcher(source);
        int end = 0;
        while (matcher.find())
        {
            if (!source.substring(end, matcher.start()).isBlank()) throw new IllegalArgumentException("Invalid script token at " + end);
            this.tokens.add(matcher.group().trim());
            end = matcher.end();
        }
        if (!source.substring(end).isBlank()) throw new IllegalArgumentException("Invalid script suffix: " + source.substring(end));
        this.complex = this.tokens.contains(";") || this.tokens.contains("{");
        this.root = this.sequence(false);
        if (this.cursor != this.tokens.size()) throw new IllegalArgumentException("Unexpected script token: " + this.peek());
    }

    public Object evaluate(ControllerContext context)
    {
        Object result = this.root.eval(context);
        return result instanceof Flow ? ((Flow) result).value() : this.complex ? 0D : result;
    }

    public double number(ControllerContext context)
    {
        return ControllerContext.number(this.evaluate(context));
    }

    private Node sequence(boolean block)
    {
        List<Node> statements = new ArrayList<>();
        while (this.cursor < this.tokens.size() && !this.peek().equals("}"))
        {
            if (this.take(";")) continue;
            if (this.take("return"))
            {
                Node value = this.peek().equals(";") ? context -> 0D : this.expression(0);
                statements.add(context -> new Flow(value.eval(context), "return"));
            }
            else if (this.take("break")) statements.add(context -> new Flow(0D, "break"));
            else if (this.take("continue")) statements.add(context -> new Flow(0D, "continue"));
            else statements.add(this.expression(0));
            if (!this.take(";") && !this.peek().equals("}") && this.cursor < this.tokens.size())
            {
                throw new IllegalArgumentException("Expected semicolon before " + this.peek());
            }
        }
        if (block) this.require("}");
        return context ->
        {
            Object value = 0D;
            for (Node statement : statements)
            {
                value = statement.eval(context);
                if (value instanceof Flow) return value;
            }
            return value;
        };
    }

    private Node expression(int minimum)
    {
        Node left = this.atom();
        while (this.cursor < this.tokens.size())
        {
            String operator = this.peek();
            int precedence = precedence(operator);
            if (precedence < minimum) break;
            this.cursor++;
            Node a = left;
            if (operator.equals("?"))
            {
                Node yes = this.expression(0);
                Node no = this.take(":") ? this.expression(precedence) : context -> 0D;
                left = context -> ControllerContext.truth(a.eval(context)) ? yes.eval(context) : no.eval(context);
            }
            else
            {
                Node b = this.expression(precedence + (operator.equals("=") ? 0 : 1));
                if (operator.equals("="))
                {
                    if (!(a instanceof VariableNode)) throw new IllegalArgumentException("Assignment requires a variable");
                    String name = ((VariableNode) a).name();
                    left = context -> context.set(name, b.eval(context));
                }
                else left = context -> binary(operator, a, b, context);
            }
        }
        return left;
    }

    private Node atom()
    {
        if (this.take("{")) return this.sequence(true);
        if (this.take("("))
        {
            Node value = this.expression(0);
            this.require(")");
            return value;
        }
        if (this.take("!"))
        {
            Node value = this.atom();
            return context -> ControllerContext.truth(value.eval(context)) ? 0D : 1D;
        }
        if (this.take("-"))
        {
            Node value = this.atom();
            return context -> -ControllerContext.number(value.eval(context));
        }
        if (this.take("+")) return this.atom();
        String token = this.peek();
        if (token.isEmpty()) throw new IllegalArgumentException("Unexpected end of script");
        this.cursor++;
        if (token.startsWith("'") || token.startsWith("\""))
        {
            String value = token.substring(1, token.length() - 1).replace("\\'", "'").replace("\\\"", "\"");
            return context -> value;
        }
        if (Character.isDigit(token.charAt(0)) || token.charAt(0) == '.')
        {
            double number = Double.parseDouble(token);
            return context -> number;
        }
        String name = token.toLowerCase(Locale.ROOT);
        if (name.equals("true")) return context -> 1D;
        if (name.equals("false")) return context -> 0D;
        if (!this.take("(")) return new VariableNode(name);
        List<Node> arguments = new ArrayList<>();
        if (!this.take(")"))
        {
            do arguments.add(this.expression(0)); while (this.take(","));
            this.require(")");
        }
        if (name.equals("loop"))
        {
            if (arguments.size() != 2) throw new IllegalArgumentException("loop requires a count and a body");
            return context ->
            {
                int count = Math.max(0, Math.min(1024, (int) ControllerContext.number(arguments.get(0).eval(context))));
                for (int i = 0; i < count; i++)
                {
                    Object result = arguments.get(1).eval(context);
                    if (result instanceof Flow flow)
                    {
                        if (flow.kind().equals("return")) return flow;
                        if (flow.kind().equals("break")) break;
                    }
                }
                return 0D;
            };
        }
        return context ->
        {
            List<Object> values = new ArrayList<>(arguments.size());
            for (Node argument : arguments) values.add(argument.eval(context));
            return context.call(name, values);
        };
    }

    private String peek()
    {
        return this.cursor < this.tokens.size() ? this.tokens.get(this.cursor) : "";
    }

    private boolean take(String token)
    {
        if (!this.peek().equalsIgnoreCase(token)) return false;
        this.cursor++;
        return true;
    }

    private void require(String token)
    {
        if (!this.take(token)) throw new IllegalArgumentException("Expected " + token + ", got " + this.peek());
    }
}
