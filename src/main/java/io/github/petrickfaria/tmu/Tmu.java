package io.github.petrickfaria.tmu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

@Mod(Tmu.ID)
public final class Tmu {
    public static final String ID = "tmu";
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister<EntityType<?>> MOBS = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final DeferredHolder<Block, TmuBlock> TRANSMUTER = BLOCKS.register("transmuter",
            () -> new TmuBlock(BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id("transmuter")))
                    .mapColor(MapColor.STONE).strength(5, 24).noOcclusion()));
    public static final DeferredHolder<Item, Item> FRAGMENTITE = ITEMS.register("fragmentite",
            () -> new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id("fragmentite")))));
    public static final DeferredHolder<Item, BlockItem> BLOCK_ITEM = ITEMS.register("transmuter",
            () -> new BlockItem(TRANSMUTER.get(), new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id("transmuter"))).useBlockDescriptionPrefix()));
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder().title(net.minecraft.network.chat.Component.translatable("itemGroup.tmu"))
                    .icon(() -> new ItemStack(FRAGMENTITE.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(BLOCK_ITEM.get());
                        output.accept(FRAGMENTITE.get());
                    }).build());
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TmuEntity>> ENTITY = ENTITIES.register("transmuter",
            () -> new BlockEntityType<>(TmuEntity::new, Set.of(TRANSMUTER.get())));
    public static final DeferredHolder<EntityType<?>, EntityType<ArcaneGolem>> ARCANE_GOLEM = MOBS.register("arcane_golem",
            () -> EntityType.Builder.of(ArcaneGolem::new, MobCategory.MISC)
                    .sized(net.minecraft.world.entity.EntityType.IRON_GOLEM.getWidth(), net.minecraft.world.entity.EntityType.IRON_GOLEM.getHeight())
                    .clientTrackingRange(10).build(ResourceKey.create(Registries.ENTITY_TYPE, id("arcane_golem"))));
    public static final DeferredHolder<MenuType<?>, MenuType<TmuMenu>> MENU = MENUS.register("transmuter",
            () -> IMenuTypeExtension.create((id, inventory, data) -> {
                BlockPos pos = data.readBlockPos();
                return new TmuMenu(id, inventory, pos, null);
            }));

    public Tmu(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MOBS.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        TmuTestRegistration.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(ARCANE_GOLEM.get(), ArcaneGolem.attributes()));
        ArcaneTransformation.register();
        NeoForge.EVENT_BUS.addListener(TmuPriceCommands::registerEvent);
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> Prices.reset());
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var server = event.getServer();
            TmuPlayerData.get(server.overworld());
            Prices.load(server);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (OnDatapackSyncEvent event) -> {
            if (event.getPlayer() != null) {
                Packets.sendPrices(event.getPlayer(), new Packets.PriceSheet(Prices.table()));
            } else {
                Prices.load(event.getPlayerList().getServer());
                Packets.broadcastPrices(event.getPlayerList());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        bus.addListener(Packets::register);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }
}
