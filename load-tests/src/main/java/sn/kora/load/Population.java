package sn.kora.load;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Clients fictifs du test : comptes par profil et bénéficiaires connus (enregistrés il y a 30 jours).
 * Deux makers se partagent les comptes, pour que les validateurs voient des initiateurs différents.
 */
record Population(List<Maker> makers) {

  static final List<String> MAKERS = List.of("aissatou", "kofi");

  record Beneficiary(String id, String name, String channel) {
  }

  record Maker(
      String username,
      List<String> richAccounts,
      List<String> kycOneAccounts,
      List<String> poorAccounts,
      List<Beneficiary> knownBeneficiaries,
      List<Beneficiary> sanctionedLookalikes) {
  }

  private static final String[][] KNOWN = {
      {"Moustapha Fall", "SN-BICI-%03d211", "INTERBANK"},
      {"Awa Ndiaye", "+22177%07d", "MOBILE_MONEY"},
      {"Cheikh Sow", "SN-SGBS-%03d876", "INTERBANK"},
      {"Mariama Ba", "+22178%07d", "MOBILE_MONEY"},
      {"Ousmane Diouf", "SN-KORA-%06d", "INTERNAL"},
      {"Fatoumata Camara", "SN-CBAO-%03d554", "INTERBANK"},
      {"Abdoulaye Sy", "+22176%07d", "MOBILE_MONEY"},
      {"Société Baobab SA", "SN-ECOB-%03d120", "INTERBANK"},
  };

  static Population create(KoraApi api) throws IOException, InterruptedException {
    var makers = new ArrayList<Maker>();
    var sequence = 0;
    for (var username : MAKERS) {
      var rich = api.openAccounts(username, "LEVEL_2", 500_000_000, 150);
      var kycOne = api.openAccounts(username, "LEVEL_1", 3_000_000, 40);
      var poor = api.openAccounts(username, "LEVEL_2", 200_000, 10);
      var known = new ArrayList<Beneficiary>();
      for (var round = 0; round < 3; round++) {
        for (var template : KNOWN) {
          sequence++;
          var destination = template[1].formatted(900_000 + sequence);
          var id = api.registerAgedBeneficiary(username, template[0], destination, template[2], 30);
          known.add(new Beneficiary(id, template[0], template[2]));
        }
      }
      var lookalikes = List.of(
          new Beneficiary(api.registerAgedBeneficiary(username, "Karim Noirvale", "SN-SGBS-777001", "INTERBANK", 30),
              "Karim Noirvale", "INTERBANK"),
          new Beneficiary(api.registerAgedBeneficiary(username, "Aminata Vexou", "+221770777002", "MOBILE_MONEY", 30),
              "Aminata Vexou", "MOBILE_MONEY"));
      makers.add(new Maker(username, rich, kycOne, poor, known, lookalikes));
    }
    return new Population(makers);
  }
}
