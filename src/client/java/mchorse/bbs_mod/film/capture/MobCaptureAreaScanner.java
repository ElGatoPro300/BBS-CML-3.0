package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.platform.WorldHeights;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Looks for the entities that can be captured inside the area of a take and groups them by type,
 * the nearest type first and the nearest entity first inside each type. Players are
 * included when the setup asks for them.
 */
public final class MobCaptureAreaScanner
{
    /** The entities of one type found in the area. */
    public static final class TypeBucket
    {
        public final String typeId;
        public final String label;
        public final List<Entity> entities = new ArrayList<>();

        public TypeBucket(String typeId, String label)
        {
            this.typeId = typeId;
            this.label = label;
        }
    }

    private MobCaptureAreaScanner()
    {}

    public static Map<String, TypeBucket> scan(CaptureConditions area, boolean includePlayers)
    {
        Map<String, TypeBucket> buckets = new LinkedHashMap<>();
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        ClientLevel world = client.level;

        if (player == null || world == null)
        {
            return buckets;
        }

        double radius = area.size;
        AABB box = area.includeHeight
            ? new AABB(area.originX - radius, area.originY - radius, area.originZ - radius, area.originX + radius, area.originY + radius, area.originZ + radius)
            : new AABB(area.originX - radius, WorldHeights.bottom(world), area.originZ - radius, area.originX + radius, WorldHeights.bottom(world) + world.dimensionType().logicalHeight(), area.originZ + radius);

        for (Entity entity : world.getEntities(player, box, (entity) -> canScan(entity, includePlayers)))
        {
            if (!area.contains(entity.getX(), entity.getY(), entity.getZ()))
            {
                continue;
            }

            String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();

            buckets.computeIfAbsent(typeId, (id) -> new TypeBucket(id, entity.getType().getDescription().getString())).entities.add(entity);
        }

        Comparator<Entity> nearest = Comparator.comparingDouble((entity) -> area.distanceSq(entity.getX(), entity.getY(), entity.getZ()));

        for (TypeBucket bucket : buckets.values())
        {
            bucket.entities.sort(nearest);
        }

        List<TypeBucket> ordered = new ArrayList<>(buckets.values());
        Map<String, TypeBucket> sorted = new LinkedHashMap<>();

        ordered.sort(Comparator.comparing((TypeBucket bucket) -> bucket.entities.get(0), nearest));

        for (TypeBucket bucket : ordered)
        {
            sorted.put(bucket.typeId, bucket);
        }

        return sorted;
    }

    /** What the overlay lists: the film actors are already replays, and players only when they are wanted. */
    private static boolean canScan(Entity entity, boolean includePlayers)
    {
        return !(entity instanceof ActorEntity) && (includePlayers || !(entity instanceof Player));
    }
}
