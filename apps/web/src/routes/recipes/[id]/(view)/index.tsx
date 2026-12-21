import { IconChefHat } from "@/components/icons";
import { iconButtonVariants } from "@/components/m3/icon-button";
import { useRecipeView } from "@/components/recipe/view/context";
import { RecipeList } from "@/components/recipe/view/recipe-list";
import { paths } from "@/paths";

export default function RecipeListPage() {
  const view = useRecipeView();
  return (
    <RecipeList
      draft={view.draft()}
      cooks={view.cooks()}
      catalog={view.catalog}
      meal={{
        get rootId() {
          return view.detail().id;
        },
        get related() {
          return view.detail().related;
        },
        get links() {
          return view.detail().links;
        },
        get make() {
          return view.make();
        },
        setMade: view.setMade,
        get meal() {
          return view.meal();
        },
        setInMeal: view.setInMeal,
      }}
      stepAction={(node) => (
        <a
          href={paths.recipes(view.recipeId())(node.key)}
          aria-label={`Cook ${node.title}`}
          title="Cook this step"
          class={iconButtonVariants({ variant: "tonal", size: "xs" })}
        >
          <IconChefHat aria-hidden="true" />
        </a>
      )}
    />
  );
}
