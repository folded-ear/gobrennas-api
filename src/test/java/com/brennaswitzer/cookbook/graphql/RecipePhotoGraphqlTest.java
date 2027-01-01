package com.brennaswitzer.cookbook.graphql;

import com.brennaswitzer.cookbook.domain.Recipe;
import com.brennaswitzer.cookbook.domain.S3File;
import com.brennaswitzer.cookbook.util.UserPrincipalAccess;
import com.brennaswitzer.cookbook.util.WithAliceBobEve;
import graphql.ExecutionInput;
import graphql.ExecutionResult;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
        soup = stored();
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

    @Test
    void updateRecipeChangesFocusAlone() {
        succeed(updateRecipe("photoFocus: [0.5, 0.125]"));

        Recipe stored = stored();
        assertEquals(OBJECT_KEY, stored.getPhoto().getObjectKey());
        assertEquals(List.of(0.5f, 0.125f), stored.getPhoto().getFocus());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "photoFocus: []",
            "photoFocus: null",
            "photo: null"})
    void updateRecipeLeavesThePhotoAlone(String info) {
        succeed(updateRecipe(info));

        Recipe stored = stored();
        assertEquals(OBJECT_KEY, stored.getPhoto().getObjectKey());
        assertEquals(FOCUS, stored.getPhoto().getFocus());
    }

    @Test
    void updateRecipeIgnoresFocusWithoutAPhoto() {
        soup.clearPhoto();

        succeed(updateRecipe("photoFocus: [0.5, 0.125]"));

        assertNull(stored().getPhoto());
    }

    @Test
    void setRecipePhotoFocus() {
        succeed("setRecipePhotoFocus(id: $id, focus: [0.5, 0.125]) { id }");

        assertEquals(List.of(0.5f, 0.125f), stored().getPhoto().getFocus());
    }

    @Test
    void setRecipePhotoFocusClearsIt() {
        succeed("setRecipePhotoFocus(id: $id, focus: null) { id }");

        Recipe stored = stored();
        assertEquals(OBJECT_KEY, stored.getPhoto().getObjectKey());
        assertFalse(stored.getPhoto().hasFocus());
    }

    @Test
    void removeRecipePhoto() {
        succeed("removeRecipePhoto(id: $id) { id }");

        assertNull(stored().getPhoto());
    }

    @Test
    void updateRecipeThenRemoveItsPhoto() {
        ExecutionResult result = executeDocument(
                "mutation($id: ID!) {"
                + " save: library { " + updateRecipe("photoFocus: [0.5, 0.125]") + " }"
                + " clear: library { removeRecipePhoto(id: $id) { photo { url } } }"
                + " }");

        assertEquals(List.of(), result.getErrors());
        Map<String, Map<String, Object>> data = result.getData();
        assertEquals(Collections.singletonMap("photo", null),
                     data.get("clear").get("removeRecipePhoto"));
        Recipe stored = stored();
        assertEquals("Stew", stored.getName());
        assertNull(stored.getPhoto());
    }

    private String updateRecipe(String info) {
        return "updateRecipe(id: $id, info: {"
               + "type: \"Recipe\", name: \"Stew\", "
               + info
               + "}) { id }";
    }

    private void succeed(String libraryMutation) {
        assertEquals(List.of(), execute(libraryMutation).getErrors());
    }

    private ExecutionResult execute(String libraryMutation) {
        return executeDocument("mutation($id: ID!) { library { "
                               + libraryMutation
                               + " } }");
    }

    private ExecutionResult executeDocument(String document) {
        return source.graphQl().execute(
                ExecutionInput.newExecutionInput()
                        .query(document)
                        .variables(Map.of("id", soup.getId()))
                        .build());
    }

    private Recipe stored() {
        em.flush();
        em.clear();
        return em.find(Recipe.class, soup.getId());
    }

}
