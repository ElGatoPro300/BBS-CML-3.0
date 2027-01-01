package mchorse.bbs_mod.ui.film.controller;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.lwjgl.glfw.GLFW;

import java.util.function.Predicate;

/**
 * Vanilla attack / use while an actor is controlled.
 *
 * <p>While control has the OS cursor disabled, the absolute mouse coordinates still move
 * over the editor, so clicks never reach the world. This routes them to the vanilla
 * interaction manager from the player's eyes and look (the film camera crosshair is
 * useless while orbiting or following a path).</p>
 */
public class FilmControlInteraction
{
    private final Predicate<Entity> ignored;

    public FilmControlInteraction(Predicate<Entity> ignored)
    {
        this.ignored = ignored;
    }

    public void press(int button)
    {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.gameMode == null)
        {
            return;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT)
        {
            this.attack(client);
        }
        else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT)
        {
            this.use(client);
        }
    }

    public void release(int button)
    {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.gameMode == null)
        {
            return;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT)
        {
            client.gameMode.stopDestroyBlock();
        }
        else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && client.player.isUsingItem())
        {
            client.gameMode.releaseUsingItem(client.player);
        }
    }

    /**
     * Keep breaking the block in front of the player while the left button is held
     */
    public void updateBlockBreaking(boolean leftPressed)
    {
        Minecraft client = Minecraft.getInstance();

        if (!leftPressed || client.player == null || client.gameMode == null)
        {
            return;
        }

        HitResult hit = this.raycast(client.player, true);

        if (hit.getType() != HitResult.Type.BLOCK)
        {
            client.gameMode.stopDestroyBlock();

            return;
        }

        BlockHitResult blockHit = (BlockHitResult) hit;
        HitResult previous = client.hitResult;

        /* Mods hook these calls and read the crosshair target of the game as the block that is being hit (see attack) */
        client.hitResult = blockHit;

        try
        {
            client.gameMode.continueDestroyBlock(blockHit.getBlockPos(), blockHit.getDirection());
        }
        finally
        {
            client.hitResult = previous;
        }
    }

    private void attack(Minecraft client)
    {
        LocalPlayer player = client.player;
        MultiPlayerGameMode interactions = client.gameMode;
        HitResult hit = this.raycast(player, true);
        HitResult previous = client.hitResult;

        /* The ray of the film is not the crosshair of the game, and mods that hook these calls (Axiom casts the crosshair target of the game to a block hit) read the crosshair: it is set to the hit of the
         * film while the call runs, or a block attack with the crosshair on an entity throws a ClassCastException */
        client.hitResult = hit;

        try
        {
            if (hit.getType() == HitResult.Type.ENTITY)
            {
                interactions.attack(player, ((EntityHitResult) hit).getEntity());
            }
            else if (hit.getType() == HitResult.Type.BLOCK)
            {
                BlockHitResult blockHit = (BlockHitResult) hit;

                interactions.startDestroyBlock(blockHit.getBlockPos(), blockHit.getDirection());
            }
        }
        finally
        {
            client.hitResult = previous;
        }

        player.swing(InteractionHand.MAIN_HAND);
    }

    private void use(Minecraft client)
    {
        LocalPlayer player = client.player;
        MultiPlayerGameMode interactions = client.gameMode;
        HitResult hit = this.raycast(player, false);
        HitResult previous = client.hitResult;

        /* Same as in attack: the crosshair target of the game is the hit of the film while the interaction runs */
        client.hitResult = hit;

        try
        {
            this.interact(player, interactions, hit);
        }
        finally
        {
            client.hitResult = previous;
        }
    }

    private void interact(LocalPlayer player, MultiPlayerGameMode interactions, HitResult hit)
    {
        for (InteractionHand hand : InteractionHand.values())
        {
            if (hit.getType() == HitResult.Type.ENTITY)
            {
                EntityHitResult entityHit = (EntityHitResult) hit;
                InteractionResult atLocation = interactions.interactAt(player, entityHit.getEntity(), entityHit, hand);

                if (this.finishUse(player, hand, atLocation))
                {
                    return;
                }

                if (this.finishUse(player, hand, interactions.interact(player, entityHit.getEntity(), hand)))
                {
                    return;
                }
            }
            else if (hit.getType() == HitResult.Type.BLOCK && this.finishUse(player, hand, interactions.useItemOn(player, hand, (BlockHitResult) hit)))
            {
                return;
            }

            if (this.finishUse(player, hand, interactions.useItem(player, hand)))
            {
                return;
            }
        }
    }

    /**
     * Vanilla {@code interact*} may not swing the hand, so mirror {@code shouldSwingHand}
     */
    private boolean finishUse(LocalPlayer player, InteractionHand hand, InteractionResult result)
    {
        if (!result.consumesAction())
        {
            return false;
        }

        if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.CLIENT)
        {
            player.swing(hand);
        }

        return true;
    }

    /**
     * Ray from the live player's eyes along their look, skipping the ignored entities
     * (the replay's own actor body, which would otherwise eat the hit)
     */
    private HitResult raycast(LocalPlayer player, boolean forAttack)
    {
        double entityRange = player.entityInteractionRange();
        double blockRange = player.blockInteractionRange();
        double maxRange = Math.max(entityRange, blockRange);
        Vec3 origin = player.getEyePosition(1F);
        Vec3 rotation = player.getViewVector(1F);
        Vec3 end = origin.add(rotation.x * maxRange, rotation.y * maxRange, rotation.z * maxRange);
        HitResult blockHit = player.pick(maxRange, 1F, false);
        double blockDistSq = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation().distanceToSqr(origin) : maxRange * maxRange;
        AABB box = player.getBoundingBox().expandTowards(rotation.scale(maxRange)).inflate(1D, 1D, 1D);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(player, origin, end, box, entity -> !entity.isSpectator() && entity.isPickable() && !this.ignored.test(entity), blockDistSq);

        if (entityHit != null)
        {
            double allowed = forAttack ? entityRange : Math.max(entityRange, blockRange);

            if (entityHit.getLocation().distanceTo(origin) <= allowed + 1.0E-4D)
            {
                return entityHit;
            }
        }

        if (blockHit.getType() == HitResult.Type.BLOCK && blockHit.getLocation().distanceTo(origin) <= blockRange + 1.0E-4D)
        {
            return blockHit;
        }

        return BlockHitResult.miss(end, player.getDirection(), player.blockPosition());
    }
}
