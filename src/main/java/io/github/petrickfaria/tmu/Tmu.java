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
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(Tmu.ID)
public final class Tmu {
    public static final String ID = "tmu";
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    private static final DeferredRegister<EntityType<?>> MOBS = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final RegistryObject<TmuBlock> TRANSMUTER = BLOCKS.register("transmuter",
            () -> new TmuBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key("transmuter"))
                    .mapColor(MapColor.STONE).strength(5, 24).noOcclusion()));
    public static final RegistryObject<Item> FRAGMENTITE = ITEMS.register("fragmentite",
            () -> new Item(new Item.Properties().setId(ITEMS.key("fragmentite"))));
    public static final RegistryObject<BlockItem> BLOCK_ITEM = ITEMS.register("transmuter",
            () -> new BlockItem(TRANSMUTER.get(), new Item.Properties().setId(ITEMS.key("transmuter")).useBlockDescriptionPrefix()));
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder().title(net.minecraft.network.chat.Component.translatable("itemGroup.tmu"))
                    .icon(() -> new ItemStack(FRAGMENTITE.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(BLOCK_ITEM.get());
                        output.accept(FRAGMENTITE.get());
                    }).build());
    public static final RegistryObject<BlockEntityType<TmuEntity>> ENTITY = ENTITIES.register("transmuter",
            () -> new BlockEntityType<>(TmuEntity::new, Set.of(TRANSMUTER.get())));
    public static final RegistryObject<EntityType<ArcaneGolem>> ARCANE_GOLEM = MOBS.register("arcane_golem",
            () -> EntityType.Builder.of(ArcaneGolem::new, MobCategory.MISC)
                    .sized(net.minecraft.world.entity.EntityTypes.IRON_GOLEM.getWidth(), net.minecraft.world.entity.EntityTypes.IRON_GOLEM.getHeight())
                    .clientTrackingRange(10).build(MOBS.key("arcane_golem")));
    public static final RegistryObject<MenuType<TmuMenu>> MENU = MENUS.register("transmuter",
            () -> IForgeMenuType.create((id, inventory, data) -> {
                BlockPos pos = data.readBlockPos();
                return new TmuMenu(id, inventory, pos, null);
            }));

    public Tmu(FMLJavaModLoadingContext context) {
        var bus = context.getModBusGroup();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MOBS.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        TmuTestRegistration.register(bus);
        EntityAttributeCreationEvent.BUS.addListener(event -> event.put(ARCANE_GOLEM.get(), ArcaneGolem.attributes()));
        ArcaneTransformation.register();
        RegisterCommandsEvent.BUS.addListener(TmuPriceCommands::registerEvent);
        ServerAboutToStartEvent.BUS.addListener(event -> Prices.reset());
        ServerStartedEvent.BUS.addListener(event -> {
            var server = event.getServer();
            TmuPlayerData.get(server.overworld());
            Prices.load(server);
        });
        OnDatapackSyncEvent.BUS.addListener(Priority.LOWEST, event -> {
            if (event.getPlayer() != null) {
                Packets.sendPrices(event.getPlayer(), new Packets.PriceSheet(Prices.table()));
            } else {
                Prices.load(event.getPlayerList().getServer());
                Packets.broadcastPrices(event.getPlayerList());
            }
        });
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        PlayerEvent.PlayerChangedDimensionEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        PlayerEvent.PlayerRespawnEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        Packets.register();
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }
}
