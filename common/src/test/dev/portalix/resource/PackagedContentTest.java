package dev.portalix.resource;

import static dev.portalix.resource.ModAssetLoader.*;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.portalix.item.PortalGunVariant;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PackagedContentTest {
  private static final String ASSETS = "/assets/portalix/";

  @Test void everyGunHasAnUnambiguousRecipeModelAndDisplayName() {
    var ids = new HashSet<String>();
    var upgrades = new HashSet<List<String>>();
    var english = json(ASSETS + "lang/en_us.json");
    var russian = json(ASSETS + "lang/ru_ru.json");
    for (var variant : PortalGunVariant.values()) {
      String item = variant.itemId().getPath();
      assertTrue(ids.add("portalix:" + item));
      String key = "item.portalix." + item;
      for (var lang : List.of(english, russian)) {
        assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), key);
      }
      var recipe = json("/data/portalix/recipe/" + item + ".json");
      var result = recipe.getAsJsonObject("result");
      assertEquals("portalix:" + item, result.get("id").getAsString());
      assertEquals(1, result.get("count").getAsInt());
      if (variant == PortalGunVariant.STANDARD) {
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        assertEquals(Set.of("C", "K", "H", "S", "B"), recipe.getAsJsonObject("key").keySet());
      } else {
        assertEquals("portalix:gun_upgrade", recipe.get("type").getAsString());
        var ingredients = recipe.getAsJsonArray("ingredients").asList().stream()
            .map(PackagedContentTest::ingredient)
            .sorted().toList();
        assertEquals(1L, ingredients.stream().filter("#portalix:portal_guns"::equals).count(), item);
        assertTrue(upgrades.add(ingredients), "Duplicate shapeless recipe for " + item);
      }
      if ("1.21.1".equals(System.getProperty("portalix.mc"))) {
        assertEquals("portalix:item/portal_gun_model", json(ASSETS + "models/item/" + item + ".json").get("parent").getAsString());
      } else {
        JsonObject model = json(ASSETS + "items/" + item + ".json");
        assertEquals("portalix:item/portal_gun_model", model.getAsJsonObject("model").get("model").getAsString());
        assertFalse(model.get("hand_animation_on_swap").getAsBoolean());
      }
    }
    var tag = json("/data/portalix/tags/item/portal_guns.json");
    assertEquals(ids, tag.getAsJsonArray("values").asList().stream()
        .map(JsonElement::getAsString).collect(Collectors.toSet()));
  }

  @Test void potatosIsAnAttachmentForEveryPortalGun() {
    var recipe = json("/data/portalix/recipe/potato_portal_gun.json");
    assertEquals("portalix:gun_upgrade", recipe.get("type").getAsString());
    assertEquals(List.of("#portalix:portal_guns", "portalix:potatos"),
        recipe.getAsJsonArray("ingredients").asList().stream().map(PackagedContentTest::ingredient).sorted().toList());
    var result = recipe.getAsJsonObject("result");
    assertEquals("portalix:portal_gun", result.get("id").getAsString());
    assertTrue(result.getAsJsonObject("components").has("portalix:potatos"));
  }

  private static String ingredient(JsonElement value) {
    if (!value.isJsonObject()) return value.getAsString();
    var entry = value.getAsJsonObject();
    return entry.has("tag") ? "#" + entry.get("tag").getAsString() : entry.get("item").getAsString();
  }

  @Test void everySoundReferencesPlayableOggDataAndLocalizedSubtitles() throws IOException {
    var sounds = json(ASSETS + "sounds.json");
    var english = json(ASSETS + "lang/en_us.json");
    var russian = json(ASSETS + "lang/ru_ru.json");
    assertTrue(sounds.keySet().containsAll(List.of("fire_blue", "fire_orange", "hold", "release")));
    for (var entry : sounds.entrySet()) {
      var event = entry.getValue().getAsJsonObject();
      if (event.has("subtitle")) {
        var key = event.get("subtitle").getAsString();
        assertTrue(english.has(key) && russian.has(key), key);
      }
      var samples = event.getAsJsonArray("sounds");
      assertFalse(samples.isEmpty(), entry.getKey());
      for (var sample : samples) {
        var file = sample.isJsonObject() ? sample.getAsJsonObject().get("name").getAsString() : sample.getAsString();
        assertTrue(file.startsWith("portalix:"), file);
        try (var in = open(ASSETS + "sounds/" + file.substring("portalix:".length()) + ".ogg")) {
          assertArrayEquals(new byte[] {'O','g','g','S'}, in.readNBytes(4), file);
          assertEquals(100, in.readNBytes(100).length, file);
        }
      }
    }
  }
}
