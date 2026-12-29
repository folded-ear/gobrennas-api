package com.brennaswitzer.cookbook.config;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AppPropertiesTest {

    @Test
    void shortTokenSecretIsInvalid() {
        AppProperties props = new AppProperties();
        props.getAuth().setTokenSecrets(List.of(
                new AppProperties.Secret("ok", "x".repeat(88)),
                new AppProperties.Secret("short", "x".repeat(87))));

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var paths = factory.getValidator()
                    .validate(props)
                    .stream()
                    .map(v -> v.getPropertyPath().toString())
                    .toList();

            assertEquals(List.of("auth.tokenSecrets[1].secret"), paths);
        }
    }

}
