package sn.kora.transfers.screening.domain;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Filtrage par similarité de noms. Les noms sont normalisés (accents, casse, ponctuation, ordre des mots)
 * puis comparés avec la distance de Jaro-Winkler.
 */
public final class SanctionsScreener {

  public record Match(String listedName, double similarity) {
  }

  private final double threshold;

  public SanctionsScreener(double threshold) {
    this.threshold = threshold;
  }

  public Optional<Match> screen(String name, Collection<String> listedNames) {
    var candidate = normalize(name);
    return listedNames.stream()
        .map(listed -> new Match(listed, jaroWinkler(candidate, normalize(listed))))
        .filter(match -> match.similarity() >= threshold)
        .max(Comparator.comparingDouble(Match::similarity));
  }

  static String normalize(String name) {
    var withoutAccents = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    var words = withoutAccents.toUpperCase(Locale.ROOT)
        .replaceAll("[.'’]", "")
        .replaceAll("[^A-Z ]", " ")
        .trim()
        .split("\\s+");
    return Arrays.stream(words).filter(word -> !word.isBlank()).sorted().collect(Collectors.joining(" "));
  }

  static double jaroWinkler(String left, String right) {
    if (left.equals(right)) {
      return 1.0;
    }
    if (left.isEmpty() || right.isEmpty()) {
      return 0.0;
    }
    var window = Math.max(0, Math.max(left.length(), right.length()) / 2 - 1);
    var leftMatched = new boolean[left.length()];
    var rightMatched = new boolean[right.length()];
    var matches = 0;
    for (var i = 0; i < left.length(); i++) {
      var from = Math.max(0, i - window);
      var to = Math.min(right.length() - 1, i + window);
      for (var j = from; j <= to; j++) {
        if (!rightMatched[j] && left.charAt(i) == right.charAt(j)) {
          leftMatched[i] = true;
          rightMatched[j] = true;
          matches++;
          break;
        }
      }
    }
    if (matches == 0) {
      return 0.0;
    }
    var transpositions = 0;
    var k = 0;
    for (var i = 0; i < left.length(); i++) {
      if (leftMatched[i]) {
        while (!rightMatched[k]) {
          k++;
        }
        if (left.charAt(i) != right.charAt(k)) {
          transpositions++;
        }
        k++;
      }
    }
    var m = (double) matches;
    var jaro = (m / left.length() + m / right.length() + (m - transpositions / 2.0) / m) / 3.0;
    var prefix = 0;
    while (prefix < Math.min(4, Math.min(left.length(), right.length())) && left.charAt(prefix) == right.charAt(prefix)) {
      prefix++;
    }
    return jaro + prefix * 0.1 * (1 - jaro);
  }
}
