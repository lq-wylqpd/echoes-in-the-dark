package com.blindperception;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(BlindPerception.ID)
public final class BlindPerception {
    public static final String ID = "blind_perception";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final RegistryObject<Item> BLINDFOLD = ITEMS.register("blindfold", BlindfoldItem::new);
    public static final RegistryObject<Item> CANE = ITEMS.register("cane", CaneItem::new);

    public BlindPerception() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        CaneTapPayload.register();
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
                event.accept(BLINDFOLD.get());
                event.accept(CANE.get());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            InteractionResult result = CaneItem.tapHeld(event.getLevel(), event.getEntity(), event.getHand());
            if (result != InteractionResult.PASS) {
                event.setCancellationResult(result);
                event.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            InteractionResult result = CaneItem.tapHeld(event.getLevel(), event.getEntity(), event.getHand());
            if (result != InteractionResult.PASS) {
                event.setCancellationResult(result);
                event.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Finish event) ->
                BlindRecovery.onFinishUseItem(event));
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                BlindCommand.register(event.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.Clone event) ->
                Blindness.setInnate(event.getEntity(), Blindness.isInnate(event.getOriginal())));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                var data = player.getPersistentData();
                if (!data.getBoolean("blind_perception_free_notice_shown")) {
                    data.putBoolean("blind_perception_free_notice_shown", true);
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "§e[暗夜回声] §f免费开源作品（作者 §bLQ丶§f · github.com/lq-wylqpd）。花钱买的就是被倒卖狗坑了，别犹豫立刻去申请退款并差评！"));
                }
            }
        });
    }

    private static final class BlindfoldItem extends Item implements Equipable {
        BlindfoldItem() {
            super(new Properties().stacksTo(1));
        }

        @Override
        public EquipmentSlot getEquipmentSlot() {
            return EquipmentSlot.HEAD;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return swapWithEquipmentSlot(this, level, player, hand);
        }
    }
}
