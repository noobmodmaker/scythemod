package com.proprasad.soulreaper;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class SoulReaperScytheItem extends Item {
    private static final UUID DAMAGE_UUID = UUID.fromString("d6c0a6e1-5c7a-4d0e-8b4a-000000000001");
    private static final UUID SPEED_UUID = UUID.fromString("d6c0a6e1-5c7a-4d0e-8b4a-000000000002");
    private final Multimap<Attribute, AttributeModifier> attributes;

    public SoulReaperScytheItem() {
        super(new Item.Properties().stacksTo(1).durability(900));
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        // Player base damage (1) + 11 = 12 damage = 6 hearts.
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(DAMAGE_UUID, "Scythe damage", 11.0D, AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(SPEED_UUID, "Scythe speed", -2.4D, AttributeModifier.Operation.ADDITION));
        attributes = builder.build();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        return slot == EquipmentSlot.MAINHAND ? attributes : super.getAttributeModifiers(slot, stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (serverPlayer.getCooldowns().isOnCooldown(this)) {
                return InteractionResultHolder.fail(stack);
            }
            Vec3 direction = serverPlayer.getLookAngle().normalize();
            Vec3 start = serverPlayer.position();
            Vec3 destination = start;
            // Move along the exact camera/look direction, including upward or downward while airborne.
            // Collision is checked in small increments so the dash stops safely before solid blocks.
            for (int i = 1; i <= 16; i++) {
                Vec3 candidate = start.add(direction.scale(i * 0.5D));
                Vec3 offset = candidate.subtract(start);
                if (!level.noCollision(serverPlayer, serverPlayer.getBoundingBox().move(offset))) break;
                destination = candidate;
            }
            if (destination.distanceTo(start) > 0.1D) {
                serverPlayer.teleportTo(destination.x, destination.y, destination.z);
                serverPlayer.resetFallDistance();
                serverPlayer.getCooldowns().addCooldown(this, 30);
                serverPlayer.swing(hand, true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
