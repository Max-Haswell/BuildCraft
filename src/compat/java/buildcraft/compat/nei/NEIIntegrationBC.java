package buildcraft.compat.nei;

import java.util.Collection;

import buildcraft.api.recipes.IFlexibleRecipe;
import buildcraft.api.recipes.IFlexibleRecipeViewable;
import buildcraft.compat.CompatModuleNEI;

public class NEIIntegrationBC {

    protected static boolean isValid(IFlexibleRecipeViewable recipe) {
        if (recipe.getOutput() == null) {
            return false;
        }

        if (CompatModuleNEI.disableFacadeNEI && ((IFlexibleRecipe) recipe).getId().startsWith("buildcraft:facade")) {
            return false;
        }

        // TODO gamerforEA code start
        Collection<Object> inputs = recipe.getInputs();

        if (inputs.isEmpty()) {
            return false;
        }
        // TODO gamerforEA code end

        for (Object o : inputs) {
            if (o == null) {
                return false;
            }
        }

        return true;
    }
}
