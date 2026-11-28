package mchorse.bbs_mod.ui.film.controller;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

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
        MinecraftClient client = MinecraftClient.getInstance();

        if (client.player == null || client.interactionManager == null)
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
        MinecraftClient client = MinecraftClient.getInstance();

        if (client.player == null || client.interactionManager == null)
        {
            return;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT)
        {
            client.interactionManager.cancelBlockBreaking();
        }
        else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && client.player.isUsingItem())
        {
            client.interactionManager.stopUsingItem(client.player);
        }
    }

    /**
     * Keep breaking the block in front of the player while the left button is held
     */
    public void updateBlockBreaking(boolean leftPressed)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (!leftPressed || client.player == null || client.interactionManager == null)
        {
            return;
        }

        HitResult hit = this.raycast(client.player, true);

        if (hit.getType() != HitResult.Type.BLOCK)
        {
            client.interactionManager.cancelBlockBreaking();

            return;
        }

        BlockHitResult blockHit = (BlockHitResult) hit;
        HitResult previous = client.crosshairTarget;

        /* Mods hook these calls and read the crosshair target of the game as the block that is being hit (see attack) */
        client.crosshairTarget = blockHit;

        try
        {
            client.interactionManager.updateBlockBreakingProgress(blockHit.getBlockPos(), blockHit.getSide());
        }
        finally
        {
            client.crosshairTarget = previous;
        }
    }

    private void attack(MinecraftClient client)
    {
        ClientPlayerEntity player = client.player;
        ClientPlayerInteractionManager interactions = client.interactionManager;
        HitResult hit = this.raycast(player, true);
        HitResult previous = client.crosshairTarget;

        /* The ray of the film is not the crosshair of the game, and mods that hook these calls (Axiom casts the crosshair target of the game to a block hit) read the crosshair: it is set to the hit of the
         * film while the call runs, or a block attack with the crosshair on an entity throws a ClassCastException */
        client.crosshairTarget = hit;

        try
        {
            if (hit.getType() == HitResult.Type.ENTITY)
            {
                interactions.attackEntity(player, ((EntityHitResult) hit).getEntity());
            }
            else if (hit.getType() == HitResult.Type.BLOCK)
            {
                BlockHitResult blockHit = (BlockHitResult) hit;

                interactions.attackBlock(blockHit.getBlockPos(), blockHit.getSide());
            }
        }
        finally
        {
            client.crosshairTarget = previous;
        }

        player.swingHand(Hand.MAIN_HAND);
    }

    private void use(MinecraftClient client)
    {
        ClientPlayerEntity player = client.player;
        ClientPlayerInteractionManager interactions = client.interactionManager;
        HitResult hit = this.raycast(player, false);
        HitResult previous = client.crosshairTarget;

        /* Same as in attack: the crosshair target of the game is the hit of the film while the interaction runs */
        client.crosshairTarget = hit;

        try
        {
            this.interact(player, interactions, hit);
        }
        finally
        {
            client.crosshairTarget = previous;
        }
    }

    private void interact(ClientPlayerEntity player, ClientPlayerInteractionManager interactions, HitResult hit)
    {
        for (Hand hand : Hand.values())
        {
            if (hit.getType() == HitResult.Type.ENTITY)
            {
                EntityHitResult entityHit = (EntityHitResult) hit;
                ActionResult atLocation = interactions.interactEntityAtLocation(player, entityHit.getEntity(), entityHit, hand);

                if (this.finishUse(player, hand, atLocation))
                {
                    return;
                }

                if (this.finishUse(player, hand, interactions.interactEntity(player, entityHit.getEntity(), hand)))
                {
                    return;
                }
            }
            else if (hit.getType() == HitResult.Type.BLOCK && this.finishUse(player, hand, interactions.interactBlock(player, hand, (BlockHitResult) hit)))
            {
                return;
            }

            if (this.finishUse(player, hand, interactions.interactItem(player, hand)))
            {
                return;
            }
        }
    }

    /**
     * Vanilla {@code interact*} may not swing the hand, so mirror {@code shouldSwingHand}
     */
    private boolean finishUse(ClientPlayerEntity player, Hand hand, ActionResult result)
    {
        if (!result.isAccepted())
        {
            return false;
        }

        if (result instanceof ActionResult.Success success && success.swingSource() == ActionResult.SwingSource.CLIENT)
        {
            player.swingHand(hand);
        }

        return true;
    }

    /**
     * Ray from the live player's eyes along their look, skipping the ignored entities
     * (the replay's own actor body, which would otherwise eat the hit)
     */
    private HitResult raycast(ClientPlayerEntity player, boolean forAttack)
    {
        double entityRange = player.getEntityInteractionRange();
        double blockRange = player.getBlockInteractionRange();
        double maxRange = Math.max(entityRange, blockRange);
        Vec3d origin = player.getCameraPosVec(1F);
        Vec3d rotation = player.getRotationVec(1F);
        Vec3d end = origin.add(rotation.x * maxRange, rotation.y * maxRange, rotation.z * maxRange);
        HitResult blockHit = player.raycast(maxRange, 1F, false);
        double blockDistSq = blockHit.getType() != HitResult.Type.MISS ? blockHit.getPos().squaredDistanceTo(origin) : maxRange * maxRange;
        Box box = player.getBoundingBox().stretch(rotation.multiply(maxRange)).expand(1D, 1D, 1D);
        EntityHitResult entityHit = ProjectileUtil.raycast(player, origin, end, box, entity -> !entity.isSpectator() && entity.canHit() && !this.ignored.test(entity), blockDistSq);

        if (entityHit != null)
        {
            double allowed = forAttack ? entityRange : Math.max(entityRange, blockRange);

            if (entityHit.getPos().distanceTo(origin) <= allowed + 1.0E-4D)
            {
                return entityHit;
            }
        }

        if (blockHit.getType() == HitResult.Type.BLOCK && blockHit.getPos().distanceTo(origin) <= blockRange + 1.0E-4D)
        {
            return blockHit;
        }

        return BlockHitResult.createMissed(end, player.getHorizontalFacing(), player.getBlockPos());
    }
}
