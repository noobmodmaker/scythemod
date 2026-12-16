package com.example.dashscythe;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class DashScytheItem extends Item {
    /** Player's bare hand already deals 1, so 11 + 1 = 12 damage = 6 hearts. */
    public static final double ATTACK_DAMAGE_BONUS = 11.0D;
    /** Player base attack speed is 4.0, so -2.4 gives 1.6 (same as a sword). */
    public static final double ATTACK_SPEED_MODIFIER = -2.4D;

    public static final double DASH_DISTANCE = 8.0D;
    public static final double DASH_STEP = 0.25D;
    public static final int DASH_COOLDOWN_TICKS = 20;

    private final Multimap<Attribute, AttributeModifier> attributeModifiers;

    public DashScytheItem(Properties properties) {
        super(properties);
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", ATTACK_DAMAGE_BONUS,
                AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Weapon modifier", ATTACK_SPEED_MODIFIER,
                AttributeModifier.Operation.ADDITION));
        this.attributeModifiers = builder.build();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? this.attributeModifiers : super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.hurtAndBreak(1, attacker, entity -> entity.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        if (level.isClientSide) {
            // The server does the real work; the client just swings.
            return InteractionResultHolder.sidedSuccess(stack, true);
        }

        Vec3 start = player.position();
        Vec3 direction = player.getLookAngle().normalize();
        Vec3 end = findDashEnd(level, player, start, direction);

        if (end.distanceToSqr(start) < 0.01D) {
            // Blocked immediately (wall in front of you).
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6F, 1.0F);
            return InteractionResultHolder.fail(stack);
        }

        if (level instanceof ServerLevel serverLevel) {
            spawnTrail(serverLevel, start, end);
        }

        level.playSound(null, start.x, start.y, start.z,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 1.2F);

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.teleport(end.x, end.y, end.z, serverPlayer.getYRot(), serverPlayer.getXRot());
        } else {
            player.teleportTo(end.x, end.y, end.z);
        }
        player.resetFallDistance();
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;

        level.playSound(null, end.x, end.y, end.z,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 0.9F);

        player.getCooldowns().addCooldown(this, DASH_COOLDOWN_TICKS);
        player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));

        return InteractionResultHolder.sidedSuccess(stack, false);
    }

    /** Walks along the look direction in small steps and stops right before anything solid. */
    private static Vec3 findDashEnd(Level level, Player player, Vec3 start, Vec3 direction) {
        int steps = (int) Math.round(DASH_DISTANCE / DASH_STEP);
        Vec3 end = start;

        for (int i = 1; i <= steps; i++) {
            Vec3 offset = direction.scale(i * DASH_STEP);
            AABB box = player.getBoundingBox().move(offset);

            if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()) {
                break;
            }
            if (!level.getWorldBorder().isWithinBounds(box)) {
                break;
            }
            if (!level.noCollision(player, box)) {
                break;
            }
            end = start.add(offset);
        }
        return end;
    }

    private static void spawnTrail(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        int points = Math.max(1, (int) Math.ceil(delta.length() * 2));
        for (int i = 0; i <= points; i++) {
            Vec3 p = start.add(delta.scale((double) i / points));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y + 1.0D, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(ParticleTypes.CLOUD, p.x, p.y + 0.9D, p.z, 2, 0.15D, 0.25D, 0.15D, 0.01D);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-click: dash 8 blocks where you look")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
