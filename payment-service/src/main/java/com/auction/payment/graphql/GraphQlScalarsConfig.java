package com.auction.payment.graphql;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.FloatValue;
import graphql.language.IntValue;
import graphql.language.StringValue;
import graphql.language.Value;
import graphql.schema.Coercing;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import graphql.schema.GraphQLScalarType;

/**
 * The two custom scalars of the schema. GraphQL itself only has Int, Float, String, Boolean
 * and ID: Float would lose cents and there is no date type.
 */
@Configuration
public class GraphQlScalarsConfig {

    @Bean
    public RuntimeWiringConfigurer customScalars() {
        return wiring -> wiring.scalar(DATE_TIME).scalar(BIG_DECIMAL);
    }

    /** java.time.Instant <-> "2030-01-01T10:00:00Z" */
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
                        throw new CoercingParseValueException(
                                "Invalid DateTime '" + input + "', expected e.g. 2030-01-01T10:00:00Z");
                    }
                }

                @Override
                public Instant parseLiteral(Value<?> input, CoercedVariables variables, GraphQLContext context,
                                            Locale locale) {
                    if (input instanceof StringValue string) {
                        try {
                            return Instant.parse(string.getValue());
                        } catch (DateTimeParseException e) {
                            // fall through to the error below
                        }
                    }
                    throw new CoercingParseLiteralException(
                            "Invalid DateTime " + input + ", expected e.g. \"2030-01-01T10:00:00Z\"");
                }
            })
            .build();

    /** java.math.BigDecimal <-> JSON number (also accepts a string such as "100.50") */
    static final GraphQLScalarType BIG_DECIMAL = GraphQLScalarType.newScalar()
            .name("BigDecimal")
            .coercing(new Coercing<BigDecimal, BigDecimal>() {
                @Override
                public BigDecimal serialize(Object value, GraphQLContext context, Locale locale) {
                    if (value instanceof BigDecimal decimal) {
                        return decimal;
                    }
                    throw new CoercingSerializeException("Not a BigDecimal: " + value);
                }

                @Override
                public BigDecimal parseValue(Object input, GraphQLContext context, Locale locale) {
                    if (input instanceof Number || input instanceof String) {
                        try {
                            return new BigDecimal(input.toString());
                        } catch (NumberFormatException e) {
                            // fall through to the error below
                        }
                    }
                    throw new CoercingParseValueException("Invalid BigDecimal '" + input + "'");
                }

                @Override
                public BigDecimal parseLiteral(Value<?> input, CoercedVariables variables, GraphQLContext context,
                                               Locale locale) {
                    try {
                        if (input instanceof IntValue i) {
                            return new BigDecimal(i.getValue());
                        }
                        if (input instanceof FloatValue f) {
                            return f.getValue();
                        }
                        if (input instanceof StringValue s) {
                            return new BigDecimal(s.getValue());
                        }
                    } catch (NumberFormatException e) {
                        // fall through to the error below
                    }
                    throw new CoercingParseLiteralException("Invalid BigDecimal " + input);
                }
            })
            .build();
}
