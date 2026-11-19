package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;
import mchorse.bbs_mod.mixin.client.PovCreativeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovInteractionModeAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.world.GameMode;

import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** Scoped vanilla dependencies; the live player/handler and vanilla creative presentation are restored on failure too. */
public final class PovGuiScope implements AutoCloseable
{
    private final MinecraftClient client;
    private final ClientPlayerEntity previous;
    private final GameMode mode;
    private final ItemGroup tab;
    private final Quaternionf rotation;
    private final boolean shadows;
    private final List<ItemStack> creativeItems = new ArrayList<>();

    public PovGuiScope(PovGuiPlayer player, boolean creative)
    {
        this.client = MinecraftClient.getInstance();
        this.previous = this.client.player;
        this.mode = ((PovInteractionModeAccessor) this.client.interactionManager).bbs$getPovGameMode();
        this.tab = PovCreativeScreenAccessor.bbs$getPovTab();
        this.rotation = new Quaternionf(this.client.getEntityRenderDispatcher().getRotation());
        this.shadows = ((EntityRendererDispatcherInvoker) this.client.getEntityRenderDispatcher()).bbs$getRenderShadows();
        SimpleInventory inventory = PovCreativeScreenAccessor.bbs$getPovSharedInventory();
        for (int i = 0; i < inventory.size(); i++)
        {
            this.creativeItems.add(inventory.getStack(i).copy());
        }
        player.getAbilities().creativeMode = creative;
        ((PovInteractionModeAccessor) this.client.interactionManager).bbs$setPovGameMode(creative ? GameMode.CREATIVE : GameMode.SURVIVAL);
        this.client.player = player;
    }

    @Override
    public void close()
    {
        try
        {
            PovCreativeScreenAccessor.bbs$setPovTab(this.tab);
            SimpleInventory inventory = PovCreativeScreenAccessor.bbs$getPovSharedInventory();
            for (int i = 0; i < this.creativeItems.size(); i++)
            {
                inventory.setStack(i, this.creativeItems.get(i));
            }
        }
        finally
        {
            try
            {
                this.client.getEntityRenderDispatcher().setRotation(this.rotation);
                this.client.getEntityRenderDispatcher().setRenderShadows(this.shadows);
            }
            finally
            {
                try
                {
                    ((PovInteractionModeAccessor) this.client.interactionManager).bbs$setPovGameMode(this.mode);
                }
                finally
                {
                    this.client.player = this.previous;
                }
            }
        }
    }
}
