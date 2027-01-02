package dev.electromagnetic.sablecfs.content.item;

import dev.electromagnetic.sablecfs.field.FieldCoilRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Right-click a block to place a real 100 Hz axisymmetric coil/conductor field at the hit point;
 * right-click air to place it four metres ahead. Shift-right-click clears this player's field.
 */
public final class FieldCoilItem extends Item {
    public FieldCoilItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)
                || !(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.PASS;
        }
        if (serverPlayer.isShiftKeyDown()) {
            reportClear(serverPlayer, level);
            return InteractionResult.CONSUME;
        }
        final Vec3 normal = Vec3.atLowerCornerOf(context.getClickedFace().getNormal());
        final Vec3 origin = context.getClickLocation().add(normal.scale(0.7));
        reportPlacement(serverPlayer, level, origin, normal);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player,
                                                  final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level instanceof ServerLevel serverLevel) {
            if (serverPlayer.isShiftKeyDown()) {
                reportClear(serverPlayer, serverLevel);
            } else {
                final Vec3 look = serverPlayer.getLookAngle();
                reportPlacement(serverPlayer, serverLevel,
                        serverPlayer.getEyePosition().add(look.scale(4.0)), look);
            }
        }
        return InteractionResultHolder.success(stack);
    }

    private static void reportPlacement(final ServerPlayer player, final ServerLevel level,
                                        final Vec3 origin, final Vec3 axis) {
        if (FieldCoilRuntime.place(level, player, origin, axis)) {
            player.displayClientMessage(Component.translatable(
                    "message.sablecfs.field_coil.placed"), true);
        } else {
            player.displayClientMessage(Component.translatable(
                    "message.sablecfs.field_coil.failed"), false);
        }
    }

    private static void reportClear(final ServerPlayer player, final ServerLevel level) {
        player.displayClientMessage(Component.translatable(FieldCoilRuntime.clear(level, player)
                ? "message.sablecfs.field_coil.cleared"
                : "message.sablecfs.field_coil.nothing_to_clear"), true);
    }

    @Override
    public boolean canAttackBlock(final BlockState state, final Level level,
                                  final BlockPos pos, final Player player) {
        return false;
    }

    @Override
    public void appendHoverText(final ItemStack stack, final Item.TooltipContext context,
                                final List<Component> tooltipComponents, final TooltipFlag flag) {
        tooltipComponents.add(Component.translatable("item.sablecfs.field_coil.tooltip"));
    }
}
