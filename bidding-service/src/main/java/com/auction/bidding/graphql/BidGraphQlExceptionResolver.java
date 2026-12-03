package com.auction.bidding.graphql;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;

import com.auction.bidding.common.ApiException;

import graphql.ErrorClassification;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;

@Component
public class BidGraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    private enum BidErrorType implements ErrorClassification {
        CONFLICT
    }

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof ApiException e) {
            return error(classify(e), e.getMessage(), null, env);
        }
        if (ex instanceof ConstraintViolationException e) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
                String path = violation.getPropertyPath().toString();
                String field = path.substring(path.lastIndexOf('.') + 1);
                fieldErrors.putIfAbsent(field, violation.getMessage());
            }
            return error(ErrorType.BAD_REQUEST, "Validation failed", fieldErrors, env);
        }
        if (ex instanceof BindException e) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            for (FieldError fieldError : e.getFieldErrors()) {
                fieldErrors.putIfAbsent(fieldError.getField(),
                        "invalid value '" + fieldError.getRejectedValue() + "'");
            }
            return error(ErrorType.BAD_REQUEST, "Invalid argument", fieldErrors, env);
        }
        return null;
    }

    private static ErrorClassification classify(ApiException e) {
        return switch (e.getStatus()) {
            case BAD_REQUEST -> ErrorType.BAD_REQUEST;
            case UNAUTHORIZED -> ErrorType.UNAUTHORIZED;
            case FORBIDDEN -> ErrorType.FORBIDDEN;
            case NOT_FOUND -> ErrorType.NOT_FOUND;
            case CONFLICT -> BidErrorType.CONFLICT;
            default -> ErrorType.INTERNAL_ERROR;
        };
    }

    private static GraphQLError error(ErrorClassification type, String message, Map<String, String> fieldErrors,
                                      DataFetchingEnvironment env) {
        GraphqlErrorBuilder<?> builder = GraphqlErrorBuilder.newError(env).errorType(type).message(message);
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            builder.extensions(Map.of("fieldErrors", fieldErrors));
        }
        return builder.build();
    }
}
