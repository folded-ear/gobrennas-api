package com.brennaswitzer.cookbook.services;

import com.brennaswitzer.cookbook.domain.Photo;
import com.brennaswitzer.cookbook.domain.Recipe;
import com.brennaswitzer.cookbook.domain.S3File;
import com.brennaswitzer.cookbook.domain.User;
import com.brennaswitzer.cookbook.payload.IngredientInfo;
import com.brennaswitzer.cookbook.repositories.RecipeRepository;
import com.brennaswitzer.cookbook.repositories.impl.SearchResponseImpl;
import com.brennaswitzer.cookbook.services.storage.FakeStorage;
import com.brennaswitzer.cookbook.services.storage.RemoveStoredFile;
import com.brennaswitzer.cookbook.services.storage.ScratchFileDetails;
import com.brennaswitzer.cookbook.services.storage.ScratchSpace;
import com.brennaswitzer.cookbook.util.FakeTransaction;
import com.brennaswitzer.cookbook.util.UserPrincipalAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class RecipePhotoTest {

    private static final String SCRATCH = "scratch/upload.jpg";

    private static final String SOUP_PHOTO = "recipe/1/soup.jpg";

    private static final String BROTH_PHOTO = "recipe/2/broth.jpg";

    private static final List<Float> FOCUS = List.of(0.25f, 0.75f);

    private static final List<Float> OTHER_FOCUS = List.of(0.5f, 0.125f);

    @InjectMocks
    private RecipeService service;

    @Mock
    private RecipeRepository recipeRepository;

    @Mock
    private UserPrincipalAccess principalAccess;

    @Mock
    private PlanService planService;

    @Mock
    private ScratchSpace scratchSpace;

    @Spy
    private FakeStorage storage = new FakeStorage();

    @Spy
    private RemoveStoredFile removeStoredFile = new RemoveStoredFile(storage);

    private FakeTransaction tx;

    private Recipe soup;

    @BeforeEach
    void setUp() {
        tx = new FakeTransaction();
        storage.put(SCRATCH);
        soup = recipe(1L, SOUP_PHOTO);
        soup.getPhoto().setFocus(FOCUS);
        lenient().when(recipeRepository.getReferenceById(1L))
                .thenReturn(soup);
        lenient().when(recipeRepository.save(any()))
                .thenAnswer(iom -> iom.getArgument(0));
        lenient().when(scratchSpace.verifyUpload(any(), any()))
                .thenAnswer(iom -> new FakeUpload(iom.getArgument(1)));
    }

    @AfterEach
    void tearDown() {
        tx.close();
    }

    @Test
    void replaceThenCommit() {
        service.setRecipePhoto(1L, SCRATCH, null);

        String newPhoto = soup.getPhoto().getObjectKey();
        assertNotEquals(SOUP_PHOTO, newPhoto);
        assertTrue(storage.holds(newPhoto));
        assertTrue(storage.holds(SOUP_PHOTO));
        assertTrue(storage.holds(SCRATCH));

        tx.commit();

        assertTrue(storage.holds(newPhoto));
        assertFalse(storage.holds(SOUP_PHOTO));
        assertFalse(storage.holds(SCRATCH));
    }

    @Test
    void replaceThenRollBack() {
        service.setRecipePhoto(1L, SCRATCH, null);
        String newPhoto = soup.getPhoto().getObjectKey();

        tx.rollBack();

        assertFalse(storage.holds(newPhoto));
        assertTrue(storage.holds(SOUP_PHOTO));
        assertTrue(storage.holds(SCRATCH));
    }

    @Test
    void replaceWhenNothingCanBeRemoved() {
        storage.refuseToRemove(SOUP_PHOTO);
        storage.refuseToRemove(SCRATCH);

        service.setRecipePhoto(1L, SCRATCH, null);
        String newPhoto = soup.getPhoto().getObjectKey();

        assertDoesNotThrow(tx::commit);
        assertNotEquals(SOUP_PHOTO, newPhoto);
        assertTrue(storage.holds(newPhoto));
    }

    @Test
    void replaceWhenTheUploadCannotBeCopied() {
        storage.remove(SCRATCH);

        assertThrows(IllegalArgumentException.class,
                     () -> service.setRecipePhoto(1L, SCRATCH, null));

        assertEquals(SOUP_PHOTO, soup.getPhoto().getObjectKey());
        assertEquals(FOCUS, soup.getPhoto().getFocus());
        tx.rollBack();
        assertTrue(storage.holds(SOUP_PHOTO));
    }

    @Test
    void deleteThenCommit() {
        addOwnedBroth();

        service.deleteRecipeById(1L);

        assertTrue(storage.holds(SOUP_PHOTO));
        assertTrue(storage.holds(BROTH_PHOTO));

        tx.commit();

        assertFalse(storage.holds(SOUP_PHOTO));
        assertFalse(storage.holds(BROTH_PHOTO));
    }

    @Test
    void deleteThenRollBack() {
        addOwnedBroth();

        service.deleteRecipeById(1L);
        tx.rollBack();

        assertTrue(storage.holds(SOUP_PHOTO));
        assertTrue(storage.holds(BROTH_PHOTO));
    }

    @Test
    void deleteWhenThePhotoCannotBeRemoved() {
        addOwnedBroth();
        storage.refuseToRemove(SOUP_PHOTO);

        service.deleteRecipeById(1L);

        assertDoesNotThrow(tx::commit);
        assertFalse(storage.holds(BROTH_PHOTO));
    }

    @Test
    void removeOwnedSectionWithPhoto() {
        Recipe broth = addOwnedBroth();

        service.removeOwnedSection(broth);

        assertFalse(broth.hasPhoto());
        tx.commit();
        assertFalse(storage.holds(BROTH_PHOTO));
        assertTrue(storage.holds(SOUP_PHOTO));
    }

    @Test
    void createFromThenCommit() {
        Recipe stew = createStewFromSoup(new IngredientInfo());

        tx.commit();

        assertTrue(storage.holds(stew.getPhoto().getObjectKey()));
        assertTrue(storage.holds(SOUP_PHOTO));
    }

    @Test
    void createFromThenRollBack() {
        Recipe stew = createStewFromSoup(new IngredientInfo());
        String copy = stew.getPhoto().getObjectKey();
        assertNotEquals(SOUP_PHOTO, copy);
        assertTrue(storage.holds(copy));

        tx.rollBack();

        assertFalse(storage.holds(copy));
        assertTrue(storage.holds(SOUP_PHOTO));
    }

    @Test
    void createFromPrefersTheSourcesFocus() {
        var info = new IngredientInfo();
        info.setPhotoFocus(OTHER_FOCUS);

        Recipe stew = createStewFromSoup(info);

        assertEquals(FOCUS, stew.getPhoto().getFocus());
    }

    @Test
    void createFromASourceWithoutAFocus() {
        soup.setPhoto(new Photo(new S3File(SOUP_PHOTO, "image/jpeg", 1L)));
        var info = new IngredientInfo();
        info.setPhotoFocus(OTHER_FOCUS);

        Recipe stew = createStewFromSoup(info);

        assertEquals(OTHER_FOCUS, stew.getPhoto().getFocus());
    }

    @Test
    void createFromWithoutCopyingThePhoto() {
        var info = new IngredientInfo();
        info.setPhotoFocus(OTHER_FOCUS);

        Recipe stew = createStewFromSoup(info, true);

        assertFalse(stew.hasPhoto());
        tx.commit();
        assertEquals(SOUP_PHOTO, soup.getPhoto().getObjectKey());
        assertTrue(storage.holds(SOUP_PHOTO));
    }

    @Test
    void createFromWithoutCopyingThePhotoStillSetsAnUpload() {
        var info = new IngredientInfo();
        info.setPhoto(SCRATCH);
        info.setPhotoFocus(OTHER_FOCUS);

        Recipe stew = createStewFromSoup(info, true);

        assertTrue(storage.holds(stew.getPhoto().getObjectKey()));
        assertEquals(OTHER_FOCUS, stew.getPhoto().getFocus());
    }

    @Test
    void replacementDoesNotInheritFocus() {
        service.setRecipePhoto(1L, SCRATCH, null);

        assertFalse(soup.getPhoto().hasFocus());
    }

    @Test
    void replacementWithFocus() {
        var info = new IngredientInfo();
        info.setPhoto(SCRATCH);
        info.setPhotoFocus(OTHER_FOCUS);

        service.updateRecipe(soup, info);

        assertNotEquals(SOUP_PHOTO, soup.getPhoto().getObjectKey());
        assertEquals(OTHER_FOCUS, soup.getPhoto().getFocus());
    }

    @Test
    void removeThenCommit() {
        service.removeRecipePhoto(1L);

        assertFalse(soup.hasPhoto());
        assertFalse(soup.getPhoto().hasFocus());
        assertTrue(storage.holds(SOUP_PHOTO));

        tx.commit();

        assertFalse(storage.holds(SOUP_PHOTO));
    }

    @Test
    void removeThenRollBack() {
        service.removeRecipePhoto(1L);

        tx.rollBack();

        assertTrue(storage.holds(SOUP_PHOTO));
    }

    @Test
    void removeWithoutAPhoto() {
        soup.clearPhoto();

        service.removeRecipePhoto(1L);

        assertFalse(soup.hasPhoto());
    }

    @Test
    void setFocus() {
        service.setRecipePhotoFocus(1L, OTHER_FOCUS);

        assertEquals(SOUP_PHOTO, soup.getPhoto().getObjectKey());
        assertEquals(OTHER_FOCUS, soup.getPhoto().getFocus());
    }

    @Test
    void clearFocus() {
        service.setRecipePhotoFocus(1L, null);

        assertEquals(SOUP_PHOTO, soup.getPhoto().getObjectKey());
        assertFalse(soup.getPhoto().hasFocus());
    }

    @Test
    void setFocusOfTheWrongSize() {
        for (var focus : List.of(List.<Float>of(),
                                 List.of(0.5f),
                                 List.of(0.5f, 0.5f, 0.5f))) {
            assertThrows(IllegalArgumentException.class,
                         () -> service.setRecipePhotoFocus(1L, focus));
        }

        assertEquals(FOCUS, soup.getPhoto().getFocus());
    }

    @Test
    void setFocusWithoutAPhoto() {
        soup.clearPhoto();

        assertThrows(IllegalStateException.class,
                     () -> service.setRecipePhotoFocus(1L, FOCUS));
        assertDoesNotThrow(() -> service.setRecipePhotoFocus(1L, null));

        assertFalse(soup.getPhoto().hasFocus());
    }

    private Recipe createStewFromSoup(IngredientInfo info) {
        return createStewFromSoup(info, false);
    }

    private Recipe createStewFromSoup(IngredientInfo info, boolean noPhoto) {
        return service.createNewRecipeFrom(1L, recipe(3L), info, noPhoto);
    }

    private Recipe addOwnedBroth() {
        Recipe broth = recipe(2L, BROTH_PHOTO);
        soup.addOwnedSection(broth);
        lenient().when(recipeRepository.searchRecipes(any()))
                .thenReturn(SearchResponseImpl.<Recipe>builder()
                                    .content(List.of(soup))
                                    .build());
        return broth;
    }

    private Recipe recipe(long id, String objectKey) {
        Recipe recipe = recipe(id);
        recipe.setPhoto(new S3File(objectKey, "image/jpeg", 1L));
        storage.put(objectKey);
        return recipe;
    }

    private Recipe recipe(long id) {
        Recipe recipe = new Recipe();
        recipe.setId(id);
        recipe.setOwner(new User());
        return recipe;
    }

    private final class FakeUpload implements ScratchFileDetails {

        private final String filename;

        private FakeUpload(String filename) {
            this.filename = filename;
        }

        @Override
        public String filename() {
            return filename;
        }

        @Override
        public String contentType() {
            return "image/jpeg";
        }

        @Override
        public long size() {
            return 1L;
        }

        @Override
        public void copyTo(String targetFilename) {
            storage.copy(filename, targetFilename);
        }

        @Override
        public void moveTo(String targetFilename) {
            copyTo(targetFilename);
            remove();
        }

        @Override
        public void remove() {
            storage.remove(filename);
        }

    }

}
