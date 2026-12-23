package io.github.petrickfaria.tmu;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DebugStickItem;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.core.registries.BuiltInRegistries;

public final class Prices {
    public static final int UNITS_PER_TMU = 16;
    static final long MAX_ADMIN_TMU = Long.MAX_VALUE / UNITS_PER_TMU;
    public static final String GENERATED = "tmu_generated";
    private static Map<Identifier, Long> referencePrices = Map.of();
    private static List<RecipePricing.Recipe<Identifier>> recipes = List.of();
    private static List<String> unsupportedRecipes = List.of();
    private static Map<Identifier, Long> prices = Map.of();
    private static Map<Identifier, Long> unlockPrices = Map.of();
    private static int revision;

    private Prices() {}

    static void reset() {
        referencePrices = Map.of();
        recipes = List.of();
        unsupportedRecipes = List.of();
        prices = Map.of();
        unlockPrices = Map.of();
        revision++;
    }
    static int revision() { return revision; }
    static long price(Identifier id) { return prices.getOrDefault(id, 0L); }
    public static boolean generated(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr(GENERATED, false);
    }
    static Map<Identifier, Long> table() { return prices; }
    static Map<Identifier, Long> unlockPrices() { return unlockPrices; }
    static long unlockPrice(Identifier id) { return id == null ? 0 : unlockPrices.getOrDefault(id, 0L); }

    static boolean commercialItem(Item item) {
        return item != null && !restrictedItem(item) && supportedStack(new ItemStack(item));
    }

    static boolean restrictedItem(Item item) {
        return item instanceof GameMasterBlockItem || item instanceof DebugStickItem
                || item == Items.BARRIER || item == Items.LIGHT || item == Items.STRUCTURE_VOID
                || item == Items.KNOWLEDGE_BOOK || item == Items.COMMAND_BLOCK_MINECART;
    }

    static long redemption(ItemStack stack) {
        return redemption(stack, price(BuiltInRegistries.ITEM.getKey(stack.getItem())));
    }

    public static long redemption(ItemStack stack, long unitPrice) {
        if (unitPrice <= 0 || restrictedItem(stack.getItem()) || !supportedStack(stack)) return 0;
        int damage = stack.isDamageableItem() ? stack.getDamageValue() : 0;
        long value = unitPrice;
        if (damage > 0) {
            int durability = stack.getMaxDamage();
            // Round down to quarters of a TMU before applying the exact 75% return.
            value = BigInteger.valueOf(unitPrice / 4).multiply(BigInteger.valueOf(durability - damage))
                    .divide(BigInteger.valueOf(durability)).longValueExact() * 4;
        }
        return generated(stack) ? value - value / 4 : value;
    }

    static void markGenerated(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(GENERATED, true));
    }

    static boolean supportedStack(ItemStack stack) {
        if (stack.isEmpty() || stack.is(Items.FILLED_MAP) || returnsBucket(stack)) return false;
        var custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (custom.getByteOr(GENERATED, (byte) 0) == 1) custom.remove(GENERATED);
        if (!custom.isEmpty() || stack.isBroken()) return false;
        if (!stack.getComponentsPatch().forget(type -> type == DataComponents.CUSTOM_DATA
                || (type == DataComponents.DAMAGE && stack.isDamageableItem())).isEmpty()) return false;
        // Capabilities may expose state outside the components used to price the stack.
        var access = ItemAccess.forStack(stack);
        // The vanilla shulker handler stores its contents in the CONTAINER component checked above.
        boolean vanillaShulker = stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock
                && BuiltInRegistries.ITEM.getKey(blockItem).getNamespace().equals("minecraft");
        return (vanillaShulker || stack.getCapability(Capabilities.Item.ITEM, access) == null)
                && (stack.is(Items.BUCKET) || stack.getCapability(Capabilities.Fluid.ITEM, access) == null)
                && stack.getCapability(Capabilities.Energy.ITEM, access) == null;
    }

    static boolean returnsBucket(ItemStack stack) {
        return stack.getCraftingRemainder().is(Items.BUCKET);
    }

    static Map<Item, BigDecimal> seedReferences() {
        var references = new HashMap<Item, BigDecimal>();
        readReferences("/tmu/emc.json", references, true);
        return references;
    }

    static Map<Item, BigDecimal> vanillaReferences() {
        var references = new HashMap<Item, BigDecimal>();
        readReferences("/tmu/projecte-vanilla.json", references, false);
        return references;
    }

    private static void readReferences(String path, Map<Item, BigDecimal> references, boolean explicit) {
        try (var stream = Prices.class.getResourceAsStream(path);
             var reader = new InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> {
                String key = entry.getKey();
                BigDecimal raw = entry.getValue().getAsBigDecimal();
                if (key.startsWith("#")) {
                    var id = Identifier.parse(key.substring(1));
                    addTaggedReferences(id, raw, references);
                    if (id.getNamespace().equals("forge")) {
                        addTaggedReferences(Identifier.fromNamespaceAndPath("c", id.getPath()), raw, references);
                    }
                } else {
                    Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(key));
                    if (item != null && item != Items.AIR) {
                        if (explicit) references.put(item, raw);
                        else references.putIfAbsent(item, raw);
                    }
                }
            });
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Unable to load bundled EMC table " + path, exception);
        }
    }

    private static void addTaggedReferences(Identifier id, BigDecimal price, Map<Item, BigDecimal> references) {
        var tag = TagKey.create(Registries.ITEM, id);
        BuiltInRegistries.ITEM.get(tag)
                .ifPresent(items -> items.forEach(item -> references.putIfAbsent(item.value(), price)));
    }

    static void load(MinecraftServer server) {
        RecipeManager manager = server.getRecipeManager();
        ResourceManager resources = server.getResourceManager();
        var references = seedReferences();
        var live = ProjectEPrices.read();
        live.forEach((item, emc) -> {
            var raw = BigDecimal.valueOf(emc);
            try {
                if (quantize(raw) > 0) references.putIfAbsent(item, raw);
            } catch (ArithmeticException exception) {
                LogUtils.getLogger().warn("ProjectE EMC outside the TMU balance range for {}", BuiltInRegistries.ITEM.getKey(item));
            }
        });
        vanillaReferences().forEach(references::putIfAbsent);
        for (var resource : resources.getResourceStack(Tmu.id("prices.json"))) {
            try (var reader = resource.openAsReader()) {
                applyOverrides(JsonParser.parseReader(reader).getAsJsonObject(), references);
            } catch (java.io.IOException | IllegalStateException | JsonParseException exception) {
                LogUtils.getLogger().warn("Ignoring invalid TMU price file from {}", resource.sourcePackId(), exception);
            }
        }
        references.put(Tmu.FRAGMENTITE.get(), BigDecimal.valueOf(50));

        var fixed = new HashMap<Identifier, Long>();
        references.forEach((item, raw) -> {
            try {
                fixed.put(BuiltInRegistries.ITEM.getKey(item), quantize(raw));
            } catch (ArithmeticException exception) {
                LogUtils.getLogger().warn("Reference price outside the TMU balance range for {}", BuiltInRegistries.ITEM.getKey(item));
            }
        });
        referencePrices = Map.copyOf(fixed);

        var supported = new ArrayList<RecipePricing.Recipe<Identifier>>();
        var skipped = new ArrayList<String>();
        for (var holder : manager.getRecipes().stream().sorted(Comparator.comparing(holder -> holder.id().identifier())).toList()) {
            String id = holder.id().identifier().toString();
            try {
                supported.add(readRecipe(id, holder.value()));
            } catch (IllegalArgumentException exception) {
                skipped.add(id + "\t\t" + exception.getMessage());
            } catch (RuntimeException exception) {
                skipped.add(id + "\t\tfailed_to_inspect");
                LogUtils.getLogger().warn("Could not inspect TMU recipe {}", id, exception);
            }
        }
        recipes = List.copyOf(supported);
        unsupportedRecipes = List.copyOf(skipped);
        applyAdministrativePrices(TmuPriceData.get(server));
    }

    static void applyAdministrativePrices(TmuPriceData data) {
        var effective = new HashMap<>(referencePrices);
        data.applyTo(effective);
        var result = RecipePricing.solve(effective, recipes);
        effective.putAll(result.inferred());
        effective.values().removeIf(price -> price <= 0);

        var forUnlock = new HashMap<Identifier, Long>();
        effective.forEach((id, units) -> {
            if (commercialItem(BuiltInRegistries.ITEM.getValue(id))) forUnlock.put(id, units);
        });
        prices = Map.copyOf(effective);
        unlockPrices = Map.copyOf(forUnlock);
        revision++;
        writeRecipeAudit(result, data);
    }

    private static void writeRecipeAudit(RecipePricing.Result<Identifier> result, TmuPriceData data) {
        long foreign = result.inferred().keySet().stream()
                .filter(id -> !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(Tmu.ID)).count();
        var rows = new ArrayList<String>();
        rows.add("recipe\toutput\tstatus\tprice_tmu");
        unsupportedRecipes.forEach(row -> rows.add(row + "\t"));
        var overrides = new HashMap<Identifier, Long>();
        data.applyTo(overrides);
        for (var recipe : recipes) {
            var output = recipe.output();
            String status;
            if (overrides.containsKey(output) || referencePrices.containsKey(output)) status = "fixed_price";
            else if (result.unsafe().contains(output)) status = "unsafe_cycle_or_trade";
            else if (result.inferred().containsKey(output)) status = "output_priced";
            else status = "no_safe_price";
            long units = price(output);
            String quoted = units > 0 ? BigDecimal.valueOf(units).divide(BigDecimal.valueOf(16)).toPlainString() : "";
            rows.add(recipe.id() + "\t" + output + "\t" + status + "\t" + quoted);
        }
        BuiltInRegistries.ITEM.keySet().stream().sorted()
                .filter(id -> price(id) == 0 && commercialItem(BuiltInRegistries.ITEM.getValue(id)))
                .forEach(id -> rows.add("\t" + id + "\tno_item_price\t"));
        LogUtils.getLogger().info("TMU prices loaded: {} items; {} recipes analyzed ({} supported, {} skipped), {} items inferred ({} from other mods), {} unsafe inference(s)",
                prices.size(), recipes.size() + unsupportedRecipes.size(), recipes.size(), unsupportedRecipes.size(),
                result.inferred().size(), foreign, result.unsafe().size());
        try {
            Files.write(Path.of("tmu-recipe-prices.tsv"), rows, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LogUtils.getLogger().warn("Unable to write the TMU recipe price audit", exception);
        }
    }

    static void applyOverrides(JsonObject overrides, Map<Item, BigDecimal> references) {
        overrides.entrySet().forEach(entry -> {
            Identifier id = Identifier.tryParse(entry.getKey());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
            if (item == null || item == Items.AIR || item == Tmu.FRAGMENTITE.get()) return;
            try {
                var json = entry.getValue().getAsJsonPrimitive();
                if (!json.isNumber()) throw new IllegalArgumentException("Expected a number");
                BigDecimal raw = json.getAsBigDecimal();
                if (raw.signum() < 0 || (raw.signum() > 0 && quantize(raw) == 0)) {
                    throw new IllegalArgumentException("Price is negative or cannot be represented exactly");
                }
                references.put(item, raw);
            } catch (IllegalArgumentException | ArithmeticException | IllegalStateException exception) {
                LogUtils.getLogger().warn("Ignoring invalid TMU price for {}", id, exception);
            }
        });
    }

    static RecipePricing.Recipe<Identifier> readRecipe(String id, Recipe<?> recipe) {
        RecipeCostProvider.Cost cost;
        if (recipe instanceof RecipeCostProvider provider) {
            cost = provider.tmuRecipeCost().orElseThrow(() -> new IllegalArgumentException("custom_recipe_without_fixed_cost"));
        } else {
            Class<?> type = recipe.getClass();
            if (type != ShapedRecipe.class && type != ShapelessRecipe.class && type != SmeltingRecipe.class
                    && type != BlastingRecipe.class && type != SmokingRecipe.class && type != CampfireCookingRecipe.class
                    && type != StonecutterRecipe.class) throw new IllegalArgumentException("unsupported_recipe_type");
            var placement = recipe.placementInfo();
            if (placement.isImpossibleToPlace()) throw new IllegalArgumentException("unknown_inputs");
            var groups = new ArrayList<List<ItemStack>>();
            for (var ingredient : placement.ingredients()) {
                if (!ingredient.isSimple()) throw new IllegalArgumentException("stateful_ingredient");
                groups.add(ingredient.items().map(ItemStack::new).filter(ingredient::test).toList());
            }
            cost = new RecipeCostProvider.Cost(groups, recipeOutput(recipe));
        }
        return normalizedRecipe(id, cost);
    }

    static RecipePricing.Recipe<Identifier> normalizedRecipe(String id, RecipeCostProvider.Cost cost) {
        var output = cost.result();
        if (output.isEmpty() || !validIngredient(output) || !commercialItem(output.getItem())) {
            throw new IllegalArgumentException("unsupported_result");
        }
        if (cost.inputs().isEmpty()) throw new IllegalArgumentException("unknown_inputs");

        var groups = new ArrayList<List<RecipePricing.Option<Identifier>>>();
        for (var group : cost.inputs()) {
            var options = new ArrayList<RecipePricing.Option<Identifier>>();
            for (var stack : group) {
                if (!stack.getCraftingRemainder().isEmpty()) throw new IllegalArgumentException("returned_or_reusable_input");
                if (validIngredient(stack)) {
                    options.add(new RecipePricing.Option<>(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount()));
                }
            }
            if (options.isEmpty()) throw new IllegalArgumentException("unsupported_ingredient");
            groups.add(List.copyOf(options));
        }
        return new RecipePricing.Recipe<>(id, List.copyOf(groups), BuiltInRegistries.ITEM.getKey(output.getItem()), output.getCount());
    }

    private static boolean validIngredient(ItemStack stack) {
        return supportedStack(stack) && !stack.isDamaged() && !generated(stack) && !restrictedItem(stack.getItem())
                && BuiltInRegistries.ITEM.getKey(stack.getItem()) != null;
    }

    private static ItemStack recipeOutput(Recipe<?> recipe) {
        var displays = recipe.display();
        if (displays.size() != 1) return ItemStack.EMPTY;
        return switch (displays.getFirst().result()) {
            case SlotDisplay.ItemStackSlotDisplay stack -> stack.stack().copy();
            case SlotDisplay.ItemSlotDisplay item -> new ItemStack(item.item());
            default -> ItemStack.EMPTY;
        };
    }

    // Sixteenths preserve the exact 3/4 return on prices quantized to quarters.
    static long quantize(BigDecimal raw) {
        if (raw.signum() <= 0) return 0;
        BigDecimal price = raw.compareTo(BigDecimal.TEN) < 0
                ? raw
                : raw.divide(BigDecimal.valueOf(5), 0, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(5));
        BigDecimal quarters = price.multiply(BigDecimal.valueOf(4)).stripTrailingZeros();
        // Preserve the existing quarter-TMU reference and datapack values.
        return quarters.scale() > 0 ? 0 : quarters.multiply(BigDecimal.valueOf(4)).longValueExact();
    }

    public static long wholeTmu(long units) {
        return units / UNITS_PER_TMU + (units % UNITS_PER_TMU + UNITS_PER_TMU / 2) / UNITS_PER_TMU;
    }

    public static String formatWhole(long amount, Locale locale) {
        return java.text.NumberFormat.getIntegerInstance(locale).format(amount);
    }

    static String format(long units, Locale locale) {
        var format = java.text.NumberFormat.getNumberInstance(locale);
        format.setMaximumFractionDigits(4);
        return format.format(BigDecimal.valueOf(units).divide(BigDecimal.valueOf(UNITS_PER_TMU)));
    }
}
