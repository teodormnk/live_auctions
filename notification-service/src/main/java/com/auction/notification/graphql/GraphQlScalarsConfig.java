package com.auction.notification.graphql;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.StringValue;
import graphql.language.Value;
import graphql.schema.Coercing;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import graphql.schema.GraphQLScalarType;

/** The DateTime scalar (java.time.Instant <-> "2030-01-01T10:00:00Z"), as in listing-service. */
@Configuration
public class GraphQlScalarsConfig {

    @Bean
    public RuntimeWiringConfigurer customScalars() {
        return wiring -> wiring.scalar(DATE_TIME);
    }

    static final GraphQLScalarType DATE_TIME = GraphQLScalarType.newScalar()
            .name("DateTime")
            .coercing(new Coercing<Instant, String>() {
                @Override
                public String serialize(Object value, GraphQLContext context, Locale locale) {
                    if (value instanceof Instant instant) {
                        return instant.toString();
                    }
                    throw new CoercingSerializeException("Not an Instant: " + value);
                }

                @Override
                public Instant parseValue(Object input, GraphQLContext context, Locale locale) {
                    try {
                        return Instant.parse(input.toString());
                    } catch (DateTimeParseException e) {
                        throw new CoercingParseValueException("Invalid DateTime '" + input + "'");
                    }
                }

                @Override
                public Instant parseLiteral(Value<?> input, CoercedVariables variables, GraphQLContext context,
                                            Locale locale) {
                    if (input instanceof StringValue string) {
                        try {
                            return Instant.parse(string.getValue());
                        } catch (DateTimeParseException e) {
                            // fall through
                        }
                    }
                    throw new CoercingParseLiteralException("Invalid DateTime " + input);
                }
            })
            .build();
}
