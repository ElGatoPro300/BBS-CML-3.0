package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.blocks.CloseContainerActionClip;
import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.brigadier.ParseResults;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mixin(ServerGamePacketListenerImpl.class)
public class ServerPlayNetworkHandlerMixin
{
    private static final Map<UUID, BlockPos> OPEN_CONTAINERS = new HashMap<>();

    @Shadow
    public ServerPlayer player;

    @Inject(method = "parseCommand", at = @At("HEAD"))
    public void onParse(String command, CallbackInfoReturnable<ParseResults<CommandSourceStack>> info)
    {
        BBSMod.getActions().addAction(this.player, () ->
        {
            CommandActionClip clip = new CommandActionClip();

            clip.command.set(command);

            return clip;
        });
    }

    @WrapOperation(method = "handleUseItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayerGameMode;useItemOn(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult bbs$recordBlockInteract(ServerPlayerGameMode manager, ServerPlayer player, Level world, ItemStack stack, InteractionHand hand, BlockHitResult hitResult, Operation<InteractionResult> original)
    {
        if (!BBSMod.getActions().isRecording(player))
        {
            return original.call(manager, player, world, stack, hand, hitResult);
        }

        InteractBlockActionClip clip = new InteractBlockActionClip();
        clip.hit.setHitResult(hitResult);
        clip.hand.set(hand == InteractionHand.MAIN_HAND);
        InteractionResult result = BBSMod.getActions().capture(player, clip,
            () -> original.call(manager, player, world, stack, hand, hitResult), InteractionResult::consumesAction);

        /* The container that stays open until the screen is closed, which the close clip needs to know */
        if (result.consumesAction())
        {
            Block block = world.getBlockState(hitResult.getBlockPos()).getBlock();

            if (block instanceof ChestBlock || block instanceof AbstractFurnaceBlock)
            {
                OPEN_CONTAINERS.put(player.getUUID(), hitResult.getBlockPos().immutable());
            }
        }

        return result;
    }

    @Inject(method = "handleContainerClose", at = @At("HEAD"))
    private void bbs$recordContainerClose(ServerboundContainerClosePacket packet, CallbackInfo ci)
    {
        BlockPos containerPos = OPEN_CONTAINERS.remove(this.player.getUUID());

        if (containerPos == null)
        {
            return;
        }

        BBSMod.getActions().addAction(this.player, () ->
        {
            CloseContainerActionClip clip = new CloseContainerActionClip();
            BlockState state = this.player.level().getBlockState(containerPos);

            clip.x.set(containerPos.getX());
            clip.y.set(containerPos.getY());
            clip.z.set(containerPos.getZ());

            /* A furnace changes its state while it is open, so the clip puts back the one it had */
            if (state.getBlock() instanceof AbstractFurnaceBlock)
            {
                clip.applyState.set(true);
                clip.state.set(state);
            }

            return clip;
        });
    }
}
