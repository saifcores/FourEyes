package sn.kora.transfers;

import java.time.Clock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.modulith.Modulithic;

@SpringBootApplication
@Modulithic(systemName = "Banque Kora — virements sortants", sharedModules = "shared")
public class TransfersApplication {

  public static void main(String[] args) {
    SpringApplication.run(TransfersApplication.class, args);
  }

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
