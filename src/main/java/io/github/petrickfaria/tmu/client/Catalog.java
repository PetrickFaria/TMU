package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Packets;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class Catalog {
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");

    private Catalog() {}

    private record NamedEntry(Packets.Entry entry, String name) {}

    public static List<Packets.Entry> view(List<Packets.Entry> entries, String search,
                                           int sort, boolean ascending, Locale locale,
                                           Function<Packets.Entry, String> name) {
        String needle = normalized(search, locale);
        var matching = new ArrayList<NamedEntry>();
        for (var entry : entries) {
            String label = name.apply(entry);
            if (needle.isEmpty() || normalized(label, locale).contains(needle)) {
                matching.add(new NamedEntry(entry, label));
            }
        }
        if (sort == 0) {
            var collator = Collator.getInstance(locale);
            collator.setStrength(Collator.PRIMARY);
            Comparator<NamedEntry> order = Comparator.comparing(NamedEntry::name, collator);
            matching.sort(ascending ? order : order.reversed());
        } else if (sort == 1) {
            Comparator<NamedEntry> order = Comparator.comparingLong(item -> item.entry().cost());
            matching.sort(ascending ? order : order.reversed());
        } else if (!ascending) {
            Collections.reverse(matching);
        }
        return matching.stream().map(NamedEntry::entry).toList();
    }

    private static String normalized(String input, Locale locale) {
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return ACCENTS.matcher(decomposed).replaceAll("").toLowerCase(locale).strip();
    }
}
