package io.github.petrickfaria.tmu.client;

import java.text.Collator;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import io.github.petrickfaria.tmu.Packets;

public final class Catalog {
    private Catalog() {}

    public static List<Packets.Entry> view(List<Packets.Entry> entries, String search,
                                           int sort, boolean ascending, Locale locale,
                                           Function<Packets.Entry, String> name) {
        var needle = normalized(search, locale);
        var matching = entries.stream().filter(entry -> normalized(name.apply(entry), locale).contains(needle));
        if (sort == 0) {
            var collator = Collator.getInstance(locale);
            collator.setStrength(Collator.PRIMARY);
            matching = matching.sorted(Comparator.comparing(name, collator).thenComparing(Packets.Entry::id));
        } else if (sort == 1) {
            matching = matching.sorted(Comparator.comparingLong(Packets.Entry::cost).thenComparing(Packets.Entry::id));
        }
        var result = new java.util.ArrayList<>(matching.toList());
        if (!ascending) java.util.Collections.reverse(result);
        return List.copyOf(result);
    }

    private static String normalized(String input, Locale locale) {
        return Normalizer.normalize(input, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(locale).strip();
    }
}
