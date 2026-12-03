package com.auction.payment.graphql;

import java.util.List;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import com.auction.payment.common.Caller;
import com.auction.payment.payment.Payment;
import com.auction.payment.payment.PaymentService;

import lombok.RequiredArgsConstructor;

/** GraphQL API at /api/payments/graphql (schema: resources/graphql/payment.graphqls). */
@Controller
@RequiredArgsConstructor
public class PaymentGraphQlController {

    private final PaymentService service;

    @QueryMapping
    public Payment payment(@Argument String auctionId,
                           @ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
                           @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return service.findForCaller(Caller.fromHeaders(userId, role), auctionId);
    }

    @QueryMapping
    public List<Payment> myPayments(@ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
                                    @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return service.findMine(Caller.fromHeaders(userId, role));
    }

    @MutationMapping
    public Payment payForAuction(@Argument String auctionId, @Argument Boolean simulateDecline,
                                 @ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
                                 @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return service.pay(Caller.fromHeaders(userId, role), auctionId, Boolean.TRUE.equals(simulateDecline));
    }
}
