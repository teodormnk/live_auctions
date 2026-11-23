package com.auction.notification.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    @Bean
    public Queue auctionEndedQueue() {
        return new Queue("notification.auction.ended", true);
    }

    @Bean
    public Queue bidPlacedQueue() {
        return new Queue("notification.bid.placed", true);
    }

    @Bean
    public TopicExchange auctionEvents() {
        return new TopicExchange("auction.events");
    }

    @Bean
    public Binding auctionEndedBinding(Queue auctionEndedQueue, TopicExchange auctionEvents) {
        return BindingBuilder.bind(auctionEndedQueue).to(auctionEvents).with("auction.ended");
    }

    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}