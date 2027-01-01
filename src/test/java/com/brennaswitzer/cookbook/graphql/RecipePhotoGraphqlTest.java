package com.brennaswitzer.cookbook.graphql;

import com.brennaswitzer.cookbook.domain.Recipe;
import com.brennaswitzer.cookbook.domain.S3File;
import com.brennaswitzer.cookbook.util.UserPrincipalAccess;
import com.brennaswitzer.cookbook.util.WithAliceBobEve;
import graphql.ExecutionInput;
import graphql.ExecutionResult;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@WithAliceBobEve
class RecipePhotoGraphqlTest {

    private static final String OBJECT_KEY = "recipe/123/soup.jpg";

    private static final List<Float> FOCUS = List.of(0.25f, 0.75f);

    @Autowired GraphQlSource source;
    @Autowired EntityManager em;
    @Autowired UserPrincipalAccess principal;

    private Recipe soup;

    @BeforeEach
    void setUp() {
        soup = new Recipe();
        soup.setName("Soup");
        soup.setOwner(principal.getUser());
        soup.setPhoto(new S3File(OBJECT_KEY, "image/jpeg", 1L));
        soup.getPhoto().setFocus(FOCUS);
        em.persist(soup);
        em.flush();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "setRecipePhoto(id: $id, filename: null) { id }",
            "setRecipePhoto(id: $id) { id }",
            "setRecipePhoto(id: $id, focus: [0.5, 0.5]) { id }"})
    void setRecipePhotoRefusesToGoWithoutAFilename(String mutation) {
        ExecutionResult result = execute(mutation);

        assertFalse(result.getErrors().isEmpty());
        assertTrue(result.getErrors().get(0).getMessage().contains("filename"));
        Recipe stored = stored();
        assertEquals(OBJECT_KEY, stored.getPhoto().getObjectKey());
        assertEquals(FOCUS, stored.getPhoto().getFocus());
    }

    private ExecutionResult execute(String libraryMutation) {
        return source.graphQl().execute(
                ExecutionInput.newExecutionInput()
                        .query("mutation($id: ID!) { library { "
                               + libraryMutation
                               + " } }")
                        .variables(Map.of("id", soup.getId()))
                        .build());
    }

    private Recipe stored() {
        em.flush();
        em.clear();
        return em.find(Recipe.class, soup.getId());
    }

}
