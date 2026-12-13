package mchorse.bbs_mod.models.cache;

import mchorse.bbs_mod.obj.MeshOBJ;
import mchorse.bbs_mod.obj.MeshesOBJ;
import mchorse.bbs_mod.obj.OBJMaterial;
import mchorse.bbs_mod.resources.Link;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure domain binary serializer for compiled {@link MeshesOBJ} geometry and materials
 * (including shape key meshes). Uses atomic temp-file writes and fingerprint validation.
 */
public final class ObjBinaryCache
{
    private static final int MAGIC = 0x4242534F;
    private static final int VERSION = 1;
    private static final int IO_BUFFER = 65536;

    private ObjBinaryCache()
    {}

    public static Map<String, MeshesOBJ> read(File file, String expectedFingerprint)
    {
        if (file == null || !file.isFile() || expectedFingerprint == null || expectedFingerprint.isEmpty())
        {
            return null;
        }

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), IO_BUFFER)))
        {
            if (in.readInt() != MAGIC || in.readInt() != VERSION)
            {
                return null;
            }

            if (!expectedFingerprint.equals(in.readUTF()))
            {
                return null;
            }

            int groupCount = in.readInt();
            Map<String, MeshesOBJ> map = new HashMap<>(Math.max(4, groupCount * 2));

            for (int i = 0; i < groupCount; i++)
            {
                String name = in.readUTF();
                MeshesOBJ meshes = new MeshesOBJ();

                meshes.meshes = readMeshList(in);

                int shapeCount = in.readInt();

                if (shapeCount > 0)
                {
                    meshes.shapes = new HashMap<>(shapeCount * 2);

                    for (int s = 0; s < shapeCount; s++)
                    {
                        String shapeName = in.readUTF();

                        meshes.shapes.put(shapeName, readMeshList(in));
                    }
                }

                map.put(name, meshes);
            }

            return map;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    public static void write(File file, String fingerprint, Map<String, MeshesOBJ> map)
    {
        if (file == null || fingerprint == null || fingerprint.isEmpty() || map == null || map.isEmpty())
        {
            return;
        }

        File parent = file.getParentFile();

        if (parent != null)
        {
            parent.mkdirs();
        }

        File temp = new File(parent, file.getName() + "." + Thread.currentThread().getId() + ".tmp");

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp), IO_BUFFER)))
        {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeUTF(fingerprint);
            out.writeInt(map.size());

            for (Map.Entry<String, MeshesOBJ> entry : map.entrySet())
            {
                MeshesOBJ meshes = entry.getValue();

                out.writeUTF(entry.getKey());
                writeMeshList(out, meshes.meshes);

                if (meshes.shapes == null || meshes.shapes.isEmpty())
                {
                    out.writeInt(0);
                }
                else
                {
                    out.writeInt(meshes.shapes.size());

                    for (Map.Entry<String, List<MeshOBJ>> shapeEntry : meshes.shapes.entrySet())
                    {
                        out.writeUTF(shapeEntry.getKey());
                        writeMeshList(out, shapeEntry.getValue());
                    }
                }
            }

            out.flush();
        }
        catch (Exception e)
        {
            temp.delete();

            return;
        }

        try
        {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (Exception ignored)
        {
            try
            {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            catch (Exception e)
            {
                temp.delete();
            }
        }
    }

    private static List<MeshOBJ> readMeshList(DataInputStream in) throws IOException
    {
        int count = in.readInt();
        List<MeshOBJ> list = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            float[] pos = readFloatArray(in);
            float[] tex = readFloatArray(in);
            float[] norm = readFloatArray(in);
            MeshOBJ mesh = new MeshOBJ(pos, tex, norm);

            if (in.readBoolean())
            {
                OBJMaterial mat = new OBJMaterial(in.readUTF());

                mat.r = in.readFloat();
                mat.g = in.readFloat();
                mat.b = in.readFloat();
                mat.useTexture = in.readBoolean();
                mat.linear = in.readBoolean();

                String texLink = in.readUTF();

                mat.texture = texLink.isEmpty() ? null : Link.create(texLink);
                mat.texturePath = in.readUTF();
                mesh.material = mat;
            }

            list.add(mesh);
        }

        return list;
    }

    private static void writeMeshList(DataOutputStream out, List<MeshOBJ> list) throws IOException
    {
        if (list == null)
        {
            out.writeInt(0);

            return;
        }

        out.writeInt(list.size());

        for (MeshOBJ mesh : list)
        {
            writeFloatArray(out, mesh.posData);
            writeFloatArray(out, mesh.texData);
            writeFloatArray(out, mesh.normData);

            OBJMaterial mat = mesh.material;

            if (mat == null)
            {
                out.writeBoolean(false);
            }
            else
            {
                out.writeBoolean(true);
                out.writeUTF(mat.name == null ? "" : mat.name);
                out.writeFloat(mat.r);
                out.writeFloat(mat.g);
                out.writeFloat(mat.b);
                out.writeBoolean(mat.useTexture);
                out.writeBoolean(mat.linear);
                out.writeUTF(mat.texture == null ? "" : mat.texture.toString());
                out.writeUTF(mat.texturePath == null ? "" : mat.texturePath);
            }
        }
    }

    private static float[] readFloatArray(DataInputStream in) throws IOException
    {
        int len = in.readInt();
        float[] arr = new float[len];

        for (int i = 0; i < len; i++)
        {
            arr[i] = in.readFloat();
        }

        return arr;
    }

    private static void writeFloatArray(DataOutputStream out, float[] arr) throws IOException
    {
        if (arr == null)
        {
            out.writeInt(0);

            return;
        }

        out.writeInt(arr.length);

        for (float v : arr)
        {
            out.writeFloat(v);
        }
    }
}
