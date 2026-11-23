package com.auction.listing;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.grpc.server.port=0"})
@Import(TestcontainersConfiguration.class)
class ListingServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
