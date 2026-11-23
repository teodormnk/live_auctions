package com.auction.listing.events;

import java.util.Map;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * listing-service only declares the exchange it publishes to. Each consumer service declares
 * its own queue and binds it to this exchange with the routing keys it cares about.
 */
@Configuration
@ConditionalOnProperty(name = "listing.events.publisher", havingValue = "rabbit")
public class RabbitConfig {

    public static final String EXCHANGE = "auction.events";
    public static final String AUCTION_ACTIVATED_KEY = "auction.activated";
    public static final String AUCTION_ENDED_KEY = "auction.ended";

    @Bean
    public TopicExchange auctionEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue listingBidPlacedQueue() {
        return new Queue("listing.bid.placed", true);
    }

    @Bean
    public Binding listingBidPlacedBinding(TopicExchange auctionEventsExchange,
                                           Queue listingBidPlacedQueue) {
        return BindingBuilder.bind(listingBidPlacedQueue)
                .to(auctionEventsExchange)
                .with("bid.placed");
    }

    /*
     * JSON body (dates as ISO strings, via Spring's ObjectMapper). The __TypeId__ header carries
     * a short name ("AuctionEnded") instead of our Java class name, so consumers can map it
     * to their own classes without depending on this package.
     */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setIdClassMapping(Map.of(
                "AuctionActivated", AuctionActivated.class,
                "AuctionEnded", AuctionEnded.class,
                "BidPlaced", BidPlaced.class));

        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
