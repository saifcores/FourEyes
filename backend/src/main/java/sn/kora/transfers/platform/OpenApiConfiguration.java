package sn.kora.transfers.platform;

import java.util.ArrayList;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spécification servie sur {@code /v3/api-docs}, source du client TypeScript du
 * back-office.
 */
@Configuration
class OpenApiConfiguration {

  @Bean
  OpenAPI koraOpenApi() {
    return new OpenAPI()
        .info(new Info().title("Banque Kora — workflow des virements").version("0.1.0"))
        .components(new Components().addSecuritySchemes("basic",
            new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")))
        .addSecurityItem(new SecurityRequirement().addList("basic"));
  }

  /**
   * Jackson écrit toutes les composantes des records de réponse, {@code null}
   * compris : elles sont donc
   * toujours présentes, et seules celles annotées {@code @Nullable} peuvent
   * valoir {@code null}.
   */
  @Bean
  OpenApiCustomizer responsePropertiesAreAlwaysPresent() {
    return openApi -> openApi.getComponents().getSchemas().forEach((name, schema) -> {
      if (!name.endsWith("Request") && schema.getProperties() != null) {
        schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
      }
    });
  }
}
