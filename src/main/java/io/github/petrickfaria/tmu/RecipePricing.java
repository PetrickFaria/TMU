package io.github.petrickfaria.tmu;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

final class RecipePricing {
    private RecipePricing() {}

    record Option<T>(T item, int count) {}

    record Recipe<T>(String id, List<List<Option<T>>> inputs, T output, int count) {}

    record Result<T>(Map<T, Long> inferred, Set<T> unsafe) {}

    // Recipes and calculations are in ledger units. Fixed prices already reflect the prices players pay.
    static <T> Result<T> solve(Map<T, Long> fixed, List<Recipe<T>> recipes) {
        var outputs = new HashSet<T>();
        for (var recipe : recipes) if (!fixed.containsKey(recipe.output())) outputs.add(recipe.output());
        var unsafe = new HashSet<T>();
        var anchors = new HashMap<T, BigDecimal>();
        fixed.forEach((item, price) -> { if (price > 0) anchors.put(item, BigDecimal.valueOf(price)); });

        while (true) {
            Map<T, BigDecimal> raw = new HashMap<>(anchors);
            var active = recipes.stream()
                    .filter(recipe -> !fixed.containsKey(recipe.output()) && !unsafe.contains(recipe.output())).toList();
            // An acyclic proof uses at most one level per distinct output. Continue for another
            // span to catch every improving member of a cycle, including alternating conversions.
            int acyclicDepth = Math.min(active.size(), outputs.size());
            var improvingCycle = new HashSet<T>();
            for (long depth = 0; depth <= 2L * acyclicDepth; depth++) {
                var next = rawPass(raw, active);
                if (next.equals(raw)) break;
                if (depth >= acyclicDepth) {
                    for (var entry : next.entrySet()) {
                        if (!entry.getValue().equals(raw.get(entry.getKey()))) improvingCycle.add(entry.getKey());
                    }
                }
                raw = next;
            }
            if (!improvingCycle.isEmpty()) {
                unsafe.addAll(improvingCycle);
                continue;
            }

            var known = new HashMap<>(fixed);
            raw.forEach((item, cost) -> {
                if (!fixed.containsKey(item)) {
                    long rounded = round(cost);
                    if (rounded > 0) known.put(item, rounded);
                }
            });

            var roundUnsafe = enforceTradePrices(known, fixed, recipes, outputs.size());
            if (!roundUnsafe.isEmpty()) {
                unsafe.addAll(roundUnsafe);
                continue;
            }

            // A rejected output may have been the only starting point for a surviving cycle.
            // Keep only quotes reachable from positive fixed prices through the surviving recipes.
            var reachable = new HashSet<T>(anchors.keySet());
            boolean changed;
            do {
                changed = false;
                for (var recipe : active) {
                    if (known.getOrDefault(recipe.output(), 0L) <= 0 || reachable.contains(recipe.output())) continue;
                    if (recipe.inputs().stream().allMatch(group -> group.stream()
                            .anyMatch(option -> reachable.contains(option.item())))) {
                        changed |= reachable.add(recipe.output());
                    }
                }
            } while (changed);
            known.keySet().retainAll(reachable);
            known.keySet().removeAll(fixed.keySet());
            return new Result<>(Map.copyOf(known), Set.copyOf(unsafe));
        }
    }

    private static <T> Map<T, BigDecimal> rawPass(Map<T, BigDecimal> previous, List<Recipe<T>> recipes) {
        var next = new HashMap<>(previous);
        for (var recipe : recipes) {
            var cost = cost(recipe, previous::get, null);
            if (cost != null) next.merge(recipe.output(),
                    cost.divide(BigDecimal.valueOf(recipe.count()), MathContext.DECIMAL128), BigDecimal::min);
        }
        return next;
    }

    private static <T> Set<T> enforceTradePrices(Map<T, Long> known, Map<T, Long> fixed,
                                                  List<Recipe<T>> recipes, int limit) {
        for (int depth = 0; depth <= limit; depth++) {
            var lower = new HashMap<T, Long>();
            var unsafe = new HashSet<T>();
            for (var recipe : recipes) {
                long price = known.getOrDefault(recipe.output(), 0L);
                if (price <= 0) continue;
                boolean fixedOutput = fixed.containsKey(recipe.output());
                var chosenDerived = fixedOutput ? new HashSet<T>() : null;
                BigDecimal available = cost(recipe, item -> BigDecimal.valueOf(known.getOrDefault(item, 0L)),
                        fixedOutput ? item -> { if (!fixed.containsKey(item)) chosenDerived.add(item); } : null);
                if (available == null || available.compareTo(BigDecimal.valueOf(price).multiply(BigDecimal.valueOf(recipe.count()))) >= 0) {
                    continue;
                }
                if (fixedOutput) {
                    // Keep the explicit price, but do not enable a new way to produce it for a profit.
                    unsafe.addAll(chosenDerived);
                } else {
                    lower.merge(recipe.output(), affordable(available, recipe.count()), Math::min);
                }
            }
            if (!unsafe.isEmpty()) return unsafe;
            if (lower.isEmpty()) return Set.of();
            if (depth == limit) return lower.keySet();
            lower.forEach((item, price) -> {
                if (price == 0) known.remove(item);
                else known.put(item, price);
            });
        }
        throw new IllegalStateException("Unreachable recipe pricing state");
    }

    private static <T> BigDecimal cost(Recipe<T> recipe, Function<T, BigDecimal> price,
                                       java.util.function.Consumer<T> selected) {
        BigDecimal total = BigDecimal.ZERO;
        for (var options : recipe.inputs()) {
            BigDecimal cheapest = null;
            T chosen = null;
            for (var option : options) {
                var unit = price.apply(option.item());
                if (unit == null || unit.signum() <= 0) continue;
                var cost = unit.multiply(BigDecimal.valueOf(option.count()));
                if (cheapest == null || cost.compareTo(cheapest) < 0) {
                    cheapest = cost;
                    chosen = option.item();
                }
            }
            if (cheapest == null) return null;
            if (selected != null) selected.accept(chosen);
            total = total.add(cheapest);
        }
        return total;
    }

    private static long round(BigDecimal units) {
        var tmu = units.divide(BigDecimal.valueOf(Prices.UNITS_PER_TMU));
        var rounded = tmu.compareTo(BigDecimal.TEN) < 0
                ? tmu.setScale(0, RoundingMode.HALF_UP).max(BigDecimal.ONE)
                : tmu.divide(BigDecimal.valueOf(5), 0, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(5));
        return rounded.compareTo(BigDecimal.valueOf(Prices.MAX_ADMIN_TMU)) <= 0
                ? rounded.longValueExact() * Prices.UNITS_PER_TMU : 0;
    }

    private static long affordable(BigDecimal available, int output) {
        var divisor = BigInteger.valueOf(output).multiply(BigInteger.valueOf(Prices.UNITS_PER_TMU));
        long whole = available.toBigIntegerExact().divide(divisor).longValueExact();
        if (whole >= 10) whole -= whole % 5;
        return whole * Prices.UNITS_PER_TMU;
    }
}
