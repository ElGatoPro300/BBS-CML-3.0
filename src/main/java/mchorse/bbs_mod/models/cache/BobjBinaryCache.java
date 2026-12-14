package mchorse.bbs_mod.models.cache;

import mchorse.bbs_mod.bobj.BOBJAction;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJChannel;
import mchorse.bbs_mod.bobj.BOBJGroup;
import mchorse.bbs_mod.bobj.BOBJKeyframe;
import mchorse.bbs_mod.bobj.BOBJLoader;

import org.joml.Matrix4f;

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
import java.util.HashMap;
import java.util.Map;

/**
 * Pure domain binary serializer for compiled BOBJ models (armature + compiled mesh arrays +
 * actions) and Emoticons action bundles. Uses atomic temp-file writes and fingerprint validation
 * so any modification to source files automatically invalidates the cache.
 */
public final class BobjBinaryCache
{
    public static final class CachedModel
    {
        public final BOBJArmature armature;
        public final BOBJLoader.CompiledData compiledData;
        public final Map<String, BOBJAction> actions;

        public CachedModel(BOBJArmature armature, BOBJLoader.CompiledData compiledData, Map<String, BOBJAction> actions)
        {
            this.armature = armature;
            this.compiledData = compiledData;
            this.actions = actions;
        }
    }

    private static final int MAGIC_MODEL = 0x4242534D;
    private static final int MAGIC_ACTIONS = 0x42425341;
    private static final int VERSION = 1;
    private static final int IO_BUFFER = 65536;

    private BobjBinaryCache()
    {}

    public static CachedModel readModel(File file, String expectedFingerprint)
    {
        if (file == null || !file.isFile() || expectedFingerprint == null || expectedFingerprint.isEmpty())
        {
            return null;
        }

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), IO_BUFFER)))
        {
            if (in.readInt() != MAGIC_MODEL || in.readInt() != VERSION)
            {
                return null;
            }

            if (!expectedFingerprint.equals(in.readUTF()))
            {
                return null;
            }

            BOBJArmature armature = readArmature(in);
            String meshName = in.readUTF();
            float[] posData = readFloatArray(in);
            float[] texData = readFloatArray(in);
            float[] normData = readFloatArray(in);
            float[] weightData = readFloatArray(in);
            int[] boneIndexData = readIntArray(in);
            int[] indexData = readIntArray(in);
            Map<String, BOBJAction> actions = readActionsMap(in);

            armature.initArmature();

            BOBJLoader.BOBJMesh mesh = new BOBJLoader.BOBJMesh(meshName);

            mesh.armature = armature;
            mesh.armatureName = armature.name;

            BOBJLoader.CompiledData compiled = new BOBJLoader.CompiledData(
                posData, texData, normData, weightData, boneIndexData, indexData, mesh
            );

            return new CachedModel(armature, compiled, actions);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    public static void writeModel(File file, String fingerprint, CachedModel model)
    {
        if (file == null || fingerprint == null || fingerprint.isEmpty() || model == null || model.armature == null || model.compiledData == null)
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
            out.writeInt(MAGIC_MODEL);
            out.writeInt(VERSION);
            out.writeUTF(fingerprint);
            writeArmature(out, model.armature);
            out.writeUTF(model.compiledData.mesh != null && model.compiledData.mesh.name != null ? model.compiledData.mesh.name : "");
            writeFloatArray(out, model.compiledData.posData);
            writeFloatArray(out, model.compiledData.texData);
            writeFloatArray(out, model.compiledData.normData);
            writeFloatArray(out, model.compiledData.weightData);
            writeIntArray(out, model.compiledData.boneIndexData);
            writeIntArray(out, model.compiledData.indexData);
            writeActionsMap(out, model.actions);
            out.flush();
        }
        catch (Exception e)
        {
            temp.delete();

            return;
        }

        moveAtomically(temp, file);
    }

    public static Map<String, BOBJAction> readActions(File file, String expectedFingerprint)
    {
        if (file == null || !file.isFile() || expectedFingerprint == null || expectedFingerprint.isEmpty())
        {
            return null;
        }

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), IO_BUFFER)))
        {
            if (in.readInt() != MAGIC_ACTIONS || in.readInt() != VERSION)
            {
                return null;
            }

            if (!expectedFingerprint.equals(in.readUTF()))
            {
                return null;
            }

            return readActionsMap(in);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    public static void writeActions(File file, String fingerprint, Map<String, BOBJAction> actions)
    {
        if (file == null || fingerprint == null || fingerprint.isEmpty() || actions == null)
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
            out.writeInt(MAGIC_ACTIONS);
            out.writeInt(VERSION);
            out.writeUTF(fingerprint);
            writeActionsMap(out, actions);
            out.flush();
        }
        catch (Exception e)
        {
            temp.delete();

            return;
        }

        moveAtomically(temp, file);
    }

    private static BOBJArmature readArmature(DataInputStream in) throws IOException
    {
        BOBJArmature armature = new BOBJArmature(in.readUTF());
        int boneCount = in.readInt();
        float[] matBuf = new float[16];

        for (int i = 0; i < boneCount; i++)
        {
            int index = in.readInt();
            String name = in.readUTF();
            String parent = in.readUTF();

            for (int m = 0; m < 16; m++)
            {
                matBuf[m] = in.readFloat();
            }

            Matrix4f boneMat = new Matrix4f().set(matBuf);

            armature.addBone(new BOBJBone(index, name, parent, boneMat));
        }

        return armature;
    }

    private static void writeArmature(DataOutputStream out, BOBJArmature armature) throws IOException
    {
        out.writeUTF(armature.name == null ? "" : armature.name);
        out.writeInt(armature.orderedBones.size());

        float[] matBuf = new float[16];

        for (BOBJBone bone : armature.orderedBones)
        {
            out.writeInt(bone.index);
            out.writeUTF(bone.name == null ? "" : bone.name);
            out.writeUTF(bone.parent == null ? "" : bone.parent);
            bone.boneMat.get(matBuf);

            for (int m = 0; m < 16; m++)
            {
                out.writeFloat(matBuf[m]);
            }
        }
    }

    private static Map<String, BOBJAction> readActionsMap(DataInputStream in) throws IOException
    {
        int actionCount = in.readInt();
        Map<String, BOBJAction> actions = new HashMap<>(Math.max(4, actionCount * 2));
        BOBJKeyframe.Interpolation[] interps = BOBJKeyframe.Interpolation.values();

        for (int a = 0; a < actionCount; a++)
        {
            String actionName = in.readUTF();
            BOBJAction action = new BOBJAction(actionName);
            int groupCount = in.readInt();

            for (int g = 0; g < groupCount; g++)
            {
                String groupName = in.readUTF();
                BOBJGroup group = new BOBJGroup(groupName);
                int channelCount = in.readInt();

                for (int c = 0; c < channelCount; c++)
                {
                    String path = in.readUTF();
                    int index = in.readInt();
                    BOBJChannel channel = new BOBJChannel(path, index);
                    int kfCount = in.readInt();

                    for (int k = 0; k < kfCount; k++)
                    {
                        float frame = in.readFloat();
                        float value = in.readFloat();
                        int interpOrd = in.readByte() & 0xFF;
                        BOBJKeyframe kf = new BOBJKeyframe(frame, value);

                        kf.interpolation = interpOrd < interps.length ? interps[interpOrd] : BOBJKeyframe.Interpolation.LINEAR;
                        kf.leftX = in.readFloat();
                        kf.leftY = in.readFloat();
                        kf.rightX = in.readFloat();
                        kf.rightY = in.readFloat();
                        channel.keyframes.add(kf);
                    }

                    group.channels.add(channel);
                }

                action.groups.put(groupName, group);
            }

            actions.put(actionName, action);
        }

        return actions;
    }

    private static void writeActionsMap(DataOutputStream out, Map<String, BOBJAction> actions) throws IOException
    {
        if (actions == null)
        {
            out.writeInt(0);

            return;
        }

        out.writeInt(actions.size());

        for (Map.Entry<String, BOBJAction> entry : actions.entrySet())
        {
            BOBJAction action = entry.getValue();

            out.writeUTF(entry.getKey());
            out.writeInt(action.groups.size());

            for (Map.Entry<String, BOBJGroup> gEntry : action.groups.entrySet())
            {
                BOBJGroup group = gEntry.getValue();

                out.writeUTF(gEntry.getKey());
                out.writeInt(group.channels.size());

                for (BOBJChannel channel : group.channels)
                {
                    out.writeUTF(channel.path == null ? "" : channel.path);
                    out.writeInt(channel.index);
                    out.writeInt(channel.keyframes.size());

                    for (BOBJKeyframe kf : channel.keyframes)
                    {
                        out.writeFloat(kf.frame);
                        out.writeFloat(kf.value);
                        out.writeByte(kf.interpolation == null ? 0 : kf.interpolation.ordinal());
                        out.writeFloat(kf.leftX);
                        out.writeFloat(kf.leftY);
                        out.writeFloat(kf.rightX);
                        out.writeFloat(kf.rightY);
                    }
                }
            }
        }
    }

    private static float[] readFloatArray(DataInputStream in) throws IOException
    {
        int len = in.readInt();

        if (len < 0)
        {
            return null;
        }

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
            out.writeInt(-1);

            return;
        }

        out.writeInt(arr.length);

        for (float v : arr)
        {
            out.writeFloat(v);
        }
    }

    private static int[] readIntArray(DataInputStream in) throws IOException
    {
        int len = in.readInt();

        if (len < 0)
        {
            return null;
        }

        int[] arr = new int[len];

        for (int i = 0; i < len; i++)
        {
            arr[i] = in.readInt();
        }

        return arr;
    }

    private static void writeIntArray(DataOutputStream out, int[] arr) throws IOException
    {
        if (arr == null)
        {
            out.writeInt(-1);

            return;
        }

        out.writeInt(arr.length);

        for (int v : arr)
        {
            out.writeInt(v);
        }
    }

    private static void moveAtomically(File temp, File target)
    {
        try
        {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (Exception ignored)
        {
            try
            {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            catch (Exception e)
            {
                temp.delete();
            }
        }
    }
}
