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
                matching.add(new NamedEntry(entry, label, entry.locked() ? -1 : matching.size()));
            }
        }
        var collator = Collator.getInstance(locale);
        collator.setStrength(Collator.PRIMARY);
        Comparator<NamedEntry> byName = Comparator.comparing(NamedEntry::name, collator);
        Comparator<NamedEntry> byNameAndId = byName.thenComparing(item -> item.entry().id());
        Comparator<NamedEntry> groups = Comparator.comparing(item -> item.entry().locked() || !item.entry().favorite());
        if (sort == 2) {
            Comparator<NamedEntry> discovery = Comparator.comparingInt(NamedEntry::discoveryOrder);
            Comparator<NamedEntry> chronological = ascending ? discovery.reversed() : discovery;
            matching.sort(groups.thenComparing(item -> item.entry().locked()).thenComparing((left, right) ->
                    left.entry().locked() ? byNameAndId.compare(left, right) : chronological.compare(left, right)));
        } else {
            Comparator<NamedEntry> order = sort == 0 ? byName : Comparator.comparingLong(item -> item.entry().cost());
            matching.sort(groups.thenComparing(ascending ? order : order.reversed()));
        }
        return matching.stream().map(NamedEntry::entry).toList();
    }

    private static String normalized(String input, Locale locale) {
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return ACCENTS.matcher(decomposed).replaceAll("").toLowerCase(locale).strip();
    }
}
