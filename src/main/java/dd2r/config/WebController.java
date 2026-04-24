package dd2r.config;

import dd2r.model.ArmorItem;
import dd2r.model.WeaponItem;
import dd2r.service.BungieApiService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class WebController {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private BungieApiService bungieApiService;

    @Autowired
    private CacheManager cacheManager;

    @Value("${bungie.oauth2.client-id:}")
    private String clientId;

    @GetMapping("/")
    public String home(Model model) {
        boolean oauth2Configured = clientId != null && !clientId.isEmpty() &&
                                   applicationContext.containsBean("clientRegistrationRepository");
        model.addAttribute("oauth2Configured", oauth2Configured);

        if (!oauth2Configured) {
            model.addAttribute("errorMessage", "OAuth2 is not configured. Please set BUNGIE_CLIENT_ID, BUNGIE_CLIENT_SECRET, and BUNGIE_API_KEY environment variables.");
        }

        return "auth-login";
    }

    @GetMapping("/dashboard")
    public String dashboard() {
        return "redirect:/dashboard/home";
    }

    @GetMapping("/dashboard/home")
    public String homePage(@AuthenticationPrincipal OAuth2User principal, Model model) {
        if (principal != null) {
            model.addAttribute("username", principal.getAttribute("displayName"));
            model.addAttribute("membershipId", principal.getAttribute("membershipId"));
        }
        return "home-page";
    }

    @GetMapping("/dashboard/inventory-page")
    public String inventoryPage(@AuthenticationPrincipal OAuth2User principal,
                               @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient,
                               @RequestParam(required = false) String character,
                               @RequestParam(required = false) String weaponType,
                               @RequestParam(required = false) String damageType,
                               @RequestParam(required = false) String armorSlot,
                               Model model) {
        if (principal != null) {
            // Get Bungie membership info
            model.addAttribute("username", principal.getAttribute("displayName"));
            model.addAttribute("membershipId", principal.getAttribute("membershipId"));
            model.addAttribute("authorities", principal.getAuthorities());

            String accessToken = authorizedClient.getAccessToken().getTokenValue();

            // Get all characters to determine which one to display
            Map<String, Object> charactersData = bungieApiService.getCharacters(principal, accessToken);
            String selectedCharacterClass = character;
            String currentCharacterId = null;

            // If no character specified, use the first one
            if (selectedCharacterClass == null && !charactersData.isEmpty()) {
                Map.Entry<String, Object> firstChar = charactersData.entrySet().iterator().next();
                Map<String, Object> charInfo = (Map<String, Object>) firstChar.getValue();
                selectedCharacterClass = (String) charInfo.get("className");
                currentCharacterId = firstChar.getKey();
            } else if (selectedCharacterClass != null) {
                // Find the character ID for the selected class
                for (Map.Entry<String, Object> entry : charactersData.entrySet()) {
                    Map<String, Object> charInfo = (Map<String, Object>) entry.getValue();
                    if (selectedCharacterClass.equalsIgnoreCase((String) charInfo.get("className"))) {
                        currentCharacterId = entry.getKey();
                        break;
                    }
                }
            }

            // Default to warlock if somehow we couldn't find a character
            if (selectedCharacterClass == null) {
                selectedCharacterClass = "Warlock";
            }

            // Fetch all weapons for selected character from Bungie API
            List<WeaponItem> characterWeapons = bungieApiService.getCharacterWeapons(principal, accessToken, selectedCharacterClass.toLowerCase());

            // Apply weapon filters
            if (weaponType != null && !weaponType.isEmpty() && !weaponType.equals("all")) {
                characterWeapons = characterWeapons.stream()
                        .filter(w -> w.getWeaponType() != null && w.getWeaponType().name().equals(weaponType))
                        .collect(Collectors.toList());
            }

            if (damageType != null && !damageType.isEmpty() && !damageType.equals("all")) {
                characterWeapons = characterWeapons.stream()
                        .filter(w -> w.getDamageType() != null && w.getDamageType().name().equals(damageType))
                        .collect(Collectors.toList());
            }

            // Separate equipped and inventory weapons
            List<WeaponItem> equippedWeapons = characterWeapons.stream()
                    .filter(WeaponItem::isEquipped)
                    .collect(Collectors.toList());

            List<WeaponItem> inventoryWeapons = characterWeapons.stream()
                    .filter(item -> !item.isEquipped())
                    .collect(Collectors.toList());

            // Group equipped weapons by slot
            Map<WeaponItem.WeaponSlot, List<WeaponItem>> equippedBySlot = equippedWeapons.stream()
                    .collect(Collectors.groupingBy(WeaponItem::getSlot));

            // Group inventory weapons by slot
            Map<WeaponItem.WeaponSlot, List<WeaponItem>> inventoryBySlot = inventoryWeapons.stream()
                    .collect(Collectors.groupingBy(WeaponItem::getSlot));

            model.addAttribute("equippedKinetic", equippedBySlot.getOrDefault(WeaponItem.WeaponSlot.KINETIC, List.of()));
            model.addAttribute("equippedEnergy", equippedBySlot.getOrDefault(WeaponItem.WeaponSlot.ENERGY, List.of()));
            model.addAttribute("equippedPower", equippedBySlot.getOrDefault(WeaponItem.WeaponSlot.POWER, List.of()));

            model.addAttribute("inventoryKinetic", inventoryBySlot.getOrDefault(WeaponItem.WeaponSlot.KINETIC, List.of()));
            model.addAttribute("inventoryEnergy", inventoryBySlot.getOrDefault(WeaponItem.WeaponSlot.ENERGY, List.of()));
            model.addAttribute("inventoryPower", inventoryBySlot.getOrDefault(WeaponItem.WeaponSlot.POWER, List.of()));

            // Fetch armor items
            List<ArmorItem> characterArmor = bungieApiService.getCharacterArmorItems(principal, accessToken, selectedCharacterClass.toLowerCase());

            // Apply armor filters
            if (armorSlot != null && !armorSlot.isEmpty() && !armorSlot.equals("all")) {
                characterArmor = characterArmor.stream()
                        .filter(a -> a.getSlot() != null && a.getSlot().name().equals(armorSlot))
                        .collect(Collectors.toList());
            }

            // Separate equipped and inventory armor
            List<ArmorItem> equippedArmor = characterArmor.stream()
                    .filter(ArmorItem::isEquipped)
                    .collect(Collectors.toList());

            List<ArmorItem> inventoryArmor = characterArmor.stream()
                    .filter(item -> !item.isEquipped())
                    .collect(Collectors.toList());

            // Group equipped armor by slot
            Map<ArmorItem.ArmorSlot, List<ArmorItem>> equippedArmorBySlot = equippedArmor.stream()
                    .collect(Collectors.groupingBy(ArmorItem::getSlot));

            // Group inventory armor by slot
            Map<ArmorItem.ArmorSlot, List<ArmorItem>> inventoryArmorBySlot = inventoryArmor.stream()
                    .collect(Collectors.groupingBy(ArmorItem::getSlot));

            model.addAttribute("equippedHelmet", equippedArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.HELMET, List.of()));
            model.addAttribute("equippedGauntlets", equippedArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.GAUNTLETS, List.of()));
            model.addAttribute("equippedChest", equippedArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.CHEST, List.of()));
            model.addAttribute("equippedLegs", equippedArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.LEGS, List.of()));
            model.addAttribute("equippedClassItem", equippedArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.CLASS_ITEM, List.of()));

            model.addAttribute("inventoryHelmets", inventoryArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.HELMET, List.of()));
            model.addAttribute("inventoryGauntlets", inventoryArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.GAUNTLETS, List.of()));
            model.addAttribute("inventoryChests", inventoryArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.CHEST, List.of()));
            model.addAttribute("inventoryLegs", inventoryArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.LEGS, List.of()));
            model.addAttribute("inventoryClassItems", inventoryArmorBySlot.getOrDefault(ArmorItem.ArmorSlot.CLASS_ITEM, List.of()));

            model.addAttribute("characterClass", selectedCharacterClass);
            model.addAttribute("currentCharacterId", currentCharacterId);
            model.addAttribute("selectedCharacter", selectedCharacterClass);

            // Filter values for the UI
            model.addAttribute("selectedWeaponType", weaponType != null ? weaponType : "all");
            model.addAttribute("selectedDamageType", damageType != null ? damageType : "all");
            model.addAttribute("selectedArmorSlot", armorSlot != null ? armorSlot : "all");

            // Available filter options
            model.addAttribute("weaponTypes", WeaponItem.WeaponType.values());
            model.addAttribute("damageTypes", WeaponItem.DamageType.values());
            model.addAttribute("armorSlots", ArmorItem.ArmorSlot.values());
        }
        return "inventory-page";
    }

    @PostMapping("/dashboard/inventory-page/refresh")
    public String refreshInventoryPage(@AuthenticationPrincipal OAuth2User principal,
                                      RedirectAttributes redirectAttributes) {
        // Clear all caches
        for (String name : new String[]{"rawProfile", "characterWeapons", "characterArmor", "itemDefinitions"}) {
            if (cacheManager.getCache(name) != null) cacheManager.getCache(name).clear();
        }

        redirectAttributes.addFlashAttribute("message", "Cache cleared! Inventory data has been refreshed.");
        return "redirect:/dashboard/inventory-page";
    }

    @GetMapping("/dashboard/vault-page-virtual")
    public String vaultPageVirtual(@AuthenticationPrincipal OAuth2User principal,
                                   Model model) {
        if (principal != null) {
            // Get Bungie membership info
            model.addAttribute("username", principal.getAttribute("displayName"));
            model.addAttribute("membershipId", principal.getAttribute("membershipId"));
            model.addAttribute("authorities", principal.getAuthorities());
        }
        return "vault-page-virtual";
    }

    @GetMapping("/dashboard/loadout-page")
    public String loadoutPage(@AuthenticationPrincipal OAuth2User principal,
                              Model model) {
        if (principal != null) {
            // Get Bungie membership info
            model.addAttribute("username", principal.getAttribute("displayName"));
            model.addAttribute("membershipId", principal.getAttribute("membershipId"));
            model.addAttribute("authorities", principal.getAuthorities());
            model.addAttribute("characterClass", "Warlock"); // Default character class
        }
        return "loadout-page";
    }

    @GetMapping("/api/profile/complete")
    @org.springframework.web.bind.annotation.ResponseBody
    public Map<String, Object> getCompleteProfile(@AuthenticationPrincipal OAuth2User principal,
                                                   @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient) {
        if (principal != null) {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            return bungieApiService.getCompleteProfile(principal, accessToken);
        }
        return Map.of();
    }

    @GetMapping("/api/characters")
    @org.springframework.web.bind.annotation.ResponseBody
    public Map<String, Object> getCharacters(@AuthenticationPrincipal OAuth2User principal,
                                            @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient) {
        if (principal != null) {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            return bungieApiService.getCharacters(principal, accessToken);
        }
        return Map.of();
    }

    @GetMapping("/api/vault/weapons")
    @org.springframework.web.bind.annotation.ResponseBody
    public List<WeaponItem> getVaultWeapons(@AuthenticationPrincipal OAuth2User principal,
                                            @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient) {
        if (principal != null) {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            return bungieApiService.getVaultWeapons(principal, accessToken);
        }
        return List.of();
    }

    @GetMapping("/api/vault/armor")
    @org.springframework.web.bind.annotation.ResponseBody
    public List<ArmorItem> getVaultArmor(@AuthenticationPrincipal OAuth2User principal,
                                        @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient) {
        if (principal != null) {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            return bungieApiService.getVaultArmor(principal, accessToken);
        }
        return List.of();
    }

    @GetMapping("/api/character/{characterId}/weapons")
    @org.springframework.web.bind.annotation.ResponseBody
    public List<WeaponItem> getCharacterWeapons(@AuthenticationPrincipal OAuth2User principal,
                                                @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient,
                                                @PathVariable String characterId) {
        if (principal != null) {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            // Get character info to find class name
            Map<String, Object> characters = bungieApiService.getCharacters(principal, accessToken);
            if (characters.containsKey(characterId)) {
                Map<String, Object> charInfo = (Map<String, Object>) characters.get(characterId);
                String className = (String) charInfo.get("className");
                return bungieApiService.getCharacterWeapons(principal, accessToken, className.toLowerCase());
            }
        }
        return List.of();
    }

    @GetMapping("/api/character/{characterId}/armor")
    @org.springframework.web.bind.annotation.ResponseBody
    public List<ArmorItem> getCharacterArmor(@AuthenticationPrincipal OAuth2User principal,
                                            @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient,
                                            @PathVariable String characterId) {
        if (principal != null) {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            // Get character info to find class name
            Map<String, Object> characters = bungieApiService.getCharacters(principal, accessToken);
            if (characters.containsKey(characterId)) {
                Map<String, Object> charInfo = (Map<String, Object>) characters.get(characterId);
                String className = (String) charInfo.get("className");
                return bungieApiService.getCharacterArmorItems(principal, accessToken, className.toLowerCase());
            }
        }
        return List.of();
    }

    @PostMapping("/api/transfer-item")
    @org.springframework.web.bind.annotation.ResponseBody
    public Map<String, Object> transferItem(@AuthenticationPrincipal OAuth2User principal,
                                           @RegisteredOAuth2AuthorizedClient("bungie") OAuth2AuthorizedClient authorizedClient,
                                           @RequestParam long itemInstanceId,
                                           @RequestParam long itemHash,
                                           @RequestParam boolean transferToVault,
                                           @RequestParam String characterId) {
        if (principal != null) {
            String accessToken = authorizedClient.getAccessToken().getTokenValue();
            boolean success = bungieApiService.transferItem(principal, accessToken, itemInstanceId,
                    itemHash, transferToVault, characterId);

            if (success) {
                // Clear all item-related caches after successful transfer
                for (String name : new String[]{"rawProfile", "vaultItems", "vaultWeapons", "vaultArmor",
                        "vaultItemsList", "characterArmor", "characterWeapons"}) {
                    if (cacheManager.getCache(name) != null) cacheManager.getCache(name).clear();
                }
            }

            return Map.of("success", success);
        }
        return Map.of("success", false, "error", "Not authenticated");
    }
}