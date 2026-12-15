package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.blocks.PlaceBlockActionClip;
import mchorse.bbs_mod.actions.types.item.InventoryActionClip;
import mchorse.bbs_mod.actions.types.item.ItemActionClip;
import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.actions.types.item.ProjectileActionClip;
import mchorse.bbs_mod.actions.types.item.SpawnActionClip;
import mchorse.bbs_mod.actions.types.item.SpawnEntityActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.runtime.RecordedClipLayers;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class ActionRecorder
{
    private Film film;
    private ServerPlayer entity;
    private final ServerLevel world;
    private Clips clips = new Clips("...", BBSMod.getFactoryActionClips());
    private int tick;
    private int countdown;
    private int initialTick;
    private ActionCapture capture;
    private final WorldItemRecorder worldItems = new WorldItemRecorder();
    private final InventoryRecorder inventory = new InventoryRecorder();
    private int lastAttackTick = -1;
    private int lastSwingTicks = -1;
    private boolean itemActionAtTick;
    /** Whether the film shows the casts of this take with its fishing lines. */
    private boolean bobbersAsRopes;
    /** Whether the film shows the experience orbs of this take with replays of their own. */
    private boolean orbsAsReplays;
    /** The sounds of casting and reeling in, which the fishing lines play. */
    private static final String ROD_SOUNDS = "minecraft:entity.fishing_bobber.";

    public ActionRecorder(Film film, ServerPlayer entity, int tick, int countdown)
    {
        this.film = film;
        this.entity = entity;
        this.world = entity.level();
        this.tick = tick;
        this.countdown = countdown;
        this.initialTick = tick;
        if (countdown == 0)
        {
            this.append(this.inventory.sample(entity));
            this.worldItems.sample(entity).forEach(this::append);
        }
    }

    public Film getFilm()
    {
        return this.film;
    }

    public ServerLevel getWorld()
    {
        return this.world;
    }

    public Clips getClips()
    {
        return this.clips;
    }

    public int getInitialTick()
    {
        return this.initialTick;
    }

    /** The real bobbers of this take are not cast again, nor the rod heard apart: their clips are kept, switched off. */
    public void showBobbersAsRopes()
    {
        this.bobbersAsRopes = true;
    }

    /** The orbs of this take are not spawned again: their clips are kept, switched off. */
    public void showOrbsAsReplays()
    {
        this.orbsAsReplays = true;
    }

    public Clips composeClips()
    {
        if (this.countdown == 0)
        {
            InventoryActionClip last = this.inventory.sample(this.entity);
            if (last != null)
            {
                this.append(last);
            }
        }
        if (this.countdown == 0)
        {
            this.worldItems.sample(this.entity).forEach(this::append);
        }
        if (this.bobbersAsRopes)
        {
            for (Clip clip : this.clips.get())
            {
                if (clip instanceof ProjectileActionClip shot && shot.isFishingBobber())
                {
                    shot.enabled.set(false);
                }
                else if (clip instanceof SoundActionClip heard && heard.sound.get().startsWith(ROD_SOUNDS))
                {
                    heard.enabled.set(false);
                }
            }
        }

        if (this.orbsAsReplays)
        {
            for (Clip clip : this.clips.get())
            {
                if (clip instanceof SpawnEntityActionClip spawn && spawn.data().getString("id").equals("minecraft:experience_orb"))
                {
                    spawn.enabled.set(false);
                }
            }
        }

        Clips clips = this.clips;

        RecordedClipLayers layers = new RecordedClipLayers();
        List<Clip> ordered = new ArrayList<>(clips.getClips(Clip.class));
        ordered.sort(Comparator.comparingInt(clip -> clip.tick.get()));
        for (Clip clip : ordered)
        {
            clip.layer.set(layers.assign(clip.tick.get(), clip.duration.get()));
        }

        return clips;
    }

    public void add(ActionClip clip)
    {
        if (this.capture != null)
        {
            this.capture.outcomes.add(clip);
            this.capture.nestedAction |= clip instanceof PlaceBlockActionClip;

            if (clip instanceof ItemDropActionClip && this.capture.action instanceof UseItemActionClip use)
            {
                use.capturedDrops.set(true);
            }
            return;
        }

        this.append(clip);
    }

    private void append(ActionClip clip)
    {
        if (this.countdown > 0)
        {
            return;
        }

        if (clip instanceof InventoryActionClip inventory && !inventory.baseline.get())
        {
            inventory.worldTransfer.set(this.itemActionAtTick);
        }
        this.itemActionAtTick |= clip instanceof ItemActionClip && !(clip instanceof WorldItemActionClip);
        clip.tick.set(this.tick);
        clip.duration.set(1);

        this.clips.addClip(clip);

        if (clip instanceof AttackActionClip attack && !attack.target.uuid.get().isEmpty())
        {
            this.lastAttackTick = this.tick;
        }
    }

    public <T> T capture(ActionClip action, Supplier<T> operation, Predicate<T> accepted)
    {
        ActionCapture previous = this.capture;
        ActionCapture current = new ActionCapture(action);
        this.capture = current;
        List<ItemStack> before = ActionInventoryCapture.snapshot(this.entity);

        try
        {
            T result = operation.get();

            for (ActionClip outcome : current.outcomes)
            {
                if (outcome instanceof PlaceBlockActionClip placement)
                {
                    placement.captureBlockEntity(this.entity.level());
                }
            }
            List<ItemStack> consumed = ActionInventoryCapture.consumed(before, this.entity);
            action.consumedItems.setStacks(consumed);

            ActionClip primary = current.primary();

            if (current.nestedAction && primary != null && primary.consumedItems.getStacks().isEmpty())
            {
                primary.consumedItems.setStacks(consumed);
            }

            if (current.nestedAction && primary != null)
            {
                primary.capturedSpawns.set(primary.capturedSpawns.get() || action.capturedSpawns.get());
                primary.capturedSounds.set(primary.capturedSounds.get() || action.capturedSounds.get());
            }

            if (accepted.test(result) && !current.nestedAction)
            {
                current.outcomes.addFirst(action);
            }

            if (previous == null)
            {
                current.outcomes.forEach(this::append);
            }
            else
            {
                previous.nestedAction |= accepted.test(result);
                previous.outcomes.addAll(current.outcomes);
                previous.spawns.addAll(current.spawns);
            }

            return result;
        }
        finally
        {
            this.capture = previous;
        }
    }

    public void observeItem(ItemEntity item)
    {
        if (this.countdown == 0)
        {
            WorldItemActionClip frame = this.worldItems.observe(item);
            if (frame != null)
            {
                this.add(frame);
            }
        }
    }

    public void projectile(ActionClip action)
    {
        if (this.capture == null)
        {
            this.add(action);
        }
        else
        {
            this.capture.projectile(action);
        }
    }

    public boolean isCapturing(Entity entity)
    {
        return this.capture != null && entity.level() == this.entity.level();
    }

    public boolean containsSpawn(Entity entity)
    {
        return this.capture != null && this.capture.spawns.contains(entity.getUUID());
    }

    public void spawned(Entity entity)
    {
        if (entity.isPassenger() && this.capture != null && this.capture.spawns.contains(entity.getVehicle().getUUID()))
        {
            return;
        }

        if (this.capture == null || !this.capture.spawns.add(entity.getUUID()))
        {
            return;
        }

        SpawnActionClip clip = entity instanceof Projectile ? new ProjectileActionClip()
            : entity instanceof ItemEntity ? new ItemDropActionClip() : new SpawnEntityActionClip();

        if (entity instanceof Projectile)
        {
            clip.captureRelative(entity, this.entity);
        }
        else
        {
            clip.capture(entity);
        }

        if (entity instanceof ItemEntity item)
        {
            this.observeItem(item);
            clip.itemStack.set(item.getItem().copy());
            ((ItemDropActionClip) clip).consumeOwnership.set(false);

            if (this.capture.action instanceof UseItemActionClip use)
            {
                use.capturedDrops.set(true);
            }
        }

        this.capture.action.capturedSpawns.set(true);

        if (entity instanceof Projectile)
        {
            this.capture.projectile(clip);
        }
        else
        {
            this.capture.outcomes.add(clip);
        }
    }

    public void sound(SoundActionClip clip)
    {
        if (this.capture != null)
        {
            this.capture.action.capturedSounds.set(true);
            this.capture.outcomes.add(clip);
        }
    }

    public boolean isCapturing(ServerLevel world)
    {
        return this.capture != null && this.entity.level() == world;
    }

    public void tick(ServerPlayer player)
    {
        if (this.countdown > 0)
        {
            this.countdown -= 1;
            if (this.countdown == 0)
            {
                this.append(this.inventory.sample(player));
                this.worldItems.sample(player).forEach(this::append);
            }
            return;
        }

        boolean isSwinging = player.isSwinging();
        int currentTicks = player.swingState != null ? player.swingState.ticks : -1;

        if (isSwinging && (this.lastSwingTicks == -1 || currentTicks <= this.lastSwingTicks))
        {
            this.add(new SwipeActionClip());

            if (BBSSettings.recordingSwipeDamage.get() && this.lastAttackTick != this.tick)
            {
                AttackActionClip clip = new AttackActionClip();

                clip.damage.set(2F);
                this.add(clip);
            }
        }

        this.lastSwingTicks = isSwinging ? currentTicks : -1;

        InventoryActionClip inventory = this.inventory.sample(player);
        if (inventory != null)
        {
            this.append(inventory);
        }

        this.worldItems.sample(player).forEach(this::append);
        this.tick += 1;
        this.itemActionAtTick = false;
    }
}
