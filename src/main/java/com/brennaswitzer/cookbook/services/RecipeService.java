package com.brennaswitzer.cookbook.services;

import com.brennaswitzer.cookbook.domain.AccessLevel;
import com.brennaswitzer.cookbook.domain.Photo;
import com.brennaswitzer.cookbook.domain.PlanItem;
import com.brennaswitzer.cookbook.domain.Recipe;
import com.brennaswitzer.cookbook.domain.S3File;
import com.brennaswitzer.cookbook.payload.IngredientInfo;
import com.brennaswitzer.cookbook.repositories.PlannedRecipeHistoryRepository;
import com.brennaswitzer.cookbook.repositories.RecipeRepository;
import com.brennaswitzer.cookbook.repositories.SearchResponse;
import com.brennaswitzer.cookbook.repositories.impl.LibrarySearchRequest;
import com.brennaswitzer.cookbook.repositories.impl.LibrarySearchScope;
import com.brennaswitzer.cookbook.security.permission.RecipeAccess;
import com.brennaswitzer.cookbook.services.storage.RemoveStoredFile;
import com.brennaswitzer.cookbook.services.storage.ScratchSpace;
import com.brennaswitzer.cookbook.services.storage.StorageService;
import com.brennaswitzer.cookbook.util.UserPrincipalAccess;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional
public class RecipeService {

    @Autowired
    private RecipeRepository recipeRepository;

    @Autowired
    private PlanService planService;

    @Autowired
    private UserPrincipalAccess principalAccess;

    @Autowired
    private StorageService storageService;

    @Autowired
    private PlannedRecipeHistoryRepository historyRepository;

    @Autowired
    private ScratchSpace scratchSpace;

    @Autowired
    private RemoveStoredFile removeStoredFile;

    public Recipe createNewRecipe(Recipe recipe, IngredientInfo info) {
        recipe.setOwner(principalAccess.getUser());
        recipe = recipeRepository.save(recipe);
        new SetPhoto(info)
                .set(recipe);
        return recipe;
    }

    public Recipe createNewRecipeFrom(Long sourceRecipeId,
                                      Recipe recipe,
                                      IngredientInfo info,
                                      boolean noPhoto) {
        var source = recipeRepository.getReferenceById(sourceRecipeId);
        recipe.setOwner(principalAccess.getUser());
        recipe = recipeRepository.save(recipe);
        var setPhoto = new SetPhoto(info);
        if (noPhoto) {
            setPhoto.set(recipe);
        } else {
            setPhoto.setOrCopy(source, recipe);
        }
        return recipe;
    }

    @RecipeAccess(id = "#recipe.id", level = AccessLevel.CHANGE)
    public Recipe updateRecipe(Recipe recipe, IngredientInfo info) {
        new SetPhoto(info)
                .set(recipe);
        return recipeRepository.save(recipe);
    }

    @RecipeAccess(id = "#id", level = AccessLevel.CHANGE)
    public Recipe setRecipePhoto(Long id, String photoFilename, List<Float> photoFocus) {
        Recipe recipe = recipeRepository.getReferenceById(id);
        new SetPhoto(photoFilename, photoFocus)
                .set(recipe);
        return recipeRepository.save(recipe);
    }

    @RecipeAccess(id = "#id", level = AccessLevel.CHANGE)
    public Recipe setRecipePhotoFocus(Long id, List<Float> focus) {
        Recipe recipe = recipeRepository.getReferenceById(id);
        if (recipe.hasPhoto()) {
            if (focus == null) {
                recipe.getPhoto().clearFocus();
            } else {
                recipe.getPhoto().setFocus(focus);
            }
        } else if (focus != null) {
            throw new IllegalStateException(String.format(
                    "Cannot set photo focus of recipe '%s' without a photo",
                    id));
        }
        return recipeRepository.save(recipe);
    }

    @RecipeAccess(id = "#id", level = AccessLevel.CHANGE)
    public Recipe removeRecipePhoto(Long id) {
        Recipe recipe = recipeRepository.getReferenceById(id);
        removePhotoInternal(recipe);
        return recipeRepository.save(recipe);
    }

    public Optional<Recipe> findRecipeById(Long id) {
        return recipeRepository.findById(id);
    }

    @RecipeAccess(id = "#id", level = AccessLevel.CHANGE)
    public Recipe deleteRecipeById(Long id) {
        Recipe recipe = recipeRepository.getReferenceById(id);
        while (!recipe.getOwnedSections().isEmpty()) {
            removeOwnedSection(recipe.getOwnedSections()
                                       .iterator()
                                       .next());
        }
        deleteRecipeInternal(recipe);
        return recipe;
    }

    private void deleteRecipeInternal(Recipe recipe) {
        removePhotoInternal(recipe);
        planService.severLibraryLinks(recipe);
        recipeRepository.delete(recipe);
    }

    /**
     * I change the passed section's owning recipe. If the section is not
     * referenced by any other recipes, it is deleted.
     */
    public void removeOwnedSection(Recipe section) {
        Recipe sectionOf = section.getSectionOf();
        if (sectionOf == null) {
            throw new IllegalStateException(String.format(
                    "Cannot remove non-owned section '%s' (%s)",
                    section.getId(),
                    section.getName()));
        }
        recipeRepository.searchRecipes(
                        LibrarySearchRequest.builder()
                                .scope(LibrarySearchScope.EVERYONE)
                                .ingredientIds(Set.of(section.getId()))
                                .build())
                .getContent()
                .stream()
                .filter(r -> !sectionOf.equals(r))
                .min((a, b) -> {
                    // Retain the same owner, if possible
                    boolean aeq = a.getOwner().equals(sectionOf.getOwner());
                    boolean beq = b.getOwner().equals(sectionOf.getOwner());
                    return aeq == beq
                            ? 0
                            : aeq ? -1 : 1;
                })
                .ifPresentOrElse(
                        r -> r.addOwnedSection(section),
                        () -> {
                            sectionOf.removeOwnedSection(section);
                            deleteRecipeInternal(section);
                        });
    }

    private final class SetPhoto {

        private final String filename;
        private final List<Float> focus;

        public SetPhoto(String filename, List<Float> focus) {
            this.filename = filename;
            this.focus = focus;
        }

        public SetPhoto(IngredientInfo info) {
            this(info.getPhoto(),
                 info.getPhotoFocus());
        }

        public void set(Recipe recipe) {
            if (filename != null) setFromUpload(recipe);
            if (recipe.hasPhoto()) setFocus(recipe);
        }

        public void setOrCopy(Recipe source, Recipe recipe) {
            if (filename == null && source.hasPhoto()) {
                copy(source.getPhoto(), recipe);
            } else {
                set(recipe);
            }
        }

        private void setFromUpload(Recipe recipe) {
            var file = scratchSpace.verifyUpload(recipe.getOwner(), filename);
            var objectKey = buildObjectKey(recipe, file.filename());
            file.copyTo(objectKey);
            removeStoredFile.afterRollback(objectKey);
            removeStoredFile.afterCommit(filename);
            removePhotoInternal(recipe);
            recipe.setPhoto(new S3File(
                    objectKey,
                    file.contentType(),
                    file.size()));
        }

        private void copy(Photo photo, Recipe recipe) {
            var objectKey = storageService.copy(
                    photo.getObjectKey(),
                    buildObjectKey(recipe, photo.getFilename()));
            removeStoredFile.afterRollback(objectKey);
            recipe.setPhoto(new S3File(
                    objectKey,
                    photo.getContentType(),
                    photo.getSize()));
            if (photo.hasFocus()) {
                recipe.getPhoto().setFocus(photo.getFocus());
            } else {
                setFocus(recipe);
            }
        }

        private void setFocus(Recipe recipe) {
            if (focus != null && focus.size() == 2) {
                recipe.getPhoto().setFocus(focus);
            }
        }

        private String buildObjectKey(Recipe recipe, String name) {
            var id = recipe.getId();
            if (id == null) throw new IllegalArgumentException(
                    "Cannot build an object key for an unsaved recipe");
            // ensure the URL is unique so can forever-cache
            return "recipe/"
                   + id
                   + "/"
                   + S3File.sanitizeFilenameWithSuffix(
                    name,
                    Long.toString(System.currentTimeMillis(), 36));
        }

    }

    private void removePhotoInternal(Recipe recipe) {
        if (!recipe.hasPhoto()) return;
        removeStoredFile.afterCommit(recipe.getPhoto().getObjectKey());
        recipe.clearPhoto();
    }

    @SuppressWarnings("OptionalGetWithoutIsPresent")
    public PlanItem sendToPlan(Long recipeId, Long planId, Double scale) {
        return planService.addRecipe(
                planId,
                recipeRepository.findById(recipeId).get(),
                scale);
    }

    public SearchResponse<Recipe> searchLibrary(
            LibrarySearchRequest req) {
        return searchInternal(req.toBuilder());
    }

    private SearchResponse<Recipe> searchInternal(
            LibrarySearchRequest.LibrarySearchRequestBuilder reqBuilder) {
        return recipeRepository.searchRecipes(
                reqBuilder
                        .user(principalAccess.getUser())
                        .build());
    }

    public SearchResponse<Recipe> suggestRecipes(int offset, int limit) {
        LibrarySearchRequest req = LibrarySearchRequest.builder()
                .user(principalAccess.getUser())
                .offset(offset)
                .limit(limit)
                .build();
        List<Long> ids = historyRepository.getRecipeSuggestions(
                req.getUser().getId(),
                req.getOffset(),
                req.getLimit() + 1); // one extra (for SearchResponse)
        var byId = recipeRepository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(
                        Recipe::getId,
                        Function.identity()));
        List<Recipe> recipes = ids.stream()
                .map(byId::get)
                .toList();
        return SearchResponse.of(req, recipes);
    }

}
