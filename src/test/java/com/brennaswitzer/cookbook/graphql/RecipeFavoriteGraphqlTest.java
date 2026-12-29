package com.brennaswitzer.cookbook.graphql;

import com.brennaswitzer.cookbook.domain.Favorite;
import com.brennaswitzer.cookbook.domain.FavoriteType;
import com.brennaswitzer.cookbook.domain.Recipe;
import com.brennaswitzer.cookbook.util.UserPrincipalAccess;
import com.brennaswitzer.cookbook.util.WithAliceBobEve;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;

import static org.junit.jupiter.api.Assertions.assertEquals;

@WithAliceBobEve
class RecipeFavoriteGraphqlTest {

    private static final String RECIPE_FAVORITE = """
            query ($id: ID!) {
              library { getRecipeById(id: $id) { favorite } }
            }""";

    @Autowired ExecutionGraphQlService service;
    @Autowired EntityManager em;
    @Autowired UserPrincipalAccess principal;

    @Test
    void reflectsWhetherRecipeIsFavorite() {
        Recipe liked = persistRecipe("Liked");
        Recipe other = persistRecipe("Other");
        Favorite fav = new Favorite();
        fav.setOwner(principal.getUser());
        fav.setObjectType(FavoriteType.RECIPE.getKey());
        fav.setObjectId(liked.getId());
        em.persist(fav);
        em.flush();

        assertEquals(true, isFavorite(liked));
        assertEquals(false, isFavorite(other));
    }

    private Recipe persistRecipe(String name) {
        Recipe recipe = new Recipe(name);
        recipe.setOwner(principal.getUser());
        em.persist(recipe);
        return recipe;
    }

    private boolean isFavorite(Recipe recipe) {
        return ExecutionGraphQlServiceTester.create(service)
                .document(RECIPE_FAVORITE)
                .variable("id", recipe.getId().toString())
                .execute()
                .path("library.getRecipeById.favorite")
                .entity(Boolean.class)
                .get();
    }

}
