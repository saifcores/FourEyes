package sn.kora.transfers;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "sn.kora.transfers", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTests {

  @ArchTest
  static final ArchRule domainIsFrameworkFree = noClasses()
      .that().resideInAnyPackage("..domain..", "sn.kora.transfers.shared..")
      .should().dependOnClassesThat().resideInAnyPackage(
          "org.springframework..", "jakarta.persistence..", "org.hibernate..")
      .because("la couche domaine ne dépend ni de Spring ni de JPA (règle d'architecture 2)");

  @ArchTest
  static final ArchRule domainDoesNotReachOutwards = noClasses()
      .that().resideInAPackage("..domain..")
      .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..", "..web..")
      .because("les dépendances vont de l'extérieur vers le domaine");
}
