package mchorse.bbs_mod.models.gltf;

import mchorse.bbs_mod.models.scene.SceneResources;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** Decodes typed, strided and sparse glTF accessors with column alignment. */
public final class GltfBuffers
{
    private final JsonObject document;
    private final ByteBuffer[] buffers;
    private final SceneResources resources;
    private final Map<Integer, double[]> accessors = new HashMap<>();

    public static JsonArray array(JsonObject object, String key)
    {
        return object.has(key) ? object.getAsJsonArray(key) : new JsonArray();
    }

    public static int integer(JsonObject object, String key, int fallback)
    {
        return object.has(key) ? object.get(key).getAsInt() : fallback;
    }

    public static String string(JsonObject object, String key, String fallback)
    {
        return object.has(key) ? object.get(key).getAsString() : fallback;
    }

    public GltfBuffers(JsonObject document, byte[] binary, SceneResources resources) throws IOException
    {
        this.document = document;
        this.resources = resources;
        JsonArray definitions = array(document, "buffers");
        this.buffers = new ByteBuffer[definitions.size()];

        for (int index = 0; index < definitions.size(); index++)
        {
            JsonObject definition = definitions.get(index).getAsJsonObject();
            byte[] bytes = definition.has("uri") ? this.resource(definition.get("uri").getAsString()) : binary;

            if (bytes == null || bytes.length < integer(definition, "byteLength", 0))
            {
                throw new IOException("Truncated glTF buffer " + index);
            }

            this.buffers[index] = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        }
    }

    public byte[] resource(String uri) throws IOException
    {
        if (uri.startsWith("data:"))
        {
            int comma = uri.indexOf(',');

            if (comma < 0 || !uri.substring(0, comma).endsWith(";base64"))
            {
                throw new IOException("Unsupported embedded resource encoding");
            }

            return Base64.getDecoder().decode(uri.substring(comma + 1));
        }

        URI parsed = URI.create(uri.replace("\\", "/"));

        if (parsed.isAbsolute() || parsed.getRawAuthority() != null)
        {
            throw new IOException("Scene dependencies must be relative assets");
        }

        return this.resources.read(parsed.getPath());
    }

    public byte[] viewBytes(int index)
    {
        JsonObject view = array(this.document, "bufferViews").get(index).getAsJsonObject();
        ByteBuffer source = this.buffers[integer(view, "buffer", 0)].duplicate();
        byte[] bytes = new byte[integer(view, "byteLength", 0)];
        source.position(integer(view, "byteOffset", 0));
        source.get(bytes);

        return bytes;
    }

    public float[] floats(int index) throws IOException
    {
        double[] values = this.accessor(index);
        float[] output = new float[values.length];

        for (int i = 0; i < output.length; i++) output[i] = (float) values[i];

        return output;
    }

    public int[] integers(int index) throws IOException
    {
        double[] values = this.accessor(index);
        int[] output = new int[values.length];

        for (int i = 0; i < output.length; i++)
        {
            if (values[i] < 0D || values[i] > Integer.MAX_VALUE || values[i] != Math.floor(values[i]))
            {
                throw new IOException("Invalid glTF index");
            }

            output[i] = (int) values[i];
        }

        return output;
    }

    private double[] accessor(int index) throws IOException
    {
        if (this.accessors.containsKey(index)) return this.accessors.get(index);
        JsonObject accessor = array(this.document, "accessors").get(index).getAsJsonObject();
        int type = integer(accessor, "componentType", 5126);
        String shape = string(accessor, "type", "SCALAR");
        int columns = shape.startsWith("MAT") ? Integer.parseInt(shape.substring(3)) : 1;
        int rows = columns > 1 ? columns : shape.startsWith("VEC") ? Integer.parseInt(shape.substring(3)) : 1;
        int components = columns * rows;
        int bytes = switch (type) { case 5120, 5121 -> 1; case 5122, 5123 -> 2; case 5125, 5126 -> 4; default -> throw new IOException("Unknown accessor component type"); };
        int columnBytes = columns > 1 ? (rows * bytes + 3) / 4 * 4 : rows * bytes;
        int count = integer(accessor, "count", 0);
        double[] result = new double[Math.multiplyExact(count, components)];
        boolean normalized = accessor.has("normalized") && accessor.get("normalized").getAsBoolean();

        if (accessor.has("bufferView"))
        {
            this.decode(integer(accessor, "bufferView", -1), integer(accessor, "byteOffset", 0), count, columns, rows, bytes, columnBytes, type, normalized, result, null);
        }

        if (accessor.has("sparse"))
        {
            JsonObject sparse = accessor.getAsJsonObject("sparse");
            JsonObject indices = sparse.getAsJsonObject("indices");
            JsonObject values = sparse.getAsJsonObject("values");
            int sparseCount = integer(sparse, "count", 0);
            int indexType = integer(indices, "componentType", 5123);
            int indexBytes = indexType == 5121 ? 1 : indexType == 5123 ? 2 : 4;
            double[] sparseIndices = new double[sparseCount];
            this.decode(integer(indices, "bufferView", -1), integer(indices, "byteOffset", 0), sparseCount, 1, 1, indexBytes, indexBytes, indexType, false, sparseIndices, null);
            this.decode(integer(values, "bufferView", -1), integer(values, "byteOffset", 0), sparseCount, columns, rows, bytes, columnBytes, type, normalized, result, sparseIndices);
        }

        this.accessors.put(index, result);

        return result;
    }

    private void decode(int viewIndex, int offset, int count, int columns, int rows, int bytes, int columnBytes,
                        int type, boolean normalized, double[] output, double[] indices) throws IOException
    {
        JsonObject view = array(this.document, "bufferViews").get(viewIndex).getAsJsonObject();
        ByteBuffer data = this.buffers[integer(view, "buffer", 0)];
        int start = integer(view, "byteOffset", 0);
        int length = integer(view, "byteLength", 0);
        int stride = integer(view, "byteStride", columnBytes * columns);

        for (int item = 0; item < count; item++)
        {
            int target = indices == null ? item : (int) indices[item];

            if (target < 0 || (long) (target + 1) * rows * columns > output.length)
            {
                throw new IOException("Sparse accessor index outside its range");
            }

            for (int column = 0; column < columns; column++)
            {
                for (int row = 0; row < rows; row++)
                {
                    long relative = (long) offset + (long) item * stride + column * columnBytes + row * bytes;

                    if (relative < 0L || relative + bytes > length) throw new IOException("Accessor exceeds buffer view");
                    int at = Math.addExact(start, (int) relative);
                    double value = switch (type)
                    {
                        case 5120 -> normalized ? Math.max(-1D, data.get(at) / 127D) : data.get(at);
                        case 5121 -> normalized ? Byte.toUnsignedInt(data.get(at)) / 255D : Byte.toUnsignedInt(data.get(at));
                        case 5122 -> normalized ? Math.max(-1D, data.getShort(at) / 32767D) : data.getShort(at);
                        case 5123 -> normalized ? Short.toUnsignedInt(data.getShort(at)) / 65535D : Short.toUnsignedInt(data.getShort(at));
                        case 5125 -> Integer.toUnsignedLong(data.getInt(at));
                        case 5126 -> data.getFloat(at);
                        default -> throw new IOException("Invalid accessor type");
                    };
                    output[target * columns * rows + column * rows + row] = value;
                }
            }
        }
    }
}
