package com.auction.listing.graphql;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;

import com.auction.listing.common.ApiException;
import com.auction.listing.common.InvalidRequestException;

import graphql.ErrorClassification;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;

/**
 * Turns our exceptions into GraphQL errors. GraphQL answers HTTP 200 even when something fails;
 * the kind of error is in errors[].extensions.classification:
 * BAD_REQUEST, UNAUTHORIZED, FORBIDDEN, NOT_FOUND or CONFLICT. Invalid fields are listed in
 * extensions.fieldErrors as {field: message}, like the old REST error body.
 * Anything else falls through to Spring's default INTERNAL_ERROR (details are not exposed).
 */
@Component
public class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    // Spring's ErrorType has no CONFLICT, so we add our own classification for it
    enum ListingErrorType implements ErrorClassification {
        CONFLICT
    }

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof InvalidRequestException e) {
            return error(ErrorType.BAD_REQUEST, e.getMessage(), e.getFieldErrors(), env);
        }
        if (ex instanceof ApiException e) {
            return error(classify(e), e.getMessage(), null, env);
        }
        // @Valid on a controller @Argument (field annotations of CreateAuctionRequest)
        if (ex instanceof ConstraintViolationException e) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
                fieldErrors.putIfAbsent(lastNode(violation.getPropertyPath()), violation.getMessage());
            }
            return error(ErrorType.BAD_REQUEST, "Validation failed", fieldErrors, env);
        }
        // An argument that can't be converted, e.g. auction(id: "abc")
        if (ex instanceof BindException e) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            for (FieldError fieldError : e.getFieldErrors()) {
                fieldErrors.putIfAbsent(fieldError.getField(), "invalid value '" + fieldError.getRejectedValue() + "'");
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
            case CONFLICT -> ListingErrorType.CONFLICT;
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

    // "createAuction.input.title" -> "title"
    private static String lastNode(Path path) {
        String name = null;
        for (Iterator<Path.Node> it = path.iterator(); it.hasNext(); ) {
            name = it.next().getName();
        }
        return name;
    }
}
