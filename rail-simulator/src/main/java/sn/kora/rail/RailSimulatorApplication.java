package sn.kora.rail;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RailSimulatorApplication {

  public static void main(String[] args) {
    SpringApplication.run(RailSimulatorApplication.class, args);
  }

  /** Une graine fixe rend une campagne de simulation reproductible. */
  @Bean
  RandomGenerator randomGenerator(RailProperties properties) {
    var factory = RandomGeneratorFactory.<RandomGenerator>of("L64X128MixRandom");
    return properties.seed() == null ? factory.create() : factory.create(properties.seed());
  }
}
