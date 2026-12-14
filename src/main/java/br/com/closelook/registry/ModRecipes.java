package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocumentCopyRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, CloseLook.MODID);

    public static final RegistryObject<RecipeSerializer<DocumentCopyRecipe>> DOCUMENT_COPY =
            SERIALIZERS.register("document_copy", () -> new SimpleCraftingRecipeSerializer<>(DocumentCopyRecipe::new));

    public static final RegistryObject<RecipeSerializer<br.com.closelook.book.BookCopyRecipe>> BOOK_COPY =
            SERIALIZERS.register("book_copy", () -> new SimpleCraftingRecipeSerializer<>(br.com.closelook.book.BookCopyRecipe::new));

    public static final RegistryObject<RecipeSerializer<br.com.closelook.document.LetterStyleRecipe>> LETTER_STYLE =
            SERIALIZERS.register("letter_style", () -> new SimpleCraftingRecipeSerializer<>(br.com.closelook.document.LetterStyleRecipe::new));

    public static final RegistryObject<RecipeSerializer<br.com.closelook.document.NapkinDyeRecipe>> NAPKIN_DYE =
            SERIALIZERS.register("napkin_dye", () -> new SimpleCraftingRecipeSerializer<>(br.com.closelook.document.NapkinDyeRecipe::new));

    private ModRecipes() {
    }
}
