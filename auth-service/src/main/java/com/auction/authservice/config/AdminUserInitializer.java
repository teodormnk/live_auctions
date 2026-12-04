package com.auction.authservice.config;

import com.auction.authservice.user.Role;
import com.auction.authservice.user.User;
import com.auction.authservice.user.UserRepository;
import org.springframework.util.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AdminUserInitializer implements CommandLineRunner {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String email;
    private final String password;

    public AdminUserInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder, @Value("${admin.username}") String username, @Value("${admin.email}") String email, @Value("${admin.password}") String password){
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if(!StringUtils.hasText(username) || !StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            throw new IllegalStateException("Admin username, email and password must be configured!");
        }

        Optional<User> existingUser = userRepository.findByUsername(username);
        if(existingUser.isPresent()) {
            User user = existingUser.get();
            if(user.getRole() != Role.ADMIN || !email.equals(user.getEmail())) {
                throw new IllegalStateException("Configured admin username is already used by another account");
            }
            if(!passwordEncoder.matches(password, user.getPasswordHash())) {
                user.updatePasswordHash(passwordEncoder.encode(password));
                userRepository.save(user);
            }
            return;
        }

        if(userRepository.existsByEmail(email)) {
            throw new IllegalStateException(("Configured admin email is already used by another account"));
        }

        userRepository.save(new User(username, email, passwordEncoder.encode(password), Role.ADMIN));
    }
}