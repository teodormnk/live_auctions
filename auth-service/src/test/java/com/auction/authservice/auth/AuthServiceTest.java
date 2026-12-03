package com.auction.authservice.auth;

import com.auction.authservice.user.Role;
import com.auction.authservice.user.User;
import com.auction.authservice.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {
    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtEncoder jwtEncoder;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtEncoder);
    }

    private User mockUser(boolean enabled) {
        User user = mock(User.class);
        when(user.isEnabled()).thenReturn(enabled);
        return user;
    }

    @Test
    void registerCreatesBuyerWhenRoleIsNotProvided() {
        when(userRepository.existsByUsername("testuser")).thenReturn(false);
        when(userRepository.existsByEmail("testuser@example.com")).thenReturn(false);
        when(passwordEncoder.encode("user1234?")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UserResponse response = authService.register(new RegisterRequest("testuser", "testuser@example.com", "user1234?", null));
        assertThat(response.username()).isEqualTo("testuser");
        assertThat(response.email()).isEqualTo("testuser@example.com");
        assertThat(response.role()).isEqualTo(Role.BUYER);
        verify(userRepository).save(any(User.class));
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userRepository.existsByUsername("testuser")).thenReturn(true);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> authService.register(
                        new RegisterRequest("testuser", "testuser@example.com", "user1234?", Role.BUYER))
        );
        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(userRepository, never()).existsByEmail(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByUsername("testuser")).thenReturn(false);
        when(userRepository.existsByEmail("testuser@example.com")).thenReturn(true);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> authService.register(
                        new RegisterRequest("testuser", "testuser@example.com", "user1234?", Role.BUYER))
        );
        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsAdminRole() {
        when(userRepository.existsByUsername("admin")).thenReturn(false);
        when(userRepository.existsByEmail("admin@example.com")).thenReturn(false);
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> authService.register(
                        new RegisterRequest("admin", "admin@example.com", "user1234?", Role.ADMIN))
        );
        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginReturnsTokenForValidCredentials() {
        User user = mockUser(true);
        when(user.getId()).thenReturn(1L);
        when(user.getUsername()).thenReturn("testuser");
        when(user.getPasswordHash()).thenReturn("encoded-password");
        when(user.getRole()).thenReturn(Role.BUYER);
        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("user1234?", "encoded-password")).thenReturn(true);

        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "HS256").claim("sub", "testuser").build();
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(jwt);

        TokenResponse response = authService.login(new LoginRequest("testuser", "user1234?"));

        assertThat(response.token()).isEqualTo("test-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(3600);
    }

    @Test
    void loginRejectsIncorrectPassword() {
        User user = mockUser(true);
        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("user1234?", "encoded-password")).thenReturn(false);
        when(user.getPasswordHash()).thenReturn("encoded-password");
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> authService.login(new LoginRequest("testuser", "user1234?")));
        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(jwtEncoder, never()).encode(any(JwtEncoderParameters.class));
    }

    @Test
    void loginRejectsUnknownUsername() {
        when(userRepository.findByUsername("unknown")).thenReturn(Optional.empty());
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> authService.login(new LoginRequest("unknown", "user1234?")));
        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void loginRejectsDisabledUser() {
        User user = mockUser(false);
        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> authService.login(new LoginRequest("testuser", "user1234?"))
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(passwordEncoder, never()).matches(any(), any());
    }

}