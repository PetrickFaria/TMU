package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Packets;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class Catalog {
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");

    private Catalog() {}

    private record NamedEntry(Packets.Entry entry, String name, int discoveryOrder) {}

    public static List<Packets.Entry> view(List<Packets.Entry> entries, String search,
                                           int sort, boolean ascending, Locale locale,
                                           Function<Packets.Entry, String> name) {
        String needle = normalized(search, locale);
        var matching = new ArrayList<NamedEntry>();
        for (var entry : entries) {
            String label = name.apply(entry);
            if (needle.isEmpty() || normalized(label, locale).contains(needle)) {
                matching.add(new NamedEntry(entry, label, matching.size()));
            }
        }
        Comparator<NamedEntry> order;
        if (sort == 0) {
            var collator = Collator.getInstance(locale);
            collator.setStrength(Collator.PRIMARY);
            order = Comparator.comparing(NamedEntry::name, collator);
        } else if (sort == 1) {
            order = Comparator.comparingLong(item -> item.entry().cost());
        } else {
            order = Comparator.comparingInt(NamedEntry::discoveryOrder);
        }
        matching.sort(Comparator.comparing((NamedEntry item) -> !item.entry().favorite())
                .thenComparing(ascending ? order : order.reversed()));
        return matching.stream().map(NamedEntry::entry).toList();
    }

    private static String normalized(String input, Locale locale) {
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return ACCENTS.matcher(decomposed).replaceAll("").toLowerCase(locale).strip();
    }
}
