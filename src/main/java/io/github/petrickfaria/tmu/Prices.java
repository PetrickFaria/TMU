package io.github.petrickfaria.tmu;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.HashMap;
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
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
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
    private static Map<ResourceLocation, Long> defaultPrices = Map.of();
    private static Map<ResourceLocation, Long> prices = Map.of();
    private static Map<ResourceLocation, Long> unlockPrices = Map.of();
    private static int revision;

    private Prices() {}

    static void reset() {
        defaultPrices = Map.of();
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

        var derived = new HashMap<>(references);
        var recipes = manager.getRecipes().stream().filter(Prices::supportedRecipe)
                .sorted(java.util.Comparator.comparing(Recipe::getId)).toList();
        // Price only chains traceable to fixed references. Each pass reads the previous snapshot.
        for (int depth = 0; depth < 8; depth++) {
            var next = new HashMap<>(derived);
            for (var recipe : recipes) {
                ItemStack output = recipe.getResultItem();
                if (!supportedStack(output) || output.isDamaged() || generated(output) || references.containsKey(output.getItem())) continue;
                BigDecimal cost = recipeCost(recipe, derived);
                if (cost.signum() > 0) next.merge(output.getItem(), cost, BigDecimal::min);
            }
            if (next.equals(derived)) break;
            derived = next;
        }

        var resolved = new HashMap<ResourceLocation, Long>();
        derived.forEach((item, raw) -> {
            long units = quantize(raw);
            if (units <= 0) return;
            var id = ForgeRegistries.ITEMS.getKey(item);
            resolved.put(id, units);
        });
        defaultPrices = Map.copyOf(resolved);
        applyAdministrativePrices(TmuPriceData.get(server));
        LogUtils.getLogger().info("TMU prices loaded: {} items ({} fixed references, {} live ProjectE values)",
                prices.size(), references.size(), live.size());
    }

    static void applyAdministrativePrices(TmuPriceData data) {
        var resolved = new HashMap<>(defaultPrices);
        data.applyTo(resolved);
        var forUnlock = new HashMap<ResourceLocation, Long>();
        resolved.forEach((id, units) -> {
            if (commercialItem(ForgeRegistries.ITEMS.getValue(id))) forUnlock.put(id, units);
        });
        prices = Map.copyOf(resolved);
        unlockPrices = Map.copyOf(forUnlock);
        revision++;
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

    private static boolean supportedRecipe(Recipe<?> recipe) {
        return recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe
                || recipe instanceof AbstractCookingRecipe || recipe instanceof StonecutterRecipe;
    }

    private static BigDecimal recipeCost(Recipe<?> recipe, Map<Item, BigDecimal> known) {
        BigDecimal total = BigDecimal.ZERO;
        for (var ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) continue;
            BigDecimal cheapest = null;
            var possibilities = ingredient.getItems();
            if (possibilities.length == 0) return BigDecimal.ZERO;
            for (var option : possibilities) {
                BigDecimal raw = known.get(option.getItem());
                if (raw == null || raw.signum() <= 0 || !supportedStack(option) || option.isDamaged()
                        || generated(option) || option.hasCraftingRemainingItem()) return BigDecimal.ZERO;
                cheapest = cheapest == null ? raw : cheapest.min(raw);
            }
            total = total.add(cheapest);
        }
        return total.divide(BigDecimal.valueOf(recipe.getResultItem().getCount()), MathContext.DECIMAL128);
    }

    // Sixteenths preserve the exact 3/4 return on prices quantized to quarters.
    static long quantize(BigDecimal raw) {
        if (raw.signum() <= 0) return 0;
        BigDecimal price = raw.compareTo(BigDecimal.TEN) < 0
                ? raw
                : raw.divide(BigDecimal.valueOf(5), 0, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(5));
        BigDecimal quarters = price.multiply(BigDecimal.valueOf(4)).stripTrailingZeros();
        // Exclude fractional recipes that cannot be priced and redeemed exactly.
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
