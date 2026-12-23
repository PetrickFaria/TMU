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
import net.minecraft.core.Registry;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DebugStickItem;
import net.minecraft.world.item.GameMasterBlockItem;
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
import net.minecraftforge.registries.ForgeRegistries;

public final class Prices {
    public static final int UNITS_PER_TMU = 16;
    static final long MAX_ADMIN_TMU = Long.MAX_VALUE / UNITS_PER_TMU;
    public static final String GENERATED = "tmu_generated";
    private static Map<ResourceLocation, Long> referencePrices = Map.of();
    private static List<RecipePricing.Recipe<ResourceLocation>> recipes = List.of();
    private static List<String> unsupportedRecipes = List.of();
    private static Map<ResourceLocation, Long> prices = Map.of();
    private static Map<ResourceLocation, Long> unlockPrices = Map.of();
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
    static long price(ResourceLocation id) { return prices.getOrDefault(id, 0L); }
    public static boolean generated(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(GENERATED);
    }
    static Map<ResourceLocation, Long> table() { return prices; }
    static Map<ResourceLocation, Long> unlockPrices() { return unlockPrices; }
    static long unlockPrice(ResourceLocation id) { return id == null ? 0 : unlockPrices.getOrDefault(id, 0L); }

    static boolean commercialItem(Item item) {
        return item != null && !restrictedItem(item) && supportedStack(new ItemStack(item));
    }

    static boolean restrictedItem(Item item) {
        return item instanceof GameMasterBlockItem || item instanceof DebugStickItem
                || item == Items.BARRIER || item == Items.LIGHT || item == Items.STRUCTURE_VOID
                || item == Items.KNOWLEDGE_BOOK || item == Items.COMMAND_BLOCK_MINECART;
    }

    static long redemption(ItemStack stack) {
        return redemption(stack, price(ForgeRegistries.ITEMS.getKey(stack.getItem())));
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

    static boolean supportedStack(ItemStack stack) {
        if (stack.isEmpty() || stack.is(Items.FILLED_MAP) || stack.getItem().getCraftingRemainingItem() == Items.BUCKET) return false;
        var tag = stack.getTag();
        if (tag != null) {
            int known = generated(stack) && tag.contains(GENERATED, Tag.TAG_BYTE) && tag.getByte(GENERATED) == 1 ? 1 : 0;
            if (stack.isDamageableItem() && tag.contains("Damage", Tag.TAG_INT)
                    && tag.getInt("Damage") >= 0 && tag.getInt("Damage") < stack.getMaxDamage()) known++;
            if (tag.size() != known) return false;
        }
        // Serialized Forge capabilities may contain inventory, energy or fluid data outside vanilla tag.
        return stack.serializeNBT().getCompound("ForgeCaps").isEmpty();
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
                    TagKey<Item> tag = TagKey.create(Registry.ITEM_REGISTRY, new ResourceLocation(key.substring(1)));
                    ForgeRegistries.ITEMS.tags().getTag(tag).forEach(item -> references.putIfAbsent(item, raw));
                } else {
                    Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(key));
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
                LogUtils.getLogger().warn("ProjectE EMC outside the TMU balance range for {}", ForgeRegistries.ITEMS.getKey(item));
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

        var fixed = new HashMap<ResourceLocation, Long>();
        references.forEach((item, raw) -> {
            try {
                fixed.put(ForgeRegistries.ITEMS.getKey(item), quantize(raw));
            } catch (ArithmeticException exception) {
                LogUtils.getLogger().warn("Reference price outside the TMU balance range for {}", ForgeRegistries.ITEMS.getKey(item));
            }
        });
        referencePrices = Map.copyOf(fixed);

        var supported = new ArrayList<RecipePricing.Recipe<ResourceLocation>>();
        var skipped = new ArrayList<String>();
        for (var holder : manager.getRecipes().stream().sorted(Comparator.comparing(holder -> holder.getId())).toList()) {
            String id = holder.getId().toString();
            try {
                supported.add(readRecipe(id, holder));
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

        var forUnlock = new HashMap<ResourceLocation, Long>();
        effective.forEach((id, units) -> {
            if (commercialItem(ForgeRegistries.ITEMS.getValue(id))) forUnlock.put(id, units);
        });
        prices = Map.copyOf(effective);
        unlockPrices = Map.copyOf(forUnlock);
        revision++;
        writeRecipeAudit(result, data);
    }

    private static void writeRecipeAudit(RecipePricing.Result<ResourceLocation> result, TmuPriceData data) {
        long foreign = result.inferred().keySet().stream()
                .filter(id -> !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(Tmu.ID)).count();
        var rows = new ArrayList<String>();
        rows.add("recipe\toutput\tstatus\tprice_tmu");
        unsupportedRecipes.forEach(row -> rows.add(row + "\t"));
        var overrides = new HashMap<ResourceLocation, Long>();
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
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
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

    static RecipePricing.Recipe<ResourceLocation> readRecipe(String id, Recipe<?> recipe) {
        RecipeCostProvider.Cost cost;
        if (recipe instanceof RecipeCostProvider provider) {
            cost = provider.tmuRecipeCost().orElseThrow(() -> new IllegalArgumentException("custom_recipe_without_fixed_cost"));
        } else {
            Class<?> type = recipe.getClass();
            if (type != ShapedRecipe.class && type != ShapelessRecipe.class && type != SmeltingRecipe.class
                    && type != BlastingRecipe.class && type != SmokingRecipe.class && type != CampfireCookingRecipe.class
                    && type != StonecutterRecipe.class) throw new IllegalArgumentException("unsupported_recipe_type");
            var groups = new ArrayList<List<ItemStack>>();
            for (var ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) continue;
                if (!ingredient.isSimple()) throw new IllegalArgumentException("stateful_ingredient");
                // Standard recipes consume one item per occupied slot, even when a display stack contains more.
                groups.add(java.util.Arrays.stream(ingredient.getItems())
                        .map(stack -> new ItemStack(stack.getItem())).filter(ingredient::test).toList());
            }
            cost = new RecipeCostProvider.Cost(groups, recipe.getResultItem());
        }
        return normalizedRecipe(id, cost);
    }

    static RecipePricing.Recipe<ResourceLocation> normalizedRecipe(String id, RecipeCostProvider.Cost cost) {
        var output = cost.result();
        if (output.isEmpty() || !validIngredient(output) || !commercialItem(output.getItem())) {
            throw new IllegalArgumentException("unsupported_result");
        }
        if (cost.inputs().isEmpty()) throw new IllegalArgumentException("unknown_inputs");

        var groups = new ArrayList<List<RecipePricing.Option<ResourceLocation>>>();
        for (var group : cost.inputs()) {
            var options = new ArrayList<RecipePricing.Option<ResourceLocation>>();
            for (var stack : group) {
                if (stack.hasCraftingRemainingItem()) throw new IllegalArgumentException("returned_or_reusable_input");
                if (validIngredient(stack)) {
                    options.add(new RecipePricing.Option<>(ForgeRegistries.ITEMS.getKey(stack.getItem()), stack.getCount()));
                }
            }
            if (options.isEmpty()) throw new IllegalArgumentException("unsupported_ingredient");
            groups.add(List.copyOf(options));
        }
        return new RecipePricing.Recipe<>(id, List.copyOf(groups), ForgeRegistries.ITEMS.getKey(output.getItem()), output.getCount());
    }

    private static boolean validIngredient(ItemStack stack) {
        return supportedStack(stack) && !stack.isDamaged() && !generated(stack) && !restrictedItem(stack.getItem())
                && ForgeRegistries.ITEMS.getKey(stack.getItem()) != null;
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
