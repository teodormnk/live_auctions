package com.auction.listing.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    // Injected everywhere "now" is needed, so tests can replace it with a fixed clock
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
