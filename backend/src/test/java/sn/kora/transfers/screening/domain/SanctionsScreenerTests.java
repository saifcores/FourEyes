package sn.kora.transfers.screening.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SanctionsScreenerTests {

  private static final List<String> LIST = List.of(
      "Karim Noirval", "Aminata Vexou", "Lamine Zorobabel", "Société Ombre Sahel SARL");

  private final SanctionsScreener screener = new SanctionsScreener(0.92);

  @ParameterizedTest
  @ValueSource(strings = {
      "Karim Noirval", "KARIM NOIRVAL", "Noirval Karim", "Karim Noirvale", "Kärim Noir-val",
      "Societe Ombre Sahel S.A.R.L.", "Lamine Zoro'babel"})
  void variantsOfAListedNameRaiseAnAlert(String name) {
    assertThat(screener.screen(name, LIST)).isPresent();
  }

  @ParameterizedTest
  @ValueSource(strings = {"Moustapha Fall", "Aminata Diallo", "Karim Ndiaye", "Awa Ndiaye"})
  void unrelatedNamesPass(String name) {
    assertThat(screener.screen(name, LIST)).isEmpty();
  }
}
