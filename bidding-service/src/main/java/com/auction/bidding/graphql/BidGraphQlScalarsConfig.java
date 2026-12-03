package com.auction.bidding.graphql;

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

@Configuration
public class BidGraphQlScalarsConfig {

    private static final GraphQLScalarType DATE_TIME = GraphQLScalarType.newScalar()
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
                            throw new CoercingParseLiteralException("Invalid DateTime " + input);
                        }
                    }
                    throw new CoercingParseLiteralException("Invalid DateTime " + input);
                }
            })
            .build();

    private static final GraphQLScalarType BIG_DECIMAL = GraphQLScalarType.newScalar()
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
                            throw new CoercingParseValueException("Invalid BigDecimal '" + input + "'");
                        }
                    }
                    throw new CoercingParseValueException("Invalid BigDecimal '" + input + "'");
                }

                @Override
                public BigDecimal parseLiteral(Value<?> input, CoercedVariables variables, GraphQLContext context,
                                               Locale locale) {
                    try {
                        if (input instanceof IntValue integer) {
                            return new BigDecimal(integer.getValue());
                        }
                        if (input instanceof FloatValue decimal) {
                            return decimal.getValue();
                        }
                        if (input instanceof StringValue string) {
                            return new BigDecimal(string.getValue());
                        }
                    } catch (NumberFormatException e) {
                        throw new CoercingParseLiteralException("Invalid BigDecimal " + input);
                    }
                    throw new CoercingParseLiteralException("Invalid BigDecimal " + input);
                }
            })
            .build();

    @Bean
    RuntimeWiringConfigurer bidScalars() {
        return wiring -> wiring.scalar(BIG_DECIMAL).scalar(DATE_TIME);
    }
}
