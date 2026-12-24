package com.zonlong.beloong.client.tutorial;

import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonAltarScreen;
import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.dragon_editor.DragonEditorScreen;
import by.dragonsurvivalteam.dragonsurvival.client.gui.widgets.buttons.AltarTypeButton;
import by.dragonsurvivalteam.dragonsurvival.server.containers.DragonContainer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** JEI 19.64.0.455 exposes recipe transfer through its API, but not the screen pixels of the
 * search field, virtual ingredient slots or transfer icon. Bind these on demand only in the tutorial. */
final class JeiScreenGuide {
    private static final ResourceLocation AETHER = ResourceLocation.parse("dragonsurvival:aether_dragon");
    private static final ResourceLocation SHIELD = ResourceLocation.withDefaultNamespace("shield");
    private static final ClassValue<Map<String,AccessibleObject>> MEMBERS = new ClassValue<>() {
        @Override protected Map<String,AccessibleObject> computeValue(Class<?> type) { return new HashMap<>(); }
    };

    static GuideFrame transformation(Screen screen) {
        if (screen instanceof DragonEditorScreen) return new GuideFrame("editor");
        if (!(screen instanceof DragonAltarScreen)) return null;
        GuideFrame frame = new GuideFrame("altar");
        for (var child : screen.children()) {
            if (child instanceof AltarTypeButton button && button.visible && button.speciesEntry != null
                    && button.speciesEntry.species().unwrapKey().map(k -> AETHER.equals(k.location())).orElse(false)) {
                frame.focus(GuideBox.at(button.getX(),button.getY(),button.getWidth(),button.getHeight()));
                break;
            }
        }
        return frame;
    }

    static GuideFrame locate(Screen screen) throws ReflectiveOperationException {
        if (screen.getClass().getName().equals("mezz.jei.gui.recipes.RecipesGui")) return transfer(screen);
        if (!(screen instanceof AbstractContainerScreen<?> playerScreen)
                || !(playerScreen.getMenu() instanceof DragonContainer menu)) return null;
        for (var slot : menu.slots) {
            if (slot.container == menu.craftResult && slot.getItem().is(Items.SHIELD)) {
                return new GuideFrame("take").focus(GuideBox.at(
                        playerScreen.getGuiLeft()+slot.x-1, playerScreen.getGuiTop()+slot.y-1,18,18));
            }
        }
        var runtime = (Optional<?>) read(Class.forName("mezz.jei.common.Internal"),"getOptionalJeiRuntime",true);
        if (runtime.isEmpty()) return new GuideFrame("craft_manual");
        var overlay = call(runtime.get(),"getIngredientListOverlay");
        if (!Boolean.TRUE.equals(call(overlay,"isListDisplayed"))) return new GuideFrame("craft_manual");
        Object contents = field(overlay,"contents");
        GuideBox grid = area(call(contents,"getIngredientGridArea"));
        for (Object slot : (List<?>) call(contents,"getAllSlots")) {
            if (Boolean.TRUE.equals(call(slot,"isBlocked"))) continue;
            var element = (Optional<?>) call(slot,"getOptionalElement");
            if (element.isEmpty()) continue;
            Object ingredient = call(call(element.get(),"getTypedIngredient"),"getIngredient");
            if (ingredient instanceof ItemStack stack && stack.is(Items.SHIELD)
                    && Boolean.TRUE.equals(call(element.get(),"isVisible"))) {
                // Smooth scrolling can leave a partial ingredient row outside JEI's scissor.
                GuideBox box = area(call(slot,"getRenderArea"));
                if (grid.contains(box.cx(),box.cy())) return new GuideFrame("recipe").focus(box.clip(grid));
            }
        }
        GuideFrame frame = new GuideFrame("search");
        frame.shade = 0;
        return frame.focus(area(call(field(overlay,"searchField"),"getArea")));
    }

    private static GuideFrame transfer(Screen screen) throws ReflectiveOperationException {
        GuideFrame frame = new GuideFrame("recipe_back");
        Object layouts = field(screen,"layouts");
        // RecipeGuiLayouts uses a null viewport for pages without a scrolling layout.
        Object scrollArea = field(layouts,"viewport");
        GuideBox canvas = GuideBox.at(0,0,screen.width,screen.height);
        GuideBox viewport = scrollArea == null ? canvas : area(scrollArea).clip(canvas);
        for (Object entry : (List<?>) field(layouts,"recipeLayoutsWithButtons")) {
            Object recipe = call(call(entry,"getRecipeLayout"),"getRecipe");
            if (!(recipe instanceof RecipeHolder<?> holder) || !SHIELD.equals(holder.id())) continue;
            frame.message = "craft_manual";
            if (entry.getClass().getName().equals("mezz.jei.gui.recipes.RecipeLayoutWithButtonsErrored")) continue;
            var transfer = field(entry,"transferButton");
            // JEI leaves the + visible for USER_FACING errors, but disables clicks.
            Object error = call(transfer,"getRecipeTransferError");
            if (error != null && !Boolean.TRUE.equals(field(call(error,"getType"),"allowsTransfer"))) continue;
            for (Object button : (List<?>) field(entry,"buttons")) {
                if (field(button,"controller") != transfer || !Boolean.TRUE.equals(call(button,"isVisible"))) continue;
                GuideBox box = area(call(button,"getArea"));
                if (!viewport.contains(box.cx(),box.cy())) continue;
                frame.arrow = true;
                frame.message = "transfer";
                return frame.focus(box.clip(viewport));
            }
        }
        return frame;
    }

    private static GuideBox area(Object rect) throws ReflectiveOperationException {
        return GuideBox.at((int)call(rect,"getX"),(int)call(rect,"getY"),
                (int)call(rect,"getWidth"),(int)call(rect,"getHeight"));
    }

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        return read(target,name,true);
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        return read(target,name,false);
    }

    private static Object read(Object target, String name, boolean method) throws ReflectiveOperationException {
        Class<?> type = target instanceof Class<?> c ? c : target.getClass();
        Map<String,AccessibleObject> members = MEMBERS.get(type);
        AccessibleObject member = members.get(name);
        if (member == null) {
            member = method ? type.getMethod(name) : type.getDeclaredField(name);
            if (!member.trySetAccessible()) throw new IllegalAccessException(type.getName()+"."+name);
            members.put(name,member);
        }
        return member instanceof Field f ? f.get(target) : ((Method)member).invoke(target);
    }

    private JeiScreenGuide() {}
}
