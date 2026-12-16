package com.example.dashscythe;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, DashScytheMod.MODID);

    public static final RegistryObject<Item> DASH_SCYTHE = ITEMS.register("dash_scythe",
            () -> new DashScytheItem(new Item.Properties()
                    .stacksTo(1)
                    .durability(1561)
                    .rarity(Rarity.RARE)));
}
