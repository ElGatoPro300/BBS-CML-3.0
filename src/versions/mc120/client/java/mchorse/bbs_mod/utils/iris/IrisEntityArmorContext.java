package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.platform.WornTrim;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.level.block.state.BlockState;

import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.uniforms.CapturedRenderingState;

import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import it.unimi.dsi.fastutil.objects.Object2IntMap;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Bakes the entity and item ids (or the block state id for block items) into
 * the vertices of armor and equipped items, as Iris does for vanilla armor
 * layers, by setting {@link CapturedRenderingState} while they tessellate.
 * Reached only through {@link IrisArmorHooks}.
 *
 * <p>The buffers are not wrapped with the Iris phase shards: that begins the
 * entity phase during an isolated {@code draw()}, outside the pairing of the
 * entity dispatcher, and leaves the world renderer with a non-empty pose
 * stack.</p>
 */
final class IrisEntityArmorContext
{
    private static final ThreadLocal<Deque<Integer>> TRIM_ITEMS = ThreadLocal.withInitial(ArrayDeque::new);

    private static final Object2IntFunction<NamespacedId> NO_IDS = (id) -> 0;

    private IrisEntityArmorContext()
    {}

    /** Only the world pass of a shader pack bakes ids: not the shadow pass, not the GUI. */
    private static boolean isActive()
    {
        return BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld() && !BBSRendering.isIrisShadowPass();
    }

    static IrisArmorHooks.Scope beginEquippedItem(IEntity entity, ItemStack stack)
    {
        if (!isActive() || stack == null || stack.isEmpty())
        {
            return () ->
            {};
        }

        CapturedRenderingState state = CapturedRenderingState.INSTANCE;
        int previousEntity = state.getCurrentRenderedEntity();
        int previousItem = state.getCurrentRenderedItem();
        int previousBlockEntity = state.getCurrentRenderedBlockEntity();
        boolean setEntity = previousEntity <= 0;
        boolean setBlockEntity = stack.getItem() instanceof BlockItem && WorldRenderingSettings.INSTANCE.getBlockStateIds() != null;

        if (setEntity)
        {
            state.setCurrentEntity(resolveEntityId(entity));
        }

        if (setBlockEntity)
        {
            /* Iris marks block items as a synthetic block entity sample. */
            state.setCurrentBlockEntity(1);
        }

        state.setCurrentRenderedItem(resolveRenderedItemId(stack));

        return () ->
        {
            state.setCurrentRenderedItem(previousItem);

            if (setBlockEntity)
            {
                state.setCurrentBlockEntity(previousBlockEntity);
            }

            if (setEntity)
            {
                state.setCurrentEntity(previousEntity);
            }
        };
    }

    static void beginTrim(WornTrim worn)
    {
        ArmorTrim trim = worn == null ? null : worn.trim();

        if (isActive() && trim != null)
        {
            CapturedRenderingState state = CapturedRenderingState.INSTANCE;

            TRIM_ITEMS.get().push(state.getCurrentRenderedItem());
            state.setCurrentRenderedItem(resolveTrimItemId(trim));
        }
    }

    static void endTrim()
    {
        Deque<Integer> items = TRIM_ITEMS.get();

        if (!items.isEmpty())
        {
            CapturedRenderingState.INSTANCE.setCurrentRenderedItem(items.pop());
        }

        if (items.isEmpty())
        {
            TRIM_ITEMS.remove();
        }
    }

    private static int resolveEntityId(IEntity entity)
    {
        Object2IntFunction<NamespacedId> ids = entityIds();

        if (entity instanceof MCEntity mc)
        {
            Entity real = mc.getMcEntity();

            if (real != null)
            {
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(real.getType());

                return ids.applyAsInt(new NamespacedId(id.getNamespace(), id.getPath()));
            }
        }

        /* A stub or unknown entity: the player ids match the armor materials of the packs best. */
        return ids.applyAsInt(new NamespacedId("minecraft", "player"));
    }

    private static int resolveItemId(Item item)
    {
        Object2IntFunction<NamespacedId> ids = WorldRenderingSettings.INSTANCE.getItemIds();

        if (ids == null || item == null)
        {
            return 0;
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);

        return ids.applyAsInt(new NamespacedId(id.getNamespace(), id.getPath()));
    }

    /** Block items use the block state ids and every other item the item ids, as Iris does. */
    private static int resolveRenderedItemId(ItemStack stack)
    {
        Item item = stack.getItem();

        if (item instanceof BlockItem blockItem)
        {
            Object2IntMap<BlockState> blockIds = WorldRenderingSettings.INSTANCE.getBlockStateIds();

            if (blockIds != null)
            {
                return blockIds.getOrDefault(blockItem.getBlock().defaultBlockState(), 0);
            }
        }

        return resolveItemId(item);
    }

    private static int resolveTrimItemId(ArmorTrim trim)
    {
        Object2IntFunction<NamespacedId> ids = WorldRenderingSettings.INSTANCE.getItemIds();

        if (ids == null)
        {
            return 0;
        }

        return ids.applyAsInt(new NamespacedId("minecraft", "trim_" + trim.material().value().assetName()));
    }

    private static Object2IntFunction<NamespacedId> entityIds()
    {
        Object2IntFunction<NamespacedId> ids = WorldRenderingSettings.INSTANCE.getEntityIds();

        return ids == null ? NO_IDS : ids;
    }
}
