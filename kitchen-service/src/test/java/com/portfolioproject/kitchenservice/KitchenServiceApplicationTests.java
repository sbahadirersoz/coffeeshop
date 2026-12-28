package com.portfolioproject.kitchenservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

// Contract for Task 1:
//   main class com.portfolioproject.kitchenservice.KitchenServiceApplication
//   application.yml: server.port 8082, datasource from KITCHEN_DB_* (defaults localhost:5432/coffeeshop_kitchen),
//   rabbitmq from RABBITMQ_USER / RABBITMQ_PASSWORD, JWKS like order-service,
//   spring.rabbitmq.listener.simple.default-requeue-rejected: false (a failing message is dropped, never loops)
@SpringBootTest
@Import(TestcontainersConfig.class)
class KitchenServiceApplicationTests {

    @Autowired
    private Environment env;

    @Test
    void contextLoads_withKitchenSettings() {
        assertThat(env.getProperty("server.port")).isEqualTo("8082");
        assertThat(env.getProperty("spring.rabbitmq.listener.simple.default-requeue-rejected")).isEqualTo("false");
        assertThat(env.getProperty("spring.application.name")).isEqualTo("Kitchen-Service");
    }

    // @ServiceConnection swaps in the container's address, so a broken URL in application.yml would never show up
    // in tests; this reads the URL as application.yml builds it (host and port may come from .env)
    @Test
    void datasourceUrl_pointsAtKitchenDatabase() {
        assertThat(env.getProperty("spring.datasource.url"))
                .matches("jdbc:postgresql://[^:/]+:\\d+/coffeeshop_kitchen");
    }
}
