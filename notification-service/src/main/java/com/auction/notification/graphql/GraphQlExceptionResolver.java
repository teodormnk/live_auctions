package com.auction.notification.graphql;

import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import com.auction.notification.common.ApiException;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;

/**
 * Turns our exceptions into GraphQL errors (HTTP stays 200; the kind of error is in
 * errors[].extensions.classification: UNAUTHORIZED, FORBIDDEN, NOT_FOUND, BAD_REQUEST).
 * Anything else falls through to Spring's default INTERNAL_ERROR.
 */
@Component
public class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof ApiException e) {
            ErrorType type = switch (e.getStatus()) {
                case BAD_REQUEST -> ErrorType.BAD_REQUEST;
                case UNAUTHORIZED -> ErrorType.UNAUTHORIZED;
                case FORBIDDEN -> ErrorType.FORBIDDEN;
                case NOT_FOUND -> ErrorType.NOT_FOUND;
                default -> ErrorType.INTERNAL_ERROR;
            };
            return GraphqlErrorBuilder.newError(env).errorType(type).message(e.getMessage()).build();
        }
        return null;
    }
}
