package io.github.petrickfaria.tmu;

import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Tmu.ID)
@PrefixGameTestTemplate(false)
public final class TmuRecipeGameTests {
    private TmuRecipeGameTests() {}

    @GameTest(template = "empty")
    public static void quantitiesAlternativesAndChains(GameTestHelper test) {
        var recipes = new ArrayList<RecipePricing.Recipe<String>>();
        recipes.add(recipe("othermod:alloy", 5, List.of(option("iron", 3)), List.of(option("oak", 2))));
        recipes.add(recipe("thirdmod:gear", 1, List.of(option("othermod:alloy", 2))));
        recipes.add(recipe("thirdmod:gear", 1, List.of(option("iron", 2))));
        recipes.add(recipe("thirdmod:alternative", 1, List.of(option("unknown", 1), option("iron", 1), option("oak", 1))));
        recipes.add(recipe("thirdmod:unsupported", 1, List.of(option("unknown", 1)), List.of(option("oak", 1))));
        recipes.add(recipe("thirdmod:overrange", 1, List.of(option("max", 2))));
        recipes.add(recipe("thirdmod:lower_round", 2, List.of(option("round", 1))));
        recipes.add(recipe("thirdmod:sub_ten", 2, List.of(option("oak", 1))));
        String previous = "thirdmod:gear";
        for (int i = 0; i < 25; i++) {
            String next = "thirdmod:stage_" + i;
            recipes.add(recipe(next, 1, List.of(option(previous, 1)), List.of(option("oak", 1))));
            previous = next;
        }
        var prices = RecipePricing.solve(Map.of("iron", 4080L, "oak", 80L, "unknown", 0L,
                "max", Prices.MAX_ADMIN_TMU * 16, "round", 65 * 16L), recipes).inferred();
        check(prices.get("othermod:alloy") == 155 * 16L && prices.get("thirdmod:gear") == 310 * 16L,
                "Counts or cheapest cross-mod recipe were lost");
        check(prices.get("thirdmod:stage_24") == 435 * 16L && prices.get("thirdmod:alternative") == 80,
                "Deep recipe chain or cheapest priced alternative failed");
        check(!prices.containsKey("thirdmod:unsupported") && !prices.containsKey("thirdmod:overrange"),
                "An unknown ingredient or overflow created an invalid price");
        check(prices.get("thirdmod:lower_round") == 30 * 16L && prices.get("thirdmod:sub_ten") == 32,
                "Rounding would return more than the ingredients cost");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void cyclesAndUnsafeInputs(GameTestHelper test) {
        var recipes = List.of(
                recipe("unrooted:a", 1, List.of(option("unrooted:b", 1))),
                recipe("unrooted:b", 1, List.of(option("unrooted:a", 1))),
                recipe("productive:a", 1, List.of(option("anchor", 1))),
                recipe("productive:a", 2, List.of(option("productive:b", 1))),
                recipe("productive:b", 1, List.of(option("productive:a", 1))),
                recipe("recycle:cheap", 2, List.of(option("anchor", 1))),
                recipe("anchor", 1, List.of(option("recycle:cheap", 1))),
                recipe("balanced:a", 1, List.of(option("anchor", 1))),
                recipe("balanced:b", 1, List.of(option("balanced:a", 1))),
                recipe("balanced:a", 1, List.of(option("balanced:b", 1))));
        var result = RecipePricing.solve(Map.of("anchor", 100 * 16L), recipes);
        check(result.inferred().equals(Map.of("balanced:a", 1600L, "balanced:b", 1600L)),
                "Recipe cycle minted TMU or discarded a grounded balanced cycle");
        check(result.unsafe().contains("recycle:cheap"), "A cycle into a fixed price was not flagged");

        var output = new ItemStack(Tmu.BLOCK_ITEM.get());
        var input = new ItemStack(Tmu.FRAGMENTITE.get(), 3);
        var custom = Prices.normalizedRecipe("othermod:machine",
                new RecipeCostProvider.Cost(List.of(List.of(input)), output));
        check(custom.inputs().get(0).get(0).count() == 3, "Machine input count was lost");
        reject(new ItemStack(Items.WATER_BUCKET), output);
        reject(new ItemStack(Items.HONEY_BOTTLE), output);
        test.succeed();
    }

    @GameTest(template = "empty", batch = "tmu_recipe_reload", timeoutTicks = 200)
    public static void reloadAndTradeDerivedItems(GameTestHelper test) throws Exception {
        var server = test.getLevel().getServer();
        var repository = server.getPackRepository();
        var original = List.copyOf(repository.getSelectedIds());
        String packName = "tmu-recipe-fixture";
        String packId = "file/" + packName;
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(packName);
        var directory = pack.resolve("data/external_fixture/recipes");
        Files.createDirectories(directory);
        Files.writeString(pack.resolve("pack.mcmeta"), """
                {"pack":{"description":"TMU recipe verification","pack_format":10}}
                """);
        var recipe = directory.resolve("fixture.json");
        Files.writeString(recipe, """
                {"type":"minecraft:crafting_shapeless",
                 "ingredients":[{"item":"minecraft:iron_ingot"},{"item":"minecraft:iron_ingot"},{"item":"minecraft:iron_ingot"},
                                {"item":"minecraft:oak_planks"},{"item":"minecraft:oak_planks"}],
                 "result":{"item":"minecraft:petrified_oak_slab","count":5}}
                """);
        var active = new ArrayList<>(original);
        active.add(packId);
        var id = ForgeRegistries.ITEMS.getKey(Items.PETRIFIED_OAK_SLAB);
        var iron = ForgeRegistries.ITEMS.getKey(Items.IRON_INGOT);
        long initial = Prices.price(id);
        check(Prices.price(iron) == 255 * 16L, "Wrong iron baseline");
        try {
            repository.reload();
            check(repository.getAvailableIds().contains(packId), "Test datapack not discovered");
            server.reloadResources(active).join();
            check(Prices.price(id) == 155 * 16L && Prices.unlockPrice(id) == 155 * 16L,
                    "Recipe with a different namespace did not load or reprice on reload");

            var player = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "RecipeAdmin"));
            var commands = server.getCommands().getDispatcher();
            var operator = player.createCommandSourceStack().withPermission(2);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
            check(commands.execute("tmu set 300", operator) == 1 && Prices.price(id) == 180 * 16L,
                    "Administrative price did not invalidate its dependent recipe");
            check(commands.execute("tmu reset", operator) == 1 && Prices.price(id) == 155 * 16L,
                    "Reset did not restore the dependent quote");

            var pos = new BlockPos(1, 1, 1);
            test.setBlock(pos, Tmu.TRANSMUTER.get());
            var terminal = (TmuEntity) test.getLevel().getBlockEntity(test.absolutePos(pos));
            var actual = terminal.getBlockPos();
            player.setPos(actual.getX() + .5, actual.getY(), actual.getZ() + .5);
            var account = terminal.openAccount(player);
            var stack = new ItemStack(Items.PETRIFIED_OAK_SLAB);
            check(account.deposit(stack) && stack.isEmpty() && account.balance() == 155 * 16L,
                    "A normally registered recipe result could not be deposited");
            var menu = (TmuMenu) terminal.createMenu(4, player.getInventory(), player);
            check(menu.catalogEntries().stream().anyMatch(entry -> entry.id().equals(id) && entry.cost() == 155 * 16L),
                    "Derived price did not reach the catalog");
            check(account.produce(id, 0) == 1, "Derived result could not be generated");
            var generated = account.output().getItem(0);
            var tooltip = new ArrayList<Component>();
            PriceTooltip.append(tooltip, generated, Prices.price(id), Locale.ROOT);
            check(generated.is(Items.PETRIFIED_OAK_SLAB) && Prices.generated(generated)
                    && Prices.redemption(generated) == 155 * 12L && tooltip.size() >= 2,
                    "Generated ID, penalty or tooltip changed for a derived item");

            Files.writeString(recipe, """
                    {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:iron_ingot"}],
                     "result":{"item":"minecraft:petrified_oak_slab","count":1}}
                    """);
            server.reloadResources(active).join();
            check(Prices.price(id) == 255 * 16L, "Recipe replacement did not invalidate the cached quote");
        } finally {
            var saved = TmuPriceData.get(server);
            if (saved.remove(iron)) Prices.applyAdministrativePrices(saved);
            server.reloadResources(original).join();
        }
        check(Prices.price(id) == initial, "Removing a datapack kept its obsolete recipe price");
        test.succeed();
    }

    @SafeVarargs
    private static RecipePricing.Recipe<String> recipe(String item, int count, List<RecipePricing.Option<String>>... inputs) {
        return new RecipePricing.Recipe<>("fixture/" + item, List.of(inputs), item, count);
    }

    private static RecipePricing.Option<String> option(String item, int count) {
        return new RecipePricing.Option<>(item, count);
    }

    private static void reject(ItemStack input, ItemStack output) {
        try {
            Prices.normalizedRecipe("external_fixture:remainder", new RecipeCostProvider.Cost(List.of(List.of(input)), output));
        } catch (IllegalArgumentException exception) {
            check(exception.getMessage().equals("returned_or_reusable_input"), "Wrong remainder rejection reason");
            return;
        }
        throw new GameTestAssertException("A reusable/returned item was accepted as consumed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
