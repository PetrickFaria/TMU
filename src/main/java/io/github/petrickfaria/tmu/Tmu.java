package io.github.petrickfaria.tmu;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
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
    public static final RegistryObject<TmuBlock> TRANSMUTER = BLOCKS.register("transmuter", TmuBlock::new);
    public static final CreativeModeTab TAB = new CreativeModeTab(ID) {
        @Override public ItemStack makeIcon() { return new ItemStack(FRAGMENTITE.get()); }
    };
    public static final RegistryObject<Item> FRAGMENTITE =
            ITEMS.register("fragmentite", () -> new Item(new Item.Properties().tab(TAB)));
    public static final RegistryObject<BlockItem> BLOCK_ITEM = ITEMS.register("transmuter",
            () -> new BlockItem(TRANSMUTER.get(), new Item.Properties().tab(TAB)));
    public static final RegistryObject<BlockEntityType<TmuEntity>> ENTITY = ENTITIES.register("transmuter",
            () -> BlockEntityType.Builder.of(TmuEntity::new, TRANSMUTER.get()).build(null));
    public static final RegistryObject<EntityType<ArcaneGolem>> ARCANE_GOLEM = MOBS.register("arcane_golem",
            () -> EntityType.Builder.of(ArcaneGolem::new, MobCategory.MISC)
                    .sized(EntityType.IRON_GOLEM.getWidth(), EntityType.IRON_GOLEM.getHeight())
                    .clientTrackingRange(10).build(id("arcane_golem").toString()));
    public static final RegistryObject<MenuType<TmuMenu>> MENU = MENUS.register("transmuter",
            () -> IForgeMenuType.create((id, inventory, data) -> {
                BlockPos pos = data.readBlockPos();
                return new TmuMenu(id, inventory, pos, null);
            }));

    public Tmu() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MOBS.register(bus);
        MENUS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(ARCANE_GOLEM.get(), ArcaneGolem.attributes()));
        bus.addListener(TmuGameTests::register);
        var forge = MinecraftForge.EVENT_BUS;
        forge.register(ArcaneTransformation.class);
        forge.addListener((ServerAboutToStartEvent event) -> Prices.reset());
        forge.addListener((ServerStartingEvent event) -> {
            var server = event.getServer();
            Prices.load(server.getRecipeManager(), server.getResourceManager());
        });
        forge.addListener(EventPriority.LOWEST, (OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) {
                var server = event.getPlayerList().getServer();
                Prices.load(server.getRecipeManager(), server.getResourceManager());
            }
            var sheet = new Packets.PriceSheet(Prices.table());
            if (event.getPlayer() != null) Packets.sendPrices(event.getPlayer(), sheet);
            else event.getPlayerList().getPlayers().forEach(player -> Packets.sendPrices(player, sheet));
        });
        forge.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        forge.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        forge.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) TmuPlayerData.syncBalance(player);
        });
        Packets.register();
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }
}
