package com.auction.bidding.events;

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

@Configuration
@ConditionalOnProperty(name = "bidding.events.publisher", havingValue = "rabbit")
public class RabbitConfig {
    public static final String EXCHANGE = "auction.events";
    public static final String BID_PLACED_KEY = "bid.placed";
    public static final String BIDDER_OUTBID_KEY = "bidder.outbid";

    @Bean
    public TopicExchange auctionEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue biddingAuctionEndedQueue() {
        return new Queue("bidding.auction-ended", true);
    }

    @Bean
    public Binding biddingAuctionEndedBinding(TopicExchange auctionEventsExchange,
                                              Queue biddingAuctionEndedQueue) {
        return BindingBuilder.bind(biddingAuctionEndedQueue)
                .to(auctionEventsExchange)
                .with("auction.ended");
    }

    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setIdClassMapping(Map.of(
                "BidPlaced", BidPlaced.class,
                "BidderOutbid", BidderOutbid.class,
                "AuctionEnded", AuctionEnded.class));
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
