package com.brennaswitzer.cookbook.graphql;

import com.brennaswitzer.cookbook.domain.PantryItem;
import com.brennaswitzer.cookbook.util.WithAliceBobEve;
import graphql.ExecutionResult;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@WithAliceBobEve(developer = true)
class PantrySearchGraphqlTest {

    private static final String SALT = "salt";

    @Autowired
    private GraphQlSource source;

    @Autowired
    private EntityManager entityManager;

    @Test
    void pantryItemsWithoutQueryMatchesEverything() {
        entityManager.persist(new PantryItem(SALT));

        assertTrue(findNames("items: pantryItems(search: {})").contains(SALT));
    }

    @Test
    void searchWithoutQueryMatchesEverything() {
        entityManager.persist(new PantryItem(SALT));

        assertTrue(findNames("items: search").contains(SALT));
    }

    private List<?> findNames(String field) {
        ExecutionResult result = source.graphQl()
                .execute("{ pantry { " + field + " { edges { node { name } } } } }");
        assertEquals(List.of(), result.getErrors());
        Map<?, ?> data = result.getData();
        Map<?, ?> items = (Map<?, ?>) ((Map<?, ?>) data.get("pantry")).get("items");
        return ((List<?>) items.get("edges")).stream()
                .map(e -> ((Map<?, ?>) ((Map<?, ?>) e).get("node")).get("name"))
                .toList();
    }

}
