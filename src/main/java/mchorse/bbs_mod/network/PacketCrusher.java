package mchorse.bbs_mod.network;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.io.ByteArrayOutputStream;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

public abstract class PacketCrusher
{
    public static final int BUFFER_SIZE = 30_000;
    public static final int MAX_CHUNKS = 8192;
    public static final int MAX_OPEN_TRANSFERS = 64;
    public static final long TRANSFER_TIMEOUT_MS = 60_000L;
    private static final int INITIAL_BUFFER_CAP = 4 * 1024 * 1024;
    private static final int MAX_PAYLOAD_BYTES = MAX_CHUNKS * BUFFER_SIZE;

    private final Map<Integer, ByteArrayOutputStream> chunks = new LinkedHashMap<>();
    private final Map<Integer, Long> touched = new LinkedHashMap<>();
    private int counter;

    public synchronized void reset()
    {
        this.chunks.clear();
        this.touched.clear();
        this.counter = 0;
    }

    public synchronized void receive(FriendlyByteBuf buf, IBufferReceiver receiver)
    {
        if (buf.readableBytes() < 16)
        {
            return;
        }

        int id = buf.readInt();
        int index = buf.readInt();
        int total = buf.readInt();
        int size = buf.readInt();

        if (id < 0 || total < 1 || total > MAX_CHUNKS || index < 0 || index >= total
            || size < 0 || size > BUFFER_SIZE || buf.readableBytes() < size)
        {
            return;
        }

        long now = System.currentTimeMillis();

        this.expire(now);

        ByteArrayOutputStream map = this.chunks.get(id);

        if (map == null)
        {
            if (this.chunks.size() >= MAX_OPEN_TRANSFERS)
            {
                Integer oldest = this.touched.keySet().iterator().next();

                this.chunks.remove(oldest);
                this.touched.remove(oldest);
            }

            int initial = (int) Math.min((long) total * BUFFER_SIZE, INITIAL_BUFFER_CAP);

            map = new ByteArrayOutputStream(initial);
            this.chunks.put(id, map);
        }

        if (map.size() > MAX_PAYLOAD_BYTES - size)
        {
            this.chunks.remove(id);
            this.touched.remove(id);

            return;
        }

        byte[] bytes = new byte[size];

        buf.readBytes(bytes);
        map.writeBytes(bytes);
        this.touched.put(id, now);

        if (index == total - 1)
        {
            byte[] finalBytes = map.toByteArray();

            this.chunks.remove(id);
            this.touched.remove(id);

            if (finalBytes.length == 1 && finalBytes[0] == 69)
            {
                finalBytes = null;
            }

            receiver.receiveBuffer(finalBytes, buf);
        }
    }

    private void expire(long now)
    {
        Iterator<Map.Entry<Integer, Long>> iterator = this.touched.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<Integer, Long> entry = iterator.next();

            if (now - entry.getValue() > TRANSFER_TIMEOUT_MS)
            {
                this.chunks.remove(entry.getKey());
                iterator.remove();
            }
        }
    }

    private synchronized int nextCounter()
    {
        int next = this.counter;

        this.counter += 1;

        if (this.counter < 0)
        {
            this.counter = 0;
        }

        return next;
    }

    public void send(Player entity, ResourceLocation identifier, BaseType baseType, Consumer<FriendlyByteBuf> consumer)
    {
        this.send(Collections.singleton(entity), identifier, baseType, consumer);
    }

    public void send(Player entity, ResourceLocation identifier, byte[] bytes, Consumer<FriendlyByteBuf> consumer)
    {
        this.send(Collections.singleton(entity), identifier, bytes, consumer);
    }

    public void send(Collection<Player> entities, ResourceLocation identifier, BaseType baseType, Consumer<FriendlyByteBuf> consumer)
    {
        this.send(entities, identifier, DataStorageUtils.writeToBytes(baseType), consumer);
    }

    public void send(Collection<Player> entities, ResourceLocation identifier, byte[] bytes, Consumer<FriendlyByteBuf> consumer)
    {
        if (bytes.length == 0)
        {
            bytes = new byte[]{69};
        }

        int total = Math.max((int) Math.ceil(bytes.length / (float) BUFFER_SIZE), 1);
        int counter = this.nextCounter();

        for (int index = 0; index < total; index++)
        {
            int offset = index * BUFFER_SIZE;

            FriendlyByteBuf buf = PacketByteBufs.create();
            int size = Math.min(BUFFER_SIZE, bytes.length - offset);

            buf.writeInt(counter);
            buf.writeInt(index);
            buf.writeInt(total);
            buf.writeInt(size);
            buf.writeBytes(bytes, offset, size);

            if (consumer != null && index == total - 1)
            {
                consumer.accept(buf);
            }

            for (Player playerEntity : entities)
            {
                this.sendBuffer(playerEntity, identifier, buf);
            }
        }
    }

    protected abstract void sendBuffer(Player entity, ResourceLocation identifier, FriendlyByteBuf buf);
}
