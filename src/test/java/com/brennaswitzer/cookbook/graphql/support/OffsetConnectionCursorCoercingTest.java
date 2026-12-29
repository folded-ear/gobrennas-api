package com.brennaswitzer.cookbook.graphql.support;

import com.brennaswitzer.cookbook.graphql.model.OffsetConnectionCursor;
import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.StringValue;
import graphql.schema.CoercingSerializeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OffsetConnectionCursorCoercingTest {

    private static final GraphQLContext CONTEXT = GraphQLContext.getDefault();
    private static final Locale LOCALE = Locale.ROOT;

    private OffsetConnectionCursorCoercing coercing;

    @BeforeEach
    public void setUp() {
        coercing = new OffsetConnectionCursorCoercing();
    }

    @Test
    public void serialize() {
        assertEquals("b2Zmc2V0LTE=",
                     coercing.serialize(new OffsetConnectionCursor(1), CONTEXT, LOCALE));
    }

    @ParameterizedTest
    @CsvSource({
            "garbage",
            "XXXXXXX0LTE="
    })
    public void parseBadValue(String input) {
        assertThrows(CoercingSerializeException.class,
                     () -> coercing.parseValue(input, CONTEXT, LOCALE));
    }

    @Test
    public void parseGoodValue() {
        assertEquals(new OffsetConnectionCursor(1),
                     coercing.parseValue("b2Zmc2V0LTE=", CONTEXT, LOCALE));
    }

    @Test
    public void parseLiteral() {
        assertEquals(new OffsetConnectionCursor(1),
                     coercing.parseLiteral(new StringValue("b2Zmc2V0LTE="),
                                           CoercedVariables.emptyVariables(),
                                           CONTEXT,
                                           LOCALE));
    }

}
