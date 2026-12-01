package sn.kora.transfers;

import org.springframework.boot.SpringApplication;

/** Lance l'application en local avec un PostgreSQL Testcontainers. */
public class TestTransfersApplication {

  public static void main(String[] args) {
    SpringApplication.from(TransfersApplication::main).with(TestcontainersConfiguration.class).run(args);
  }
}
