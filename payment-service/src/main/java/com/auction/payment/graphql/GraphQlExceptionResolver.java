package com.auction.payment.graphql;

import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import com.auction.payment.common.ApiException;

import graphql.ErrorClassification;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;

/**
 * Turns our exceptions into GraphQL errors (HTTP stays 200; the kind of error is in
 * errors[].extensions.classification: UNAUTHORIZED, FORBIDDEN, NOT_FOUND, CONFLICT,
 * PROVIDER_UNAVAILABLE). Anything else falls through to Spring's default INTERNAL_ERROR.
 */
@Component
public class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    // Spring's ErrorType has neither of these, so we add our own (CONFLICT as in listing-service)
    enum PaymentErrorType implements ErrorClassification {
        CONFLICT,
        PROVIDER_UNAVAILABLE
    }

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof ApiException e) {
            ErrorClassification type = switch (e.getStatus()) {
                case BAD_REQUEST -> ErrorType.BAD_REQUEST;
                case UNAUTHORIZED -> ErrorType.UNAUTHORIZED;
                case FORBIDDEN -> ErrorType.FORBIDDEN;
                case NOT_FOUND -> ErrorType.NOT_FOUND;
                case CONFLICT -> PaymentErrorType.CONFLICT;
                case SERVICE_UNAVAILABLE -> PaymentErrorType.PROVIDER_UNAVAILABLE;
                default -> ErrorType.INTERNAL_ERROR;
            };
            return GraphqlErrorBuilder.newError(env).errorType(type).message(e.getMessage()).build();
        }
        return null;
    }
}
