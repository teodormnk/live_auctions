package com.auction.notification.config;

import java.util.Map;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.auction.notification.dto.BidderOutbidEvent;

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
    public Queue bidderOutbidQueue() {
        return new Queue("notification.bidder.outbid", true);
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
    public Binding bidPlacedBinding(Queue bidPlacedQueue, TopicExchange auctionEvents) {
        return BindingBuilder.bind(bidPlacedQueue).to(auctionEvents).with("bid.placed");
    }

    @Bean
    public Binding bidderOutbidBinding(Queue bidderOutbidQueue, TopicExchange auctionEvents) {
        return BindingBuilder.bind(bidderOutbidQueue).to(auctionEvents).with("bidder.outbid");
    }

    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setIdClassMapping(Map.of(
                "BidderOutbid", BidderOutbidEvent.class));
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}