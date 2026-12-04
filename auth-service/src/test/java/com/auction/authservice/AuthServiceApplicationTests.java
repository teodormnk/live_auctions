package com.auction.authservice;

import com.auction.authservice.user.Role;
import com.auction.authservice.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = "jwt.secret=jwt_secret_placeholder_which_needs_to_be_long_enough_to_be_secure")
class AuthServiceApplicationTests {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void createsAdminWithEncodedPassword() {
        var adminUser = userRepository.findByUsername("test-admin").orElseThrow();
        assertEquals(Role.ADMIN, adminUser.getRole());
        assertTrue(passwordEncoder.matches("test-admin-password", adminUser.getPasswordHash()));
    }

}
