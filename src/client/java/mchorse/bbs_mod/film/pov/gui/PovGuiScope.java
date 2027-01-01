package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;
import mchorse.bbs_mod.mixin.client.PovCreativeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovInteractionModeAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** Scoped vanilla dependencies; the live player/handler and vanilla creative presentation are restored on failure too. */
public final class PovGuiScope implements AutoCloseable
{
    private final Minecraft client;
    private final LocalPlayer previous;
    private final GameType mode;
    private final CreativeModeTab tab;
    private final Quaternionf rotation;
    private final boolean shadows;
    private final List<ItemStack> creativeItems = new ArrayList<>();

    public PovGuiScope(PovGuiPlayer player, boolean creative)
    {
        this.client = Minecraft.getInstance();
        this.previous = this.client.player;
        this.mode = ((PovInteractionModeAccessor) this.client.gameMode).bbs$getPovGameMode();
        this.tab = PovCreativeScreenAccessor.bbs$getPovTab();
        this.rotation = new Quaternionf(this.client.getEntityRenderDispatcher().cameraOrientation());
        this.shadows = ((EntityRendererDispatcherInvoker) this.client.getEntityRenderDispatcher()).bbs$getRenderShadows();
        SimpleContainer inventory = PovCreativeScreenAccessor.bbs$getPovSharedInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            this.creativeItems.add(inventory.getItem(i).copy());
        }
        player.getAbilities().instabuild = creative;
        ((PovInteractionModeAccessor) this.client.gameMode).bbs$setPovGameMode(creative ? GameType.CREATIVE : GameType.SURVIVAL);
        this.client.player = player;
    }

    @Override
    public void close()
    {
        try
        {
            PovCreativeScreenAccessor.bbs$setPovTab(this.tab);
            SimpleContainer inventory = PovCreativeScreenAccessor.bbs$getPovSharedInventory();
            for (int i = 0; i < this.creativeItems.size(); i++)
            {
                inventory.setItem(i, this.creativeItems.get(i));
            }
        }
        finally
        {
            try
            {
                this.client.getEntityRenderDispatcher().overrideCameraOrientation(this.rotation);
                this.client.getEntityRenderDispatcher().setRenderShadow(this.shadows);
            }
            finally
            {
                try
                {
                    ((PovInteractionModeAccessor) this.client.gameMode).bbs$setPovGameMode(this.mode);
                }
                finally
                {
                    this.client.player = this.previous;
                }
            }
        }
    }
}
