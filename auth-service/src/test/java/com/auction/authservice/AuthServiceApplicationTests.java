package com.auction.authservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "jwt.secret=jwt_secret_placeholder_which_needs_to_be_long_enough_to_be_secure")
class AuthServiceApplicationTests {

    @Test
    void contextLoads() {
    }

}
