package com.auction.notification.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    // Coada pentru licitații terminate (trimisă de listing-service)
    @Bean
    public Queue auctionEndedQueue() {
        return new Queue("notification.auction.ended", true);
    }

    // Coada pentru oferte noi / depășiri (trimisă de bidding-service)
    @Bean
    public Queue bidPlacedQueue() {
        return new Queue("notification.bid.placed", true);
    }

    // Convertor pentru a transforma automat JSON-ul primit în obiecte Java
    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}