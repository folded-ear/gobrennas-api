package com.brennaswitzer.cookbook.graphql.support;

import com.brennaswitzer.cookbook.graphql.model.OffsetConnectionCursor;
import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.StringValue;
import graphql.language.Value;
import graphql.schema.Coercing;
import org.springframework.stereotype.Component;

import java.util.Locale;

import static com.brennaswitzer.cookbook.graphql.support.CoercingUtil.coercionFailure;

@Component
public class OffsetConnectionCursorCoercing implements Coercing<OffsetConnectionCursor, String> {

    @Override
    public String serialize(Object object,
                            GraphQLContext context,
                            Locale locale) {
        if (object instanceof OffsetConnectionCursor) {
            return ((OffsetConnectionCursor) object).getValue();
        }
        throw coercionFailure("serialize", object);
    }

    @Override
    public OffsetConnectionCursor parseValue(Object input,
                                             GraphQLContext context,
                                             Locale locale) {
        if (input instanceof String) {
            try {
                return new OffsetConnectionCursor((String) input);
            } catch (RuntimeException re) {
                throw coercionFailure("parse", input, re);
            }
        }
        throw coercionFailure("parse", input);
    }

    @Override
    public OffsetConnectionCursor parseLiteral(Value<?> literal,
                                               CoercedVariables variables,
                                               GraphQLContext context,
                                               Locale locale) {
        if (literal instanceof StringValue) {
            return parseValue(((StringValue) literal).getValue(),
                              context,
                              locale);
        }
        throw coercionFailure("parse", literal);
    }

}
