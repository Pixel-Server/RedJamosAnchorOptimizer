package de.anchortrainer.mixin;

import de.anchortrainer.AnchorTrainer;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
    /** Position where an anchor is about to be placed, or null. */
    @Unique
    private BlockPos anchortrainer$target;

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void anchortrainer$before(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                      CallbackInfoReturnable<InteractionResult> cir) {
        anchortrainer$target = null;
        if (!player.getItemInHand(hand).is(Items.RESPAWN_ANCHOR)) return;
        BlockPos pos = new BlockPlaceContext(player, hand, player.getItemInHand(hand), hit).getClickedPos();
        // Clicking an existing anchor is not a new placement
        if (!player.level().getBlockState(pos).is(Blocks.RESPAWN_ANCHOR)) anchortrainer$target = pos;
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void anchortrainer$after(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                     CallbackInfoReturnable<InteractionResult> cir) {
        BlockPos pos = anchortrainer$target;
        anchortrainer$target = null;
        if (pos != null && cir.getReturnValue().consumesAction()
                && player.level().getBlockState(pos).is(Blocks.RESPAWN_ANCHOR)) {
            AnchorTrainer.onAnchorPlaced(pos, hit);
        }
    }
}
