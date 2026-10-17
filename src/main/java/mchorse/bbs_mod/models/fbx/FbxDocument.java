package mchorse.bbs_mod.models.fbx;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.InflaterInputStream;

/** FBX document reader, supporting binary 7.x node records and ASCII syntax. */
public final class FbxDocument
{
    public record Node(String name, List<Object> properties, List<Node> children)
    {
        public Node child(String name)
        {
            return this.children.stream().filter(node -> node.name.equals(name)).findFirst().orElse(new Node(name, List.of(), List.of()));
        }

        public String text(int index)
        {
            return index < this.properties.size() ? String.valueOf(this.properties.get(index)) : "";
        }

        public long id()
        {
            return this.properties.isEmpty() ? 0L : ((Number) this.properties.getFirst()).longValue();
        }

        public double[] numbers()
        {
            List<Object> values = this.properties.isEmpty() ? this.child("a").properties : this.properties;
            if (values.size() == 1 && values.getFirst() instanceof double[] numbers) return numbers;
            double[] numbers = new double[values.size()];
            for (int index = 0; index < numbers.length; index++) numbers[index] = ((Number) values.get(index)).doubleValue();

            return numbers;
        }
    }

    private final ByteBuffer binary;
    private final boolean wide;

    public static Node read(byte[] bytes) throws IOException
    {
        if (bytes.length > 27 && new String(bytes, 0, 18, StandardCharsets.US_ASCII).equals("Kaydara FBX Binary"))
        {
            ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            data.position(23);
            int version = data.getInt();
            if (version < 7000 || version >= 8000) throw new IOException("Unsupported FBX binary version");
            FbxDocument document = new FbxDocument(data, version >= 7500);
            List<Node> nodes = new ArrayList<>();

            while (data.remaining() >= (document.wide ? 25 : 13))
            {
                Node node = document.node();
                if (node == null) break;
                nodes.add(node);
            }

            return new Node("FBX", List.of(), nodes);
        }

        return new Ascii(new String(bytes, StandardCharsets.UTF_8)).read();
    }

    private FbxDocument(ByteBuffer binary, boolean wide)
    {
        this.binary = binary;
        this.wide = wide;
    }

    private long unsigned()
    {
        return this.wide ? this.binary.getLong() : Integer.toUnsignedLong(this.binary.getInt());
    }

    private Node node() throws IOException
    {
        long end = this.unsigned();
        long count = this.unsigned();
        long propertyBytes = this.unsigned();
        int nameLength = Byte.toUnsignedInt(this.binary.get());
        if (end == 0L) return null;
        if (end > this.binary.limit() || end < this.binary.position() + nameLength || count > Integer.MAX_VALUE || propertyBytes > Integer.MAX_VALUE) throw new IOException("Invalid FBX record");
        byte[] name = new byte[nameLength];
        this.binary.get(name);
        long propertyEnd = this.binary.position() + propertyBytes;
        List<Object> properties = new ArrayList<>();
        for (int index = 0; index < count; index++) properties.add(this.property());
        if (propertyEnd != this.binary.position()) throw new IOException("Invalid FBX property length");
        List<Node> children = new ArrayList<>();

        while (this.binary.position() < end)
        {
            Node child = this.node();
            if (child == null) break;
            children.add(child);
        }

        this.binary.position((int) end);

        return new Node(new String(name, StandardCharsets.UTF_8), properties, children);
    }

    private Object property() throws IOException
    {
        char type = (char) this.binary.get();

        return switch (type)
        {
            case 'Y' -> this.binary.getShort();
            case 'C' -> this.binary.get() != 0;
            case 'I' -> this.binary.getInt();
            case 'L' -> this.binary.getLong();
            case 'F' -> this.binary.getFloat();
            case 'D' -> this.binary.getDouble();
            case 'S', 'R' ->
            {
                int length = this.binary.getInt();
                if (length < 0 || length > this.binary.remaining()) throw new IOException("Invalid FBX string");
                byte[] bytes = new byte[length];
                this.binary.get(bytes);
                yield type == 'S' ? new String(bytes, StandardCharsets.UTF_8) : bytes;
            }
            case 'f', 'd', 'i', 'l', 'b', 'c' -> this.array(type);
            default -> throw new IOException("Unknown FBX property type: " + type);
        };
    }

    private double[] array(char type) throws IOException
    {
        int count = this.binary.getInt();
        int encoding = this.binary.getInt();
        int length = this.binary.getInt();
        if (count < 0 || length < 0 || length > this.binary.remaining()) throw new IOException("Invalid FBX array");
        int componentBytes = type == 'd' || type == 'l' ? 8 : type == 'b' || type == 'c' ? 1 : 4;
        int expectedBytes = Math.multiplyExact(count, componentBytes);
        byte[] packed = new byte[length];
        this.binary.get(packed);
        byte[] unpacked;

        if (encoding == 0) unpacked = packed;
        else if (encoding == 1)
        {
            try (InflaterInputStream stream = new InflaterInputStream(new ByteArrayInputStream(packed)))
            {
                unpacked = stream.readNBytes(Math.addExact(expectedBytes, 1));
            }
        }
        else throw new IOException("Unknown FBX array encoding");

        if (unpacked.length != expectedBytes) throw new IOException("Truncated FBX array");
        ByteBuffer data = ByteBuffer.wrap(unpacked).order(ByteOrder.LITTLE_ENDIAN);
        double[] values = new double[count];

        for (int index = 0; index < count; index++)
        {
            values[index] = switch (type)
            {
                case 'f' -> data.getFloat();
                case 'd' -> data.getDouble();
                case 'i' -> data.getInt();
                case 'l' -> data.getLong();
                default -> data.get();
            };
        }

        return values;
    }

    private static final class Ascii
    {
        private final String text;
        private int cursor;
        private String token;
        private boolean quoted;

        private Ascii(String text)
        {
            this.text = text;
        }

        private Node read() throws IOException
        {
            this.next();
            return new Node("FBX", List.of(), this.children());
        }

        private List<Node> children() throws IOException
        {
            List<Node> nodes = new ArrayList<>();

            while (this.token != null && !this.token.equals("}"))
            {
                if (this.token.equals("\n")) { this.next(); continue; }
                String name = this.token;
                this.next();
                if (!":".equals(this.token)) throw new IOException("Expected FBX node separator");
                this.next();
                List<Object> properties = new ArrayList<>();

                while (this.token != null && !this.token.equals("{") && !this.token.equals("}") && (!this.token.equals("\n") || name.equals("a")))
                {
                    if (!this.token.equals(",") && !this.token.equals("\n"))
                    {
                        if (this.quoted) properties.add(this.token);
                        else if (!this.token.startsWith("*"))
                        {
                            try { properties.add(Long.parseLong(this.token)); }
                            catch (NumberFormatException exception)
                            {
                                try { properties.add(Double.parseDouble(this.token)); }
                                catch (NumberFormatException invalid) { properties.add(this.token); }
                            }
                        }
                    }

                    this.next();
                }

                List<Node> nested = List.of();
                if ("{".equals(this.token))
                {
                    this.next();
                    nested = this.children();
                    if (!"}".equals(this.token)) throw new IOException("Unclosed FBX node");
                    this.next();
                }

                nodes.add(new Node(name, properties, nested));
            }

            return nodes;
        }

        private void next() throws IOException
        {
            this.quoted = false;

            while (this.cursor < this.text.length())
            {
                char c = this.text.charAt(this.cursor++);
                if (c == ';') { while (this.cursor < this.text.length() && this.text.charAt(this.cursor) != '\n') this.cursor++; continue; }
                if (c == '\r' || c == ' ' || c == '\t') continue;
                if (c == '\n' || c == '{' || c == '}' || c == ':' || c == ',') { this.token = Character.toString(c); return; }
                if (c == '"')
                {
                    this.quoted = true;
                    StringBuilder string = new StringBuilder();
                    while (this.cursor < this.text.length() && this.text.charAt(this.cursor) != '"') string.append(this.text.charAt(this.cursor++));
                    if (this.cursor == this.text.length()) throw new IOException("Unclosed FBX string");
                    this.cursor++;
                    this.token = string.toString();
                    return;
                }

                int start = this.cursor - 1;
                while (this.cursor < this.text.length() && "\r\n\t {},:".indexOf(this.text.charAt(this.cursor)) < 0) this.cursor++;
                this.token = this.text.substring(start, this.cursor);
                return;
            }

            this.token = null;
        }
    }
}
