package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.character.CharacterServicesAccess;
import com.dbzlegacy.adaptivedifficulty.character.CharacterServicesConfig;
import com.dbzlegacy.adaptivedifficulty.character.CharacterServicesSystem;
import com.dbzlegacy.adaptivedifficulty.character.CosmeticBodyPartService;
import com.dbzlegacy.adaptivedifficulty.character.CosmeticHeadBoneService;
import com.dbzlegacy.adaptivedifficulty.character.HeadPartPieces;
import com.dbzlegacy.adaptivedifficulty.gui.CharacterServicesGuiApi;
import com.dbzlegacy.adaptivedifficulty.gui.RivalGuiApi;
import com.dbzlegacy.adaptivedifficulty.progression.race.AndroidConversion;
import com.dbzlegacy.adaptivedifficulty.quest.SagaResetConfig;
import com.dbzlegacy.adaptivedifficulty.quest.SagaResetService;
import com.dbzlegacy.adaptivedifficulty.quest.SagaResetService.Offer;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Character Services - Home / Looks / Story (4.7.84, C-2). Home: race, class and Android. Looks: Model and colors,
 * Body parts, Part colors, Change skin (and Preview forms for staff). Story: saga reset. The old Saga and Android
 * page ids still open (Android folds into Home).
 */
public final class UltraCharacterScreens {
    private static final int ANDROID_PICK_PER_PAGE = 20;

    private UltraCharacterScreens() {}

    public static void open(ServerPlayer player, String page) {
        if (player == null) {
            return;
        }
        String p = page == null || page.isBlank() ? "main" : page.trim();
        String lower = p.toLowerCase(Locale.ROOT);
        if (lower.startsWith("saga_confirm:")) {
            openSagaConfirm(player, p.substring("saga_confirm:".length()).trim());
            return;
        }
        if (lower.startsWith("race_confirm:")) {
            openRaceConfirm(player, p.substring("race_confirm:".length()).trim());
            return;
        }
        if (lower.startsWith("class_confirm:")) {
            openClassConfirm(player, p.substring("class_confirm:".length()).trim());
            return;
        }
        if (lower.startsWith("clear_ask:")) {
            openClearPartsAsk(player, lower.substring("clear_ask:".length()));
            return;
        }
        if (lower.startsWith("bone_ask:")) {
            openUnlockAsk(player, false, p.substring("bone_ask:".length()));
            return;
        }
        if (lower.startsWith("part_ask:")) {
            openUnlockAsk(player, true, p.substring("part_ask:".length()));
            return;
        }
        if (lower.startsWith("bones:") || "bones".equals(lower)) {
            openBones(player, parseBonePage(lower));
            return;
        }
        if (lower.startsWith("bodyparts:") || "bodyparts".equals(lower)) {
            openBodyParts(player, parseBodyPartPage(lower), parseBodyPartFilter(lower));
            return;
        }
        if (lower.startsWith(PAGE_FORM_PREVIEW)) {
            openFormPreview(player, parseFormPreviewIndex(lower));
            return;
        }
        if (lower.startsWith(PAGE_FIND)) {
            openBodyPartFind(player, parseFindPage(lower));
            return;
        }
        if (lower.startsWith("bodycolors") || "bodycolors".equals(lower)) {
            openBodyColors(player, lower);
            return;
        }
        if (isStaffAndroidPage(lower)) {
            if (!staffMayEditOthers(player)) {
                openHome(player);
                return;
            }
            if (lower.startsWith("android_confirm:")) {
                openAndroidConfirm(player, p.substring("android_confirm:".length()).trim());
                return;
            }
            if (lower.startsWith("android_target:")) {
                openAndroidTarget(player, p.substring("android_target:".length()).trim());
                return;
            }
            openAndroidStaff(player, parseStaffListPage(p));
            return;
        }
        if (lower.startsWith("race:") || "race".equals(lower)) {
            openRace(player, parseRaceListPage(lower));
            return;
        }
        if (lower.startsWith("class:") || "class".equals(lower)) {
            openClass(player, parseListPage(lower, "class"));
            return;
        }
        if (lower.startsWith("reset:")
                || lower.startsWith("saga:")
                || "reset".equals(lower)
                || "saga".equals(lower)
                || "sagareset".equals(lower)
                || "saga_reset".equals(lower)
                || "story".equals(lower)) {
            openSagaReset(player, parseListPage(lower, "reset", "saga", "sagareset", "saga_reset", "story"));
            return;
        }
        switch (lower) {
            // 4.7.84 (C-2): the Android tab folded into Home; its old page ids open Home.
            case "android_remove", "android", "androidremove", "remove_android" -> openHome(player);
            case PAGE_ANDROID_REMOVE_CONFIRM -> openAndroidRemoveConfirm(player);
            case "android_convert_confirm" -> openAndroidConvertConfirm(player);
            // 4.7.84 (C-4): Change skin is one page; the old confirm page id opens it.
            case "reskin", "reskin_confirm" -> openReskin(player);
            case PAGE_LOOKS, "look" -> openLooks(player);
            default -> openHome(player);
        }
    }

    private static UltraScreenSpec base(ServerPlayer player, String page, String tab, boolean preview) {
        // y=60 sits below the tab button row (TAB_ROW_Y + BTN_H); y=36 clipped the head.
        UltraScreenSpec spec = UltraScreenSpec.of("character")
                .fitMenu()
                .title("Character Services")
                .page(page)
                .activeTab(tab)
                // Exact short labels only (no section-sign/color prefixes). 4.7.84 (C-2): Home / Looks / Story.
                .tabs("home|Home", PAGE_LOOKS + "|Looks", "story|Story")
                .lineGap(2)
                .bodyPad(4);
        // Preview on Home and Looks - not on the Story list.
        if (preview) {
            standardModel(spec, player);
        }
        return spec;
    }

    /** Subpage: no tab row — dual footer (Back + Main menu). */
    private static UltraScreenSpec sub(ServerPlayer player, String page, boolean preview) {
        UltraScreenSpec spec = UltraScreenSpec.of("character")
                .fitMenu()
                .title("Character Services")
                .page(page)
                .lineGap(2)
                .bodyPad(4);
        // Preview only on model customize (bones). Race/class/reskin stay text-only.
        if (preview) {
            standardModel(spec, player);
        }
        return spec;
    }

    /**
     * The player's model in the standard box (248, 60, 86, 120). Scale 0.9, or smaller when the
     * worn form is drawn bigger than the box (4.7.49, {@link ModelPreview#fitScale}).
     */
    private static void standardModel(UltraScreenSpec spec, ServerPlayer player) {
        ModelPreview.Box box = ModelPreview.STANDARD;
        spec.playerModel(player, box.x(), box.y(), box.w(), box.h(),
                ModelPreview.wornScale(PlayerModelParts.renderTarget(player), ModelPreview.menuBox(box), ModelPreview.BASE_SCALE),
                ModelPreview.rotate(player));
    }


    /** Looks tab page id (4.7.84, C-2). */
    static final String PAGE_LOOKS = "looks";
    /** Remove Android ask page (4.7.84, C-8): Remove Android no longer runs from the button itself. */
    static final String PAGE_ANDROID_REMOVE_CONFIRM = "android_remove_confirm";

    /**
     * Home (4.7.84, C-1/C-2): a short picker. One status row (race, class, what you wear), a reason line only for a
     * destination you can't use right now, the Healing line, then Change race, Change class and Android. A destination
     * you can't use stays on the page, dim, with its reason above.
     */
    private static void openHome(ServerPlayer player) {
        Map<String, String> ph = CharacterServicesGuiApi.placeholders(player);
        CharacterServicesConfig cfg = CharacterServicesConfig.get();
        String raceBlock = blockReason(cfg.enabled && cfg.raceChange.enabled,
                "true".equals(ph.get("can_race_change")),
                CharacterServicesSystem.cooldownWait(player, "race"));
        String classBlock = blockReason(cfg.enabled && cfg.classChange.enabled,
                "true".equals(ph.get("can_class_change")),
                CharacterServicesSystem.cooldownWait(player, "class"));
        AndroidConversion.Eligibility android = AndroidConversion.eligibility(player);
        String androidBlock = androidBlock(android);

        UltraScreenSpec spec = base(player, "main", "home", true)
                .line(UltraStyle.VALUE + statusRow(ph, CosmeticBodyPartService.equippedParts(player).size()));
        blockLine(spec, "Change race", raceBlock);
        blockLine(spec, "Change class", classBlock);
        blockLine(spec, "Android", androidBlock);
        // 4.7.84 (C-10): Healing stays on Home, in plain words.
        String healing = shortHealing(com.dbzlegacy.adaptivedifficulty.kube.hotpath.HealCap.summary(player));
        if (healing != null) {
            spec.labelValue("Healing:", healing);
        }
        spec.buttonsAfterLines();
        ModelPreview.rotateButton(spec, player, "main");

        indexButton(spec, true, "page:race:0", "Change race", raceBlock,
                CharacterServicesSystem.cooldownWait(player, "race"));
        indexButton(spec, false, "page:class:0", "Change class", classBlock,
                CharacterServicesSystem.cooldownWait(player, "class"));
        spec.rowGap();
        placeAndroidButton(spec, android);
        if (staffMayEditOthers(player) && cfg.enabled) {
            spec.buttonRight("page:android_staff", UltraStyle.LABEL + "Convert another player", UltraStyle.STYLE_NORMAL);
        }
        spec.rowGap();
        spec.back();
        spec.send(player);
    }

    /**
     * Looks (4.7.84, C-2): every way to change how you look, one tap from the tab. A destination you can't use
     * stays dim with its reason above.
     */
    private static void openLooks(ServerPlayer player) {
        Map<String, String> ph = CharacterServicesGuiApi.placeholders(player);
        CharacterServicesConfig cfg = CharacterServicesConfig.get();
        boolean monkeyFormModel = "true".equals(ph.get("head_bones_form_model_blocked"));
        String bonesBlock = monkeyFormModel
                ? "Not available for Monkey - this race uses a form model."
                : blockReason(cfg.enabled && cfg.headBoneShop.enabled,
                        "true".equals(ph.get("can_head_bones")), "");
        String partsBlock = blockReason(cfg.enabled && cfg.bodyPartShop.enabled,
                CharacterServicesAccess.canBodyPartShop(player), "");
        String reskinBlock = blockReason(cfg.enabled && cfg.reskin.enabled,
                "true".equals(ph.get("can_reskin")),
                CharacterServicesSystem.cooldownWait(player, "reskin"));
        // 4.7.55: Preview forms is a staff tool; players do not get its line or its button.
        boolean formsShown = staffMayPreviewForms(player);
        String formsBlock = ModelPreview.raceForms(player).isEmpty() ? "Make your character first." : "";

        UltraScreenSpec spec = base(player, PAGE_LOOKS, PAGE_LOOKS, true)
                .line(UltraStyle.LABEL + "Change how you look. Race, class and stats stay the same.");
        blockLine(spec, "Model and colors", bonesBlock);
        blockLine(spec, "Body parts", partsBlock);
        blockLine(spec, "Change skin", reskinBlock);
        if (formsShown) {
            blockLine(spec, "Preview forms", formsBlock);
        }
        spec.buttonsAfterLines();
        ModelPreview.rotateButton(spec, player, PAGE_LOOKS);
        indexButton(spec, true, "page:bones:0", "Model and colors", bonesBlock, "");
        indexButton(spec, false, "page:bodyparts:0", "Body parts", partsBlock, "");
        spec.rowGap();
        indexButton(spec, true, "page:bodycolors", "Part colors", partsBlock, "");
        indexButton(spec, false, "page:reskin", "Change skin", reskinBlock,
                CharacterServicesSystem.cooldownWait(player, "reskin"));
        spec.rowGap();
        if (formsShown) {
            indexButton(spec, true, "page:" + PAGE_FORM_PREVIEW + ":0", "Preview forms", formsBlock, "");
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /** A reason line for a destination the player can't use right now; nothing when it is open. */
    private static void blockLine(UltraScreenSpec spec, String name, String block) {
        if (block != null && !block.isBlank()) {
            spec.line(indexLine(name, "", block));
        }
    }

    /** {@code Saiyan - Warrior - wearing Hair, no body parts} (4.7.84, C-1). */
    static String statusRow(Map<String, String> ph, int bodyParts) {
        String race = ph.getOrDefault("current_race", "");
        String cls = ph.getOrDefault("current_class", "");
        String bone = ph.getOrDefault("active_head_bone", "");
        boolean noRace = race.isBlank() || "?".equals(race);
        boolean noClass = cls.isBlank() || "?".equals(cls) || "Not set".equalsIgnoreCase(cls);
        boolean noHead = bone.isBlank() || "-".equals(bone) || "none".equalsIgnoreCase(bone);
        return (noRace ? "No race yet" : race)
                + " - " + (noClass ? "no class yet" : cls)
                + " - " + (noHead ? "no head parts" : "wearing " + UltraStyle.plain(bone))
                + ", " + (bodyParts <= 0 ? "no body parts" : bodyParts + (bodyParts == 1 ? " body part" : " body parts"));
    }

    /**
     * 4.7.84 (C-10): HealCap's "Life Steal off | Overheal 0% | Received +0%" in plain words:
     * "no life steal, no overheal, normal healing taken". Unknown shapes pass through unchanged.
     */
    static String shortHealing(String summary) {
        if (summary == null || summary.isBlank()) {
            return null;
        }
        String[] bits = summary.split("\\|");
        if (bits.length != 3) {
            return summary;
        }
        String steal = bits[0].trim();
        String over = bits[1].trim();
        String got = bits[2].trim();
        if (!steal.startsWith("Life Steal ") || !over.startsWith("Overheal ") || !got.startsWith("Received ")) {
            return summary;
        }
        String s = steal.substring("Life Steal ".length()).trim();
        String o = over.substring("Overheal ".length()).trim();
        String r = got.substring("Received ".length()).trim();
        String stealText = "off".equalsIgnoreCase(s) || "0%".equals(s) ? "no life steal" : s + " life steal";
        String overText = "0%".equals(o) ? "no overheal" : o + " overheal";
        String gotText = "+0%".equals(r) || "0%".equals(r) ? "normal healing taken" : r + " healing taken";
        return stealText + ", " + overText + ", " + gotText;
    }

    /** Why the Android button is dim, or {@code ""} when it opens a confirm page. */
    static String androidBlock(AndroidConversion.Eligibility state) {
        if (state == null) {
            return "Your character is still loading. Reopen this page in a moment.";
        }
        return switch (state) {
            case UPGRADED, ELIGIBLE -> "";
            case ANDROID_RACE -> "You are already an Android by race, so the upgrade does not apply.";
            case UNKNOWN -> "Your character is still loading. Reopen this page in a moment.";
            default -> "Only for " + AndroidConversion.eligibleRaceHint() + ".";
        };
    }

    /**
     * Home's Android button (4.7.84, C-2): Remove Android when you have the upgrade, Convert to Android when your
     * race can take it, else dim {@code Android - Locked}. Both live buttons open a confirm page first.
     */
    private static void placeAndroidButton(UltraScreenSpec spec, AndroidConversion.Eligibility state) {
        if (state == AndroidConversion.Eligibility.UPGRADED) {
            spec.buttonLeft("page:" + PAGE_ANDROID_REMOVE_CONFIRM, UltraStyle.plain("Remove Android"), UltraStyle.STYLE_NORMAL);
        } else if (state == AndroidConversion.Eligibility.ELIGIBLE) {
            spec.buttonLeft("page:android_convert_confirm", UltraStyle.plain("Convert to Android"), UltraStyle.STYLE_NORMAL);
        } else {
            spec.lockedButton("Android - Locked");
        }
    }

    /** Why a Home destination cannot be used right now, or {@code ""} when it can. */
    static String blockReason(boolean turnedOn, boolean permitted, String cooldownWait) {
        if (!turnedOn) {
            return "Turned off on this server right now.";
        }
        if (!permitted) {
            return "Not available for your rank. Ask staff which rank unlocks this.";
        }
        if (cooldownWait != null && !cooldownWait.isBlank()) {
            return "Available again in " + cooldownWait + ".";
        }
        return "";
    }

    /** One index line: the destination's name, then what it does or why it is unavailable. */
    static String indexLine(String name, String about, String block) {
        if (block != null && !block.isBlank()) {
            return UltraStyle.GRAY + name + ": " + block; // muted but readable; the button is dimmed
        }
        return UltraStyle.LABEL + name + ": " + UltraStyle.VALUE + about;
    }

    /**
     * 4.7.81 (GuiKit): an open destination is a normal button (Home is a picker, not one primary action). A blocked
     * one is a locked button (UltraStyle.STYLE_DIM, no action) that says why: the time left on a cooldown, else
     * Off / Locked; the index line above it gives the full reason.
     */
    private static void indexButton(UltraScreenSpec spec, boolean left, String action, String label, String block,
            String cooldownWait) {
        boolean open = block == null || block.isBlank();
        if (open) {
            if (left) {
                spec.buttonLeft(action, UltraStyle.plain(label), UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight(action, UltraStyle.plain(label), UltraStyle.STYLE_NORMAL);
            }
            return;
        }
        String locked = lockedIndexLabel(label, block, cooldownWait);
        if (left) {
            spec.lockedButton(locked);
        } else {
            spec.lockedButtonRight(locked);
        }
    }

    /** {@code Change race - 3h 12m} on a cooldown, {@code Reskin - Off} / {@code - Locked} otherwise; the name alone if that does not fit. */
    static String lockedIndexLabel(String label, String block, String cooldownWait) {
        String why = cooldownWait != null && !cooldownWait.isBlank() && block.startsWith("Available again")
                ? cooldownWait.trim()
                : block.startsWith("Turned off") ? "Off" : "Locked";
        String full = label + " - " + why;
        return UltraStyle.fitsButton(full) ? full : label;
    }

    /** Form preview page ({@code form_preview:<index>}), 4.7.48. */
    static final String PAGE_FORM_PREVIEW = "form_preview";

    private static int parseFormPreviewIndex(String lower) {
        int colon = lower.indexOf(':');
        if (colon < 0) {
            return 0;
        }
        try {
            return Integer.parseInt(lower.substring(colon + 1).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Form preview (4.7.48): the player's race in one of its forms on the model, stepped with
     * Previous / Next. Each form is a made-up figure ({@link ModelPreview#formFigure}), so the
     * player's own character is never touched. The rival screen's "you" view shows the form
     * picked here.
     */
    private static void openFormPreview(ServerPlayer player, int index) {
        if (!staffMayPreviewForms(player)) {
            // 4.7.55: staff only. A player who reaches the page (an old button, a typed action)
            // gets a short note and the way back, not the figure.
            UltraScreenSpec spec = sub(player, PAGE_FORM_PREVIEW + ":0", false)
                    .line(UltraStyle.header("Preview forms"))
                    .line(UltraStyle.LABEL + "Preview forms is a staff tool. Your character and your forms are not affected.")
                    .buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        List<ModelPreview.Form> forms = ModelPreview.raceForms(player);
        if (forms.isEmpty()) {
            UltraScreenSpec spec = sub(player, PAGE_FORM_PREVIEW + ":0", false)
                    .line(UltraStyle.header("Preview forms"))
                    .line(UltraStyle.LABEL + "Make your character first, then come back to see your race's forms.")
                    .buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        int n = forms.size();
        int i = Math.floorMod(index, n);
        ModelPreview.Form form = forms.get(i);
        ModelPreview.pick(player, form);
        String page = PAGE_FORM_PREVIEW + ":" + i;
        // 4.7.49: the form page's own, bigger box (the panel's right side), and a scale fit to the
        // form, so giant forms (Oozaru, Golden Oozaru) are drawn whole instead of cut off.
        ModelPreview.Box box = ModelPreview.FORMS;
        UltraScreenSpec spec = sub(player, page, false)
                .playerModel(box.x(), box.y(), box.w(), box.h(),
                        ModelPreview.formScale(form, ModelPreview.menuBox(box), ModelPreview.BASE_SCALE), ModelPreview.rotate(player),
                        ModelPreview.formFigure(player, form))
                .line(UltraStyle.header("Preview forms"))
                .labelValue("Form", form.label() + " (" + (i + 1) + " of " + n + ")")
                .line(UltraStyle.LABEL + "Previous and Next step through your race's forms. Nothing changes on you"
                        + " and nothing is unlocked.")
                // 4.7.71: the LM client draws the figure in the player's own look; KaiPath still shows race colors.
                .line(UltraStyle.dim(com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.takesNav(player)
                        ? "The model wears your own colors, hair and skin, in this form."
                        : "The model uses the race's default colors, not your own."));
        spec.buttonsAfterLines();
        ModelPreview.rotateButton(spec, player, page, box, false);
        if (n > 1) {
            // Two narrow buttons left of the model box (16..96 and 100..180, the box starts at 190).
            spec.button("page:" + PAGE_FORM_PREVIEW + ":" + Math.floorMod(i - 1, n),
                    UltraStyle.LABEL + "Previous", UltraStyle.STYLE_NORMAL, UltraStyle.COL_L, spec.row(), FORM_STEP_W);
            spec.button("page:" + PAGE_FORM_PREVIEW + ":" + Math.floorMod(i + 1, n),
                    UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL,
                    UltraStyle.COL_L + FORM_STEP_W + 4, spec.row(), FORM_STEP_W);
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /** Previous / Next width on Preview forms: the 80px minimum, both left of the model box. */
    private static final int FORM_STEP_W = 80;

    /** The one Android forms warning every Android page shows (4.7.31). */
    static final String ANDROID_FORMS_LINE = "Converting to Android deletes Super and Legendary forms."
            + " Removing Android restores their skills.";

    /** Startup self-test: Home index reasons, dimmed lines and wording. */
    public static void selfTest(List<String> broken) {
        if (!blockReason(true, true, "").isEmpty()
                || !blockReason(false, true, "").startsWith("Turned off")
                || !blockReason(true, false, "1h").startsWith("Not available for your rank")
                || !blockReason(true, true, "3h 12m").equals("Available again in 3h 12m.")) {
            broken.add("Character Home: a destination's reason should be off, then rank, then cooldown");
        }
        String open = UltraStyle.plain(indexLine("Body parts", "2 pieces equipped.", ""));
        String shut = UltraStyle.plain(indexLine("Reskin", "Change your look.", "Available again in 5m."));
        if (!open.equals("Body parts: 2 pieces equipped.") || !shut.equals("Reskin: Available again in 5m.")) {
            broken.add("Character Home: an entry should read 'Name: what it does' or 'Name: why not', got "
                    + open + " / " + shut);
        }
        // 4.7.84 (C-1, C-10): the Home status row and the plain Healing line.
        String row = statusRow(Map.of("current_race", "Saiyan", "current_class", "Warrior", "active_head_bone", "Hair"), 0);
        if (!"Saiyan - Warrior - wearing Hair, no body parts".equals(row)) {
            broken.add("Character Home: status row should read 'Saiyan - Warrior - wearing Hair, no body parts', got " + row);
        }
        String heal = shortHealing("Life Steal off | Overheal 0% | Received +0%");
        if (!"no life steal, no overheal, normal healing taken".equals(heal)) {
            broken.add("Character Home: Healing should read in plain words, got " + heal);
        }
        if (!"Bleach: Arrancar Arc".equals(sagaName("Bl Arc Arrancar"))) {
            broken.add("Saga reset: 'Bl Arc Arrancar' should read 'Bleach: Arrancar Arc', got " + sagaName("Bl Arc Arrancar"));
        }
        if (!"an".equals(article("Android")) || !"a".equals(article("Saiyan"))) {
            broken.add("Character Home: race article should read 'an Android' / 'a Saiyan'");
        }
        // 4.7.46 (P-02/P-03): a priced card always fits its button and keeps the whole price;
        // filter buttons keep the 80px minimum and stay on the panel; confirm pages return to
        // the page (and filter, or find screen) they were opened from.
        for (String name : List.of("Wings feather", "Spirit orbs buffed", "Demongod breastplate extra long")) {
            String label = priced(name, "12 Emerald");
            if (!UltraStyle.fitsButton(label) || !label.endsWith(" 12 Emerald")) {
                broken.add("Body parts: priced card '" + label + "' must fit and end with its price");
            }
        }
        int lastX = UltraStyle.COL_L + 2 * (FILTER_W + UltraStyle.BTN_PAD);
        if (FILTER_W < UltraStyle.BTN_MIN_W || lastX + FILTER_W > UltraStyle.PANEL_W - UltraStyle.PANEL_MARGIN) {
            broken.add("Body parts: filter buttons must be at least " + UltraStyle.BTN_MIN_W + "px and fit the panel");
        }
        if (!"bodyparts:3:tail".equals(askReturn("part_ask:3~tail:tail_fur"))
                || !"bodyparts:2".equals(askReturn("part_ask:2:wings_feather"))
                || !PAGE_FIND.equals(askReturn("part_ask:find:horns_vasto"))
                || !"bones:1".equals(askReturn("bone_ask:1:horns1"))) {
            broken.add("Body parts: confirm pages must return to their shop page, filter or find screen");
        }
        PurchaseState.selfTest(broken);
    }

    /** "a" or "an" for a race name ("an Android", "a Saiyan"). */
    static String article(String word) {
        return word != null && !word.isEmpty() && "aeiouAEIOU".indexOf(word.charAt(0)) >= 0 ? "an" : "a";
    }

    /**
     * Races per page (4.7.84, C-3): all 24 races fit one page. Paging stays for more. 4.7.85 (X5): four columns of 6
     * rows, so the page fits the 300 px height budget.
     */
    private static final int RACES_PER_PAGE = 24;
    /**
     * Three-column cell on the legacy grid (4.7.84): the filter row's 98px at 16 / 122 / 228, which the menu reflow
     * widens to about 131px on a page with no model (at least the 80px minimum).
     */
    private static final int COL3_W = 98;
    /** Text room in a widened three-column cell (131px less the button padding). */
    private static final int COL3_LABEL_PX = UltraStyle.labelMaxWidth(131);

    /** Place the {@code index}-th cell of a three-column grid; the row ends after the third cell. */
    private static void placeCol3(UltraScreenSpec spec, int index, String action, String label, String style) {
        int col = index % 3;
        spec.button(action, label, style, UltraStyle.COL_L + col * (COL3_W + UltraStyle.BTN_PAD), spec.row(), COL3_W);
        if (col == 2) {
            spec.rowGap();
        }
    }

    /** The first label that fits a three-column cell, else the last one. */
    private static String fitCol3(String... options) {
        for (String o : options) {
            if (UltraStyle.textWidthPx(o) <= COL3_LABEL_PX) {
                return o;
            }
        }
        return options[options.length - 1];
    }
    /**
     * Four-column cell on the legacy grid (4.7.85, X5): 80px (the button minimum) at 16 / 94 / 172 / 250. The cells
     * overlap once widened, so the menu reflow gives the row four equal columns: 97px on a page with no model, 80px
     * beside the model (the menu widens to 452px for them).
     */
    private static final int COL4_W = UltraStyle.BTN_MIN_W;
    private static final int COL4_STEP = 78;
    /** Text room in a four-column cell on a page with no model (97px less the button padding, rounded down). */
    private static final int COL4_LABEL_PX = UltraStyle.labelMaxWidth(96);

    /** Place the {@code index}-th cell of a four-column grid; the row ends after the fourth cell. */
    private static void placeCol4(UltraScreenSpec spec, int index, String action, String label, String style) {
        int col = index % 4;
        spec.button(action, label, style, UltraStyle.COL_L + col * COL4_STEP, spec.row(), COL4_W);
        if (col == 3) {
            spec.rowGap();
        }
    }

    /** The first label that fits a four-column cell, else the last one. */
    private static String fitCol4(String... options) {
        for (String o : options) {
            if (UltraStyle.textWidthPx(o) <= COL4_LABEL_PX) {
                return o;
            }
        }
        return options[options.length - 1];
    }

    /** Saga reset / class pickers: two-up rows; page so discovery growth never truncates. */
    private static final int DISCOVERY_PER_PAGE = 8;
    /** Class picker page size (4.7.56: 20 a page, like the race and name pickers). */
    private static final int CLASSES_PER_PAGE = 20;

    /**
     * Change race (4.7.84, C-3): all 24 races on one page, under two lines - what happens next and what keeping
     * costs. "Listed cost" and the race count are gone. 4.7.85 (X5): four columns (6 rows instead of 8).
     */
    private static void openRace(ServerPlayer player, int page) {
        List<String> cards = CharacterServicesGuiApi.raceCards(player);
        int total = cards == null ? 0 : cards.size();
        int pages = Math.max(1, (total + RACES_PER_PAGE - 1) / RACES_PER_PAGE);
        int pg = Math.min(pages - 1, Math.max(0, page));
        int from = pg * RACES_PER_PAGE;
        int to = Math.min(total, from + RACES_PER_PAGE);
        UltraScreenSpec spec = sub(player, "race:" + pg, false);
        appendCompactLines(spec, CharacterServicesGuiApi.linesForPage(player, "race"), false, true);
        if (pages > 1) {
            spec.line(UltraStyle.LABEL + "Page " + (pg + 1) + " of " + pages);
        }
        spec.buttonsAfterLines();
        int placed = 0;
        for (int i = from; i < to; i++) {
            String card = cards.get(i);
            if (card == null || card.isBlank()) {
                continue;
            }
            String[] p = card.split("\t", -1);
            String id = p.length > 0 ? p[0].trim() : "";
            String name = p.length > 1 ? p[1].trim() : id;
            boolean current = p.length > 2 && "1".equals(p[2]);
            if (id.isBlank()) {
                continue;
            }
            if (current) {
                placeCol4(spec, placed, "page:race_confirm:" + id + ":0",
                        UltraStyle.dim(fitCol4(name + " (you)", name)), UltraStyle.STYLE_DIM);
            } else {
                // 4.7.81: a race is an option (the next page asks before anything is paid) - normal, not green.
                placeCol4(spec, placed, "page:race_confirm:" + id + ":0", UltraStyle.plain(name), UltraStyle.STYLE_NORMAL);
            }
            placed++;
        }
        if (placed % 4 != 0) {
            spec.rowGap();
        }
        if (placed == 0) {
            spec.line(UltraStyle.dim("No races are available right now. Ask staff to check the race data."));
        }
        placePager(spec, "page:race:", pg, pages);
        spec.back();
        spec.send(player);
    }

    /** Prev / Next for a paged list ({@code prefix + page}); nothing on a one-page list. */
    private static void placePager(UltraScreenSpec spec, String prefix, int pg, int pages) {
        placePager(spec, prefix, pg, pages, "");
    }

    /** {@link #placePager} with a suffix after the page number (a Body parts filter). */
    private static void placePager(UltraScreenSpec spec, String prefix, int pg, int pages, String suffix) {
        if (pg > 0) {
            spec.buttonLeft(prefix + (pg - 1) + suffix, UltraStyle.LABEL + "Prev", UltraStyle.STYLE_NORMAL);
        }
        if (pg + 1 < pages) {
            if (pg > 0) {
                spec.buttonRight(prefix + (pg + 1) + suffix, UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonLeft(prefix + (pg + 1) + suffix, UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL);
            }
            spec.rowGap();
        } else if (pg > 0) {
            spec.rowGap();
        }
    }

    private static int parseRaceListPage(String page) {
        return parseListPage(page, "race");
    }

    /** Parse {@code prefix} or {@code prefix:N} page index (0-based). */
    private static int parseListPage(String page, String... prefixes) {
        if (page == null || page.isBlank()) {
            return 0;
        }
        String raw = page.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        if (prefixes != null) {
            for (String prefix : prefixes) {
                if (prefix != null && lower.equals(prefix.toLowerCase(Locale.ROOT))) {
                    return 0;
                }
            }
        }
        int colon = raw.indexOf(':');
        if (colon < 0 || colon + 1 >= raw.length()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(raw.substring(colon + 1).trim()));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    /**
     * Confirm race change (4.7.84, C-5): about ten lines - who you become, what you keep, the stats after (two rows),
     * the cost, what carries over and the warning - then the five keep choices in three columns and Pay.
     */
    private static void openRaceConfirm(ServerPlayer player, String raceAndPct) {
        String[] bits = raceAndPct.split(":", 2);
        String raceId = bits[0] == null ? "" : bits[0].trim();
        int selected = 0;
        if (bits.length > 1) {
            try {
                selected = Integer.parseInt(bits[1].trim());
            } catch (NumberFormatException ignored) {
                selected = 0;
            }
        }
        String confirmArg = raceId + ":" + selected;
        long due = CharacterServicesSystem.raceAmountDue(player, selected);
        UltraScreenSpec spec = sub(player, "race_confirm:" + confirmArg, false);
        appendCompactLines(
                spec, CharacterServicesGuiApi.linesForPage(player, "race_confirm:" + confirmArg), false, true);
        String wait = CharacterServicesSystem.cooldownLine(player, "race");
        if (wait != null && !wait.isBlank()) {
            spec.line(wait);
        }
        String short_ = notEnoughCoinsLine(player, due);
        if (short_ != null) {
            spec.line(short_);
        }
        spec.buttonsAfterLines();
        if (short_ != null) {
            spec.offerGetMore(UltraStyle.Shortfall.COINS, null);   // 4.7.85 (N6)
        }
        // 4.7.81: five choices (0/25/50/75/100); 4.7.84: three columns, "Keep 25% - Free" / "Keep 25% - 3 Gold".
        int[] keepSteps = CharacterServicesConfig.MENU_KEEP_STEPS;
        int placed = 0;
        for (int keep : keepSteps) {
            long keepDue = CharacterServicesSystem.raceAmountDue(player, keep);
            String price = keepDue <= 0L
                    ? "Free"
                    : com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(keepDue);
            String keepLabel = fitCol3("Keep " + keep + "% - " + price, keep + "% - " + price, "Keep " + keep + "%");
            boolean on = keep == selected;
            placeCol3(spec, placed, "page:race_confirm:" + raceId + ":" + keep,
                    on ? UltraStyle.confirm(keepLabel) : UltraStyle.plain(keepLabel),
                    on ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL);
            placed++;
        }
        if (placed % 3 != 0) {
            spec.rowGap();
        }
        spec.button("do:race_confirm:" + confirmArg, UltraStyle.confirm(payLabel(due)), UltraStyle.STYLE_CONFIRM)
                .rowGap();
        spec.back();
        spec.send(player);
    }

    /**
     * 4.7.84 (N6 swap point): the one "not enough Ancient Coins" line every Character confirm page shows, or
     * {@code null} when the player can pay. A later change can return "where to get coins" from here.
     */
    static String notEnoughCoinsLine(ServerPlayer player, long cost) {
        if (cost <= 0L || com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.canAfford(player, cost)) {
            return null;
        }
        return UltraStyle.danger(com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.missingText(player, cost));
    }

    private static void openClass(ServerPlayer player, int page) {
        List<String> cards = CharacterServicesGuiApi.classCards(player);
        int total = cards == null ? 0 : cards.size();
        int pages = Math.max(1, (total + CLASSES_PER_PAGE - 1) / CLASSES_PER_PAGE);
        int pg = Math.min(pages - 1, Math.max(0, page));
        int from = pg * CLASSES_PER_PAGE;
        int to = Math.min(total, from + CLASSES_PER_PAGE);
        long classDue = CharacterServicesSystem.classAmountDue(player);
        String classCost = classDue <= 0L ? "Free" : CharacterServicesSystem.formatCost(classDue);
        UltraScreenSpec spec = sub(player, "class:" + pg, false)
                .line(UltraStyle.LABEL + "Pick a class for your current race.");
        if (pages > 1) {
            spec.line(UltraStyle.LABEL + "Page " + (pg + 1) + " of " + pages);
        }
        // Full class copy wraps and scrolls. Cost is pinned under the body.
        appendCompactLines(spec, CharacterServicesGuiApi.linesForPage(player, "class"), true);
        spec.line(UltraStyle.labelValue("Cost", classCost));
        spec.buttonsAfterLines();
        int placed = 0;
        for (int i = from; i < to; i++) {
            String card = cards.get(i);
            if (card == null || card.isBlank()) {
                continue;
            }
            String[] p = card.split("\t", -1);
            String id = p.length > 0 ? p[0].trim() : "";
            String name = p.length > 1 ? p[1].trim() : id;
            boolean current = p.length > 2 && "1".equals(p[2]);
            if (id.isBlank()) {
                continue;
            }
            String action = "page:class_confirm:" + id;
            String label;
            String style;
            if (current) {
                String you = name + " (you)";
                label = UltraStyle.dim(UltraStyle.fitsButton(you) ? you : UltraStyle.buttonText(name));
                style = UltraStyle.STYLE_DIM;
            } else {
                // 4.7.84 (C-6): a class is an option (the next page asks before anything is paid) - normal, not green.
                label = UltraStyle.plain(UltraStyle.buttonText(name));
                style = UltraStyle.STYLE_NORMAL;
            }
            if (placed % 2 == 0) {
                spec.buttonLeft(action, label, style);
            } else {
                spec.buttonRight(action, label, style);
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        if (placed == 0) {
            spec.line(UltraStyle.dim("No classes are available for your race. Ask staff - your race may not have classes yet."));
        }
        if (pg > 0) {
            spec.buttonLeft("page:class:" + (pg - 1), UltraStyle.LABEL + "Prev", UltraStyle.STYLE_NORMAL);
        }
        if (pg + 1 < pages) {
            if (pg > 0) {
                spec.buttonRight(
                        "page:class:" + (pg + 1), UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonLeft(
                        "page:class:" + (pg + 1), UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL);
            }
            spec.rowGap();
        } else if (pg > 0) {
            spec.rowGap();
        }
        // footerBackHome only - avoid duplicate Back with tab:home.
        spec.back();
        spec.send(player);
    }

    /** "Confirm" when nothing is charged, else "Pay <cost>" (the race confirm's pattern, 4.7.56). */
    private static String payLabel(long due) {
        String label = due <= 0L
                ? "Confirm"
                : "Pay " + com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(due);
        return UltraStyle.fitsButton(label) ? label : "Confirm";
    }

    /** {@code <kind>:<origin page>} -> the parts page the ask came from. */
    private static String clearAskOrigin(String rest) {
        int cut = rest.indexOf(':');
        String origin = cut < 0 ? "" : rest.substring(cut + 1).trim();
        if (origin.startsWith("bones") || origin.startsWith("bodyparts")) {
            return origin;
        }
        return rest.startsWith("body") ? "bodyparts:0" : "bones:0";
    }

    /**
     * Ask before Clear parts / Race default (4.7.56). Both are free to undo: unlocked pieces stay
     * in the collection and equipping them again costs nothing.
     */
    private static void openClearPartsAsk(ServerPlayer player, String rest) {
        String kind = rest.indexOf(':') < 0 ? rest : rest.substring(0, rest.indexOf(':'));
        String origin = clearAskOrigin(rest);
        String title;
        String notice;
        String action;
        String label;
        if ("default".equals(kind)) {
            title = "Race default parts";
            notice = "Switch to your race's default model parts? Your unlocked pieces stay in your collection.";
            action = "do:bone_race_default";
            label = UltraStyle.confirm("Use race default");
        } else {
            title = "Clear parts";
            notice = "Clear your equipped parts? Your unlocked pieces stay in your collection.";
            action = "body".equals(kind) ? "do:bodypart_clear" : "do:bone_unequip";
            label = UltraStyle.danger("Clear my parts");
        }
        UltraScreenSpec spec = sub(player, "clear_ask:" + rest, false)
                .line(UltraStyle.LABEL + title)
                .notice(notice)
                .buttonsAfterLines();
        spec.button(action, label, "default".equals(kind) ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_DANGER)
                .rowGap();
        spec.back();
        spec.send(player);
    }

    private static void openClassConfirm(ServerPlayer player, String classId) {
        String id = classId == null ? "" : classId.trim();
        long classDue = CharacterServicesSystem.classAmountDue(player);
        String classCost = classDue <= 0L ? "Free" : CharacterServicesSystem.formatCost(classDue);
        UltraScreenSpec spec = sub(player, "class_confirm:" + id, false)
                .line(UltraStyle.LABEL + "Confirm class change");
        appendCompactLines(
                spec, CharacterServicesGuiApi.linesForPage(player, "class_confirm:" + id), true);
        spec.line(UltraStyle.labelValue("Cost", classCost));
        String classShort = notEnoughCoinsLine(player, classDue);
        if (classShort != null) {
            spec.line(classShort);
        }
        spec.buttonsAfterLines();
        if (classShort != null) {
            spec.offerGetMore(UltraStyle.Shortfall.COINS, null);   // 4.7.85 (N6)
        }
        spec.button(
                        "do:class_confirm:" + id,
                        UltraStyle.confirm(payLabel(classDue)),
                        UltraStyle.STYLE_CONFIRM)
                .rowGap();
        spec.back();
        spec.send(player);
    }

    /**
     * Change skin (4.7.84, C-4): one page - what changes, the one price line, the warning and the pay button
     * ({@code Open the look editor - Pay 2 Gold}). The old Review cost step is gone.
     */
    private static void openReskin(ServerPlayer player) {
        UltraScreenSpec spec = sub(player, "reskin", false)
                .line(UltraStyle.header("Change skin"));
        List<String> lines = CharacterServicesGuiApi.linesForPage(player, "reskin");
        appendCompactLines(spec, lines, false, true);
        String pre = CharacterServicesSystem.reskinPrecheck(player);
        boolean ready = pre == null || pre.isBlank();
        long due = CharacterServicesSystem.reskinAmountDue(player);
        // The lines above already say "turned off", "not for your rank" or the wait; add only a new reason.
        boolean said = (!lines.isEmpty() && lines.get(0) != null && lines.get(0).startsWith(UltraStyle.DANGER))
                || !CharacterServicesSystem.cooldownWait(player, "reskin").isBlank();
        boolean reskinShort = !ready && notEnoughCoinsLine(player, due) != null;
        if (!ready && !said) {
            String short_ = notEnoughCoinsLine(player, due);
            spec.line(short_ != null ? short_ : UltraStyle.danger(UltraStyle.plain(pre)));
        }
        spec.buttonsAfterLines();
        if (reskinShort) {
            spec.offerGetMore(UltraStyle.Shortfall.COINS, null);   // 4.7.85 (N6)
        }
        String go = due <= 0L
                ? "Open the look editor"
                : "Open the look editor - Pay "
                        + com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(due);
        if (ready) {
            spec.buttonWide("do:reskin_confirm", UltraStyle.confirm(go), UltraStyle.STYLE_CONFIRM, null).rowGap();
        } else {
            // Shown, never hidden: the line above says what is missing.
            spec.lockedButton("Open the look editor").rowGap();
        }
        spec.back();
        spec.send(player);
    }

    private static void openBones(ServerPlayer player, int page) {
        if (CosmeticHeadBoneService.isFormModelRace(player)) {
            UltraScreenSpec spec = sub(player, "bones:0", true)
                    .line(UltraStyle.LABEL + "Model and colors")
                    .line(UltraStyle.LABEL
                            + "Not available for Monkey - this race uses a form model.")
                    .buttonsAfterLines();
            ModelPreview.rotateButton(spec, player, "bones:0");
            spec.back();
            spec.send(player);
            return;
        }
        int pages = Math.max(1, CosmeticHeadBoneService.pageCount());
        int pg = Math.min(pages - 1, Math.max(0, page));
        String worn = CosmeticHeadBoneService.wornLabel(CosmeticHeadBoneService.activeBone(player));
        int wornCount = HeadPartPieces.fragments(CosmeticHeadBoneService.activeBone(player)).size();
        if (wornCount > 2) {
            worn = wornCount + " parts on";
        }
        UltraScreenSpec spec = sub(player, "bones:" + pg, true)
                .labelValue(HeadPartPieces.pageTitle(pg), "wearing: " + UltraStyle.plain(worn));
        appendCompactLines(spec, CharacterServicesGuiApi.linesForPage(player, "bones:" + pg));
        spec.buttonsAfterLines();
        ModelPreview.rotateButton(spec, player, "bones:" + pg);
        // The catalog page is the render page (6 head / 8 horn parts): draw every card it owns,
        // like the Body Parts Shop, so no part is ever dropped off the end.
        List<String> cards = CharacterServicesGuiApi.headBoneCards(player, pg);
        int placed = 0;
        for (String card : cards) {
            if (card == null || card.isBlank()) {
                continue;
            }
            String[] p = card.split("\t", -1);
            String id = p.length > 0 ? p[0].trim() : "";
            String name = p.length > 1 ? p[1].trim() : id;
            String state = p.length > 2 ? p[2].trim() : "";
            if (id.isBlank()) {
                continue;
            }
            String action = "do:bone_toggle:" + id;
            String label;
            String style;
            if ("E".equals(state)) {
                String on = name + " - Equipped";
                label = UltraStyle.confirm(UltraStyle.fitsButton(on) ? on : UltraStyle.buttonText(name));
                style = UltraStyle.STYLE_CONFIRM;
            } else if ("L".equals(state)) {
                String locked = name + " - Locked";
                label = UltraStyle.dim(UltraStyle.fitsButton(locked) ? locked : UltraStyle.buttonText(name));
                style = UltraStyle.STYLE_DIM;
                action = "page:bone_ask:" + pg + ":" + id;
            } else {
                label = UltraStyle.LABEL + UltraStyle.buttonText(name);
                style = UltraStyle.STYLE_NORMAL;
            }
            if (placed % 2 == 0) {
                spec.buttonLeft(action, label, style);
            } else {
                spec.buttonRight(action, label, style);
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        // 4.7.85 (X5): Race default, Clear parts and the one page button share a row (three columns); with both Prev
        // and Next the page buttons keep their own row.
        int toolsRow = spec.row();
        spec.button("page:clear_ask:default:bones:" + pg, UltraStyle.confirm("Race default"), UltraStyle.STYLE_CONFIRM,
                UltraStyle.COL_L, toolsRow, FILTER_W);
        spec.button("page:clear_ask:bones:bones:" + pg, UltraStyle.danger("Clear parts"), UltraStyle.STYLE_DANGER,
                UltraStyle.COL_L + FILTER_W + UltraStyle.BTN_PAD, toolsRow, FILTER_W);
        // Body parts is its own entry on Character Home (4.7.11); no second link here.
        boolean prev = pg > 0;
        boolean next = pg + 1 < pages;
        if (prev != next) {
            spec.button("page:bones:" + (prev ? pg - 1 : pg + 1), UltraStyle.LABEL + (prev ? "Prev" : "Next"),
                    UltraStyle.STYLE_NORMAL, UltraStyle.COL_L + 2 * (FILTER_W + UltraStyle.BTN_PAD), toolsRow,
                    FILTER_W);
        }
        spec.rowGap();
        if (prev && next) {
            spec.buttonLeft(
                    "page:bones:" + (pg - 1), UltraStyle.LABEL + "Prev", UltraStyle.STYLE_NORMAL);
            spec.buttonRight(
                    "page:bones:" + (pg + 1), UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL);
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /**
     * After Confirm on an unlock confirm page: back to the shop page it was opened from. {@code null}
     * when {@code page} is not one (4.7.21).
     */
    public static String askReturn(String page) {
        String p = page == null ? "" : page.trim().toLowerCase(Locale.ROOT);
        if (p.startsWith("clear_ask:")) {
            return clearAskOrigin(p.substring("clear_ask:".length()));
        }
        boolean part = p.startsWith("part_ask:");
        if (!part && !p.startsWith("bone_ask:")) {
            return null;
        }
        return shopPageFor(part, askToken(p.substring(p.indexOf(':') + 1)));
    }

    /**
     * Shop token in {@code <token>:<id>}: the page index, {@code <page>~<filter>} for a filtered
     * Body parts page, or {@code find} for the find screen (4.7.46).
     */
    private static String askToken(String rest) {
        int cut = rest.indexOf(':');
        return cut < 0 ? "0" : rest.substring(0, cut).trim();
    }

    /** Page a confirm page returns to for {@code token}. */
    private static String shopPageFor(boolean part, String token) {
        if (part && "find".equals(token)) {
            return PAGE_FIND;
        }
        String pg = token;
        String filter = "all";
        int tilde = token.indexOf('~');
        if (tilde >= 0) {
            pg = token.substring(0, tilde);
            filter = CosmeticBodyPartService.filter(token.substring(tilde + 1));
        }
        int page;
        try {
            page = Math.max(0, Integer.parseInt(pg.trim()));
        } catch (NumberFormatException e) {
            page = 0;
        }
        if (!part) {
            return "bones:" + page;
        }
        return "all".equals(filter) ? "bodyparts:" + page : "bodyparts:" + page + ":" + filter;
    }

    /** Token a shop card puts in {@code part_ask:<token>:<id>}. */
    private static String shopToken(int page, String filter) {
        String f = CosmeticBodyPartService.filter(filter);
        return "all".equals(f) ? String.valueOf(page) : page + "~" + f;
    }

    /**
     * Unlock confirm for a body part ({@code part_ask:<page>:<id>}) or head look
     * ({@code bone_ask:<page>:<id>}): the piece, the exact Ancient Coin cost and coins held. Confirm
     * runs {@code do:bodypart_unlock} / {@code do:bone_unlock}; Back returns to the shop page.
     */
    private static void openUnlockAsk(ServerPlayer player, boolean part, String rest) {
        String token = askToken(rest);
        int cut = rest.indexOf(':');
        String id = (cut < 0 ? rest : rest.substring(cut + 1)).trim().toLowerCase(Locale.ROOT);
        String back = shopPageFor(part, token);
        String backLabel = part ? (PAGE_FIND.equals(back) ? "Find parts" : "Body parts") : "Model and colors";
        boolean known = part ? CosmeticBodyPartService.isPartKnown(id)
                : com.dbzlegacy.adaptivedifficulty.character.CosmeticHeadBoneCatalog.isKnown(id);
        if (id.isBlank() || !known) {
            open(player, back);
            return;
        }
        String name = part ? CosmeticBodyPartService.displayName(id) : UltraStyle.plain(CosmeticHeadBoneService.wornLabel(id));
        boolean owned = part ? CosmeticBodyPartService.hasUnlock(player, id) : CosmeticHeadBoneService.hasUnlock(player, id);
        boolean free = CharacterServicesAccess.bypassCost(player);
        long cost = free ? 0L : (part ? CosmeticBodyPartService.unlockCost(player, id) : CosmeticHeadBoneService.unlockCost(player, id));
        UltraScreenSpec spec = sub(player, (part ? "part_ask:" : "bone_ask:") + token + ":" + id, false);
        // P-05 (4.7.46): the candidate on the player's model before paying. Nothing is stored.
        com.google.gson.JsonObject preview = PlayerModelParts.previewSnapshot(player,
                part ? id : null, part ? null : CosmeticHeadBoneService.tokenWith(player, id));
        ModelPreview.Box box = ModelPreview.STANDARD;
        spec.playerModel(box.x(), box.y(), box.w(), box.h(),
                ModelPreview.wornScale(PlayerModelParts.renderTarget(player), ModelPreview.menuBox(box), ModelPreview.BASE_SCALE),
                ModelPreview.rotate(player), preview);
        // Single-tail rule: a tail you already wear (form or shop) keeps the slot, so say so.
        boolean shown = !part || (preview != null && preview.toString().contains("\"" + id + "\""));
        spec.line(UltraStyle.header(part ? "Confirm body part unlock" : "Confirm look unlock"))
                .labelValue(part ? "Part" : "Look", name)
                .labelValue("Cost", cost <= 0L ? (free ? "Free for staff" : "Free") : CharacterServicesSystem.formatCost(cost))
                .labelValue("Ancient Coins", com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.inventoryBreakdown(player))
                .line(UltraStyle.LABEL + "Unlocks " + name + " for good and turns it on. You can turn it off any time.")
                .line(UltraStyle.dim("Unlocks survive race changes. Coins spent are not refunded."))
                .line(UltraStyle.dim(shown ? "The model shows " + name + " on you."
                        : name + " is not on the model: a tail you already wear keeps the tail slot."));
        String block = null;
        if (owned) {
            block = UltraStyle.danger("You already own " + name + ". Tap it on the shop page to turn it on or off.");
        } else {
            block = notEnoughCoinsLine(player, cost);
        }
        boolean partShort = !owned && block != null;
        if (block != null) {
            spec.line(block);
        }
        spec.buttonsAfterLines();
        if (partShort) {
            spec.offerGetMore(UltraStyle.Shortfall.COINS, null);   // 4.7.85 (N6)
        }
        ModelPreview.rotateButton(spec, player, (part ? "part_ask:" : "bone_ask:") + token + ":" + id);
        if (block == null) {
            String pay = cost <= 0L ? "Unlock " + name : "Pay " + com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(cost);
            spec.button((part ? "do:bodypart_unlock:" : "do:bone_unlock:") + id,
                            UltraStyle.confirm(UltraStyle.fitsButton(pay) ? pay : "Confirm unlock"),
                            UltraStyle.STYLE_CONFIRM)
                    .rowGap();
        }
        spec.back();
        spec.send(player);
    }

    private static int parseBonePage(String page) {
        if (page == null || page.isBlank() || "bones".equals(page)) {
            return 0;
        }
        if (page.startsWith("bones:")) {
            try {
                return Integer.parseInt(page.substring("bones:".length()).trim());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private static int parseBodyPartPage(String page) {
        if (page == null || page.isBlank() || "bodyparts".equals(page)) {
            return 0;
        }
        if (page.startsWith("bodyparts:")) {
            String rest = page.substring("bodyparts:".length());
            int cut = rest.indexOf(':');
            try {
                return Integer.parseInt((cut < 0 ? rest : rest.substring(0, cut)).trim());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    /** {@code bodyparts:<page>:<filter>} filter; {@code all} when absent. */
    private static String parseBodyPartFilter(String page) {
        String[] bits = page == null ? new String[0] : page.split(":", -1);
        return CosmeticBodyPartService.filter(bits.length > 2 ? bits[2] : "all");
    }

    /** Body parts find screen (P-03): {@code bodypart_find[:<page>]}. */
    public static final String PAGE_FIND = "bodypart_find";

    private static int parseFindPage(String page) {
        int cut = page.indexOf(':');
        try {
            return cut < 0 ? 0 : Math.max(0, Integer.parseInt(page.substring(cut + 1).trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Body Parts Shop - custom DMZUltra FormParts pieces the player wears on the KaiPath
     * model preview. Reached from model customize; pieces ride {@code playerModel.parts.bodyParts}
     * (KaiPath 1.3.29 attaches them via BodyPartPreview).
     */
    private static void openBodyParts(ServerPlayer player, int page, String filterRaw) {
        if (CosmeticHeadBoneService.isFormModelRace(player)) {
            UltraScreenSpec spec = sub(player, "bodyparts:0", true)
                    .line(UltraStyle.LABEL + "Body parts")
                    .line(UltraStyle.LABEL
                            + "Not available for Monkey - this race uses a form model.")
                    .buttonsAfterLines();
            ModelPreview.rotateButton(spec, player, "bodyparts:0");
            spec.back();
            spec.send(player);
            return;
        }
        String filter = CosmeticBodyPartService.filter(filterRaw);
        int pages = CosmeticBodyPartService.pageCount(filter);
        int pg = Math.min(pages - 1, Math.max(0, page));
        String self = "all".equals(filter) ? "bodyparts:" + pg : "bodyparts:" + pg + ":" + filter;
        // 4.7.84 (C-7): one status row; Find a part and Part colors share the second filter row.
        // 4.7.85 (X5): one body line (page and what you wear, cut to a count when the names do not fit beside the
        // model), filters and tools in four columns, the cards in three and Clear parts beside the page buttons, so
        // the page fits the 300 px height budget.
        String worn = UltraStyle.plain(CosmeticBodyPartService.wornLabel(player));
        String status = ("all".equals(filter) ? "" : CosmeticBodyPartService.filterLabel(filter) + " - ")
                + "Page " + (pg + 1) + " of " + pages + " - wearing: ";
        int wornCount = CosmeticBodyPartService.equippedParts(player).size();
        String wornText = "none".equalsIgnoreCase(worn) || worn.isBlank() ? "nothing" : worn;
        if ((status + wornText).length() > MODEL_LINE_CHARS) {
            wornText = wornCount + (wornCount == 1 ? " piece" : " pieces");
        }
        UltraScreenSpec spec = sub(player, self, true).line(UltraStyle.VALUE + status + wornText);
        appendCompactLines(spec, CharacterServicesGuiApi.linesForPage(player, "bodyparts:" + pg), false, true, true);
        spec.buttonsAfterLines();
        ModelPreview.rotateButton(spec, player, self);
        int filterTop = spec.row();
        placeFilterRow(spec, filter);
        // Row 2 of the filters: Wings, Horns, then Find a part and Part colors.
        int toolsRow = filterTop + UltraStyle.BTN_H + UltraStyle.BTN_GAP;
        List<String> cards = CosmeticBodyPartService.cards(player, pg, filter);
        int cardRows = (countCards(cards) + 2) / 3;
        int pagerRow = spec.row() + cardRows * (UltraStyle.BTN_H + UltraStyle.BTN_GAP);
        spec.button("page:" + PAGE_FIND, UltraStyle.LABEL + "Find a part", UltraStyle.STYLE_NORMAL,
                UltraStyle.COL_L + 2 * COL4_STEP, toolsRow, COL4_W);
        // Clear parts sits at the right end of the page-button row under the cards.
        spec.button("page:clear_ask:body:" + self, UltraStyle.danger("Clear parts"), UltraStyle.STYLE_DANGER,
                UltraStyle.COL_L + 2 * (FILTER_W + UltraStyle.BTN_PAD), pagerRow, FILTER_W);
        spec.button("page:bodycolors", UltraStyle.LABEL + "Part colors", UltraStyle.STYLE_NORMAL,
                UltraStyle.COL_L + 3 * COL4_STEP, toolsRow, COL4_W);
        placePartCards(spec, cards, shopToken(pg, filter), true);
        placePager(spec, "page:bodyparts:", pg, pages, "all".equals(filter) ? "" : ":" + filter);
        if (spec.row() == pagerRow) {
            // One page (no Prev or Next): Clear parts still ends its own row.
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /**
     * Characters a body line holds beside the menu model (4.7.85): KaiPath's wrap budget, the body width left of the
     * model over {@link UltraStyle#BODY_GLYPH_PX}.
     */
    private static final int MODEL_LINE_CHARS = UltraStyle.bodyTextFitPx(UltraStyle.MENU_MODEL_W,
            ModelPreview.MENU_STANDARD.x()) / UltraStyle.BODY_GLYPH_PX;
    /**
     * Text room in a three-column card on a model page whose four-column filter rows widen the menu to 452px: three
     * equal 108px cells (4.7.85).
     */
    private static final int MODEL_COL3_LABEL_PX = UltraStyle.labelMaxWidth(108);
    /** Text room in a three-column card on a page with no model (three clean 129px cells). */
    private static final int COL3_CARD_LABEL_PX = UltraStyle.labelMaxWidth(129);

    /** Cards {@link #placePartCards} draws (non-blank, with an id). */
    private static int countCards(List<String> cards) {
        int n = 0;
        for (String card : cards) {
            if (card != null && !card.isBlank() && !card.split("\t", -1)[0].trim().isBlank()) {
                n++;
            }
        }
        return n;
    }

    /** Filter width: three 98px buttons in a row (at least 80px, 8px apart). */
    private static final int FILTER_W = 98;

    /**
     * Slot filters (P-02), four per row (4.7.85, X5; were three); the current one is green. Each re-renders the list
     * from page 1. Body parts puts Find a part and Part colors in the two free cells of the second row.
     */
    private static void placeFilterRow(UltraScreenSpec spec, String current) {
        List<String> filters = CosmeticBodyPartService.FILTERS;
        for (int i = 0; i < filters.size(); i++) {
            String f = filters.get(i);
            boolean on = f.equals(current);
            int x = UltraStyle.COL_L + (i % 4) * COL4_STEP;
            String label = CosmeticBodyPartService.filterLabel(f);
            spec.button("all".equals(f) ? "page:bodyparts:0" : "page:bodyparts:0:" + f,
                    on ? UltraStyle.confirm(label) : UltraStyle.LABEL + label,
                    on ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_NORMAL,
                    x, spec.row(), COL4_W);
            if (i % 4 == 3 || i == filters.size() - 1) {
                spec.rowGap();
            }
        }
    }

    /**
     * Piece cards, three to a row (4.7.85, X5; were two). On: green, tap turns it off. Owned: tap turns it on.
     * Locked: gray with its price on the button (P-02), tap opens the confirm page under {@code token}. Labels are
     * fitted to one cell ({@code model}: the Body parts shop beside the model; else the Find page); a price always
     * stays whole.
     */
    private static void placePartCards(UltraScreenSpec spec, List<String> cards, String token, boolean model) {
        int labelPx = model ? MODEL_COL3_LABEL_PX : COL3_CARD_LABEL_PX;
        int placed = 0;
        for (String card : cards) {
            if (card == null || card.isBlank()) {
                continue;
            }
            String[] p = card.split("\t", -1);
            String id = p.length > 0 ? p[0].trim() : "";
            String name = p.length > 1 ? p[1].trim() : id;
            String state = p.length > 2 ? p[2].trim() : "";
            String price = p.length > 4 ? p[4].trim() : "";
            if (id.isBlank()) {
                continue;
            }
            String action = "do:bodypart_toggle:" + id;
            String label;
            String style;
            if ("E".equals(state)) {
                String on = name + " - Equipped";
                label = UltraStyle.confirm(UltraStyle.textWidthPx(on) <= labelPx ? on : UltraStyle.clipPlain(name, labelPx));
                style = UltraStyle.STYLE_CONFIRM;
            } else if ("L".equals(state)) {
                // The standard-button caption when it fits the cell, else the name cut further (price kept).
                String full = priced(name, price.isEmpty() ? "Locked" : price);
                label = UltraStyle.dim(UltraStyle.textWidthPx(full) <= labelPx ? full
                        : pricedPx(name, price.isEmpty() ? "Locked" : price, labelPx));
                style = UltraStyle.STYLE_DIM;
                action = "page:part_ask:" + token + ":" + id;
            } else {
                label = UltraStyle.LABEL + UltraStyle.clipPlain(name, labelPx);
                style = UltraStyle.STYLE_NORMAL;
            }
            int col = placed % 3;
            spec.button(action, label, style, UltraStyle.COL_L + col * (FILTER_W + UltraStyle.BTN_PAD), spec.row(),
                    FILTER_W);
            if (col == 2) {
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 3 != 0) {
            spec.rowGap();
        }
    }

    /** {@link #priced} for a cell with {@code labelPx} of text room: the name is cut, the price stays whole. */
    static String pricedPx(String name, String price, int labelPx) {
        String suffix = " " + price;
        String full = name + suffix;
        if (UltraStyle.textWidthPx(full) <= labelPx) {
            return full;
        }
        String cut = name;
        while (cut.length() > 1 && UltraStyle.textWidthPx(cut + ".." + suffix) > labelPx) {
            cut = cut.substring(0, cut.length() - 1).trim();
        }
        return cut + ".." + suffix;
    }

    /** {@code Wings feather 5 Iron}; the name is cut short so the price always fits the button. */
    static String priced(String name, String price) {
        String suffix = " " + price;
        String full = name + suffix;
        if (UltraStyle.fitsButton(full)) {
            return full;
        }
        String cut = name;
        while (cut.length() > 1 && !UltraStyle.fitsButton(cut + ".." + suffix)) {
            cut = cut.substring(0, cut.length() - 1).trim();
        }
        return cut + ".." + suffix;
    }

    /**
     * Find a body part (P-03): search box, the 5 recent searches, and matches, at most
     * {@link CosmeticBodyPartService#FIND_CAP}, 8 per page. Filtering runs on the server. A client
     * without text input gets the slot filters instead of a box it cannot type in.
     */
    private static void openBodyPartFind(ServerPlayer player, int page) {
        UltraScreenSpec spec = sub(player, page > 0 ? PAGE_FIND + ":" + page : PAGE_FIND, false)
                .line(UltraStyle.header("Find a body part"));
        boolean typing = com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.takesTextInput(player);
        String query = CosmeticBodyPartService.lastQuery(player);
        if (!typing) {
            spec.line(UltraStyle.LABEL + "Typing a search needs the Legacy Mechanics client. Pick a group instead:");
            spec.buttonsAfterLines();
            placeFilterRow(spec, "");
            spec.back();
            spec.send(player);
            return;
        }
        List<String> matches = CosmeticBodyPartService.find(query);
        int total = matches.size();
        List<String> shown = matches.subList(0, Math.min(total, CosmeticBodyPartService.FIND_CAP));
        int pages = Math.max(1, (shown.size() + CosmeticBodyPartService.CARDS_PER_PAGE - 1)
                / CosmeticBodyPartService.CARDS_PER_PAGE);
        int pg = Math.min(pages - 1, Math.max(0, page));
        if (query.isEmpty()) {
            spec.line(UltraStyle.LABEL + "Type part of a name, like wings or tail, then tap Search.");
        } else if (total == 0) {
            spec.line(UltraStyle.LABEL + "No parts matching '" + query + "'. Try a shorter word.");
        } else {
            spec.labelValue("Results for '" + query + "'", total > shown.size()
                    ? "first " + shown.size() + " of " + total + " - type more to narrow it"
                    : total + (total == 1 ? " part" : " parts") + (pages > 1 ? ", page " + (pg + 1) + "/" + pages : ""));
        }
        spec.buttonsAfterLines();
        String input = "input:bodypart_query";
        spec.textField(input, query, "e.g. horns", UltraStyle.COL_L, spec.row(),
                        UltraStyle.PANEL_W - UltraStyle.COL_L * 2, UltraStyle.BTN_H, 32)
                .rowGap();
        spec.buttonBound("do:bodypart_find", UltraStyle.confirm("Search"), UltraStyle.STYLE_CONFIRM, input).rowGap();
        List<String> recent = CosmeticBodyPartService.recentSearches(player);
        for (int i = 0; i < recent.size(); i++) {
            String r = "Recent: " + recent.get(i);
            String label = UltraStyle.LABEL + (UltraStyle.fitsButton(r) ? r : UltraStyle.buttonText(recent.get(i)));
            if (i % 2 == 0) {
                spec.buttonLeft("do:bodypart_find_recent:" + i, label, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight("do:bodypart_find_recent:" + i, label, UltraStyle.STYLE_NORMAL);
                spec.rowGap();
            }
        }
        if (recent.size() % 2 == 1) {
            spec.rowGap();
        }
        int from = pg * CosmeticBodyPartService.CARDS_PER_PAGE;
        int to = Math.min(shown.size(), from + CosmeticBodyPartService.CARDS_PER_PAGE);
        placePartCards(spec, CosmeticBodyPartService.cards(player, shown.subList(Math.min(from, to), to)), "find",
                false);
        if (pg > 0) {
            spec.buttonLeft("page:" + PAGE_FIND + ":" + (pg - 1), UltraStyle.LABEL + "Prev", UltraStyle.STYLE_NORMAL);
        }
        if (pg + 1 < pages) {
            String next = "page:" + PAGE_FIND + ":" + (pg + 1);
            if (pg > 0) {
                spec.buttonRight(next, UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonLeft(next, UltraStyle.LABEL + "Next", UltraStyle.STYLE_NORMAL);
            }
            spec.rowGap();
        } else if (pg > 0) {
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /**
     * Part colors - per-channel overrides for the four DMZUltra part channels
     * (own/trim/horn/light). Each row opens that channel's swatch page; picking a swatch
     * saves immediately and re-syncs the model (menu preview + world).
     */
    private static void openBodyColors(ServerPlayer player, String pageId) {
        String[] bits = pageId == null ? new String[0] : pageId.split(":", -1);
        if (bits.length >= 2 && CosmeticBodyPartService.isColorChannel(bits[1])) {
            int swatchPage = 0;
            if (bits.length > 2) {
                try {
                    swatchPage = Integer.parseInt(bits[2].trim());
                } catch (NumberFormatException ignored) {
                    swatchPage = 0;
                }
            }
            openBodyColorSwatches(player, bits[1].trim().toLowerCase(Locale.ROOT), swatchPage);
            return;
        }
        UltraScreenSpec spec = sub(player, "bodycolors", true);
        appendCompactLines(spec, CharacterServicesGuiApi.linesForPage(player, "bodycolors"));
        spec.buttonsAfterLines();
        ModelPreview.rotateButton(spec, player, "bodycolors");
        // 4.7.84 (C-6): one button per color - "Main color - Default" / "Trim color - #E23B3B" - two to a row.
        int placed = 0;
        for (String channel : CosmeticBodyPartService.COLOR_CHANNELS) {
            String value = CosmeticBodyPartService.partColorValue(player, channel);
            String action = "page:bodycolors:" + channel + ":0";
            String label = UltraStyle.LABEL + channelLabel(channel) + " - " + value;
            if (placed % 2 == 0) {
                spec.buttonLeft(action, label, UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonRight(action, label, UltraStyle.STYLE_NORMAL);
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /** 4.7.84 (C-9): the own channel reads "Main color"; the others keep their names (Trim, Horn, Glow color). */
    static String channelLabel(String channel) {
        return "own".equalsIgnoreCase(channel) ? "Main color" : CosmeticBodyPartService.colorChannelLabel(channel);
    }

    /** 4.7.67 "Pick any color" field and wheel on a part color swatch page. */
    static final String PICK_INPUT = "input:bodycolor_hex";
    static final String PICK_WHEEL = "input:bodycolor_wheel";

    /**
     * Preset swatch grid for one channel. 4.7.85 (X5): one body line (the color now and that a swatch saves at once),
     * the swatches four to a row, the wheel with the hex field and Apply beside it, then Reset and the page button on
     * one row, so the page fits the 300 px height budget.
     */
    private static void openBodyColorSwatches(ServerPlayer player, String channel, int page) {
        int pages = CosmeticBodyPartService.colorPageCount();
        int pg = Math.min(pages - 1, Math.max(0, page));
        // 4.7.67: any color, typed (KaiPath and the LM client) or from the wheel (LM client).
        boolean typing = com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.takesTextInput(player);
        boolean wheel = typing && com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.takesColorWheel(player);
        UltraScreenSpec spec = sub(player, "bodycolors:" + channel + ":" + pg, true);
        String now = CosmeticBodyPartService.partColorValue(player, channel);
        if (typing) {
            // The hex field, the wheel and Apply explain themselves; the line says what a swatch tap does.
            spec.line(UltraStyle.labelValue(channelLabel(channel), now) + UltraStyle.LABEL + " - swatches save at once");
        } else {
            spec.labelValue(channelLabel(channel), now);
            spec.line(UltraStyle.LABEL + "Pick a swatch. It saves immediately.");
            spec.line(UltraStyle.LABEL + "Typed fields need the Legacy Mechanics client. Until then pick a swatch.");
        }
        spec.buttonsAfterLines();
        ModelPreview.rotateButton(spec, player, "bodycolors:" + channel + ":" + pg);
        int placed = 0;
        for (CosmeticBodyPartService.Preset preset : CosmeticBodyPartService.colorPresets(pg)) {
            String action =
                    "do:bodypart_color:" + channel + ":" + String.format(Locale.ROOT, "%06x", preset.rgb() & 0xFFFFFF);
            String label = UltraStyle.LABEL + UltraStyle.clipPlain(preset.name(), COL4_SWATCH_LABEL_PX);
            placeCol4(spec, placed, action, label, UltraStyle.STYLE_NORMAL);
            placed++;
        }
        if (placed % 4 != 0) {
            spec.rowGap();
        }
        if (typing) {
            // Pick any color (4.7.67): the hex field (a color square shows what is typed), Apply through the same
            // do:bodypart_color path as a swatch, and on the LM client a wheel that fills the field. 4.7.85: the
            // field and Apply sit beside the wheel, in its row.
            String input = PICK_INPUT;
            Integer rgb = CosmeticBodyPartService.partColor(player, channel);
            int row = spec.row();
            if (wheel) {
                spec.colorWheel(PICK_WHEEL, input, UltraStyle.COL_L, spec.row(), 56);
            }
            int fieldX = wheel ? WHEEL_FIELD_X : UltraStyle.COL_L;
            int fieldW = wheel ? WHEEL_FIELD_W : UltraStyle.BTN_W;
            spec.textField(input, rgb == null ? "" : CosmeticBodyPartService.hex(rgb), "#rrggbb", fieldX, row,
                    fieldW, UltraStyle.BTN_H, 9);
            spec.colorPreview(input);
            spec.buttonBound("do:bodypart_color:" + channel + ":", UltraStyle.confirm("Apply this color"),
                    UltraStyle.STYLE_CONFIRM, wheel ? WHEEL_APPLY_X : UltraStyle.COL_R, row,
                    wheel ? WHEEL_APPLY_W : UltraStyle.BTN_W, input);
            spec.setRow(row + (wheel ? 56 : UltraStyle.BTN_H) + UltraStyle.BTN_GAP);
        }
        // Reset and the page button share a row (one page button on each of the two swatch pages).
        spec.buttonLeft(
                "do:bodypart_color_reset:" + channel,
                UltraStyle.confirm("Reset to natural look"),
                UltraStyle.STYLE_CONFIRM);
        boolean prev = pg > 0;
        boolean next = pg + 1 < pages;
        if (prev != next) {
            spec.buttonRight("page:bodycolors:" + channel + ":" + (prev ? pg - 1 : pg + 1),
                    UltraStyle.LABEL + (prev ? "Prev" : "Next"), UltraStyle.STYLE_NORMAL);
        }
        spec.rowGap();
        if (prev && next) {
            spec.buttonLeft(
                    "page:bodycolors:" + channel + ":" + (pg - 1),
                    UltraStyle.LABEL + "Prev",
                    UltraStyle.STYLE_NORMAL);
            spec.buttonRight(
                    "page:bodycolors:" + channel + ":" + (pg + 1),
                    UltraStyle.LABEL + "Next",
                    UltraStyle.STYLE_NORMAL);
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /** Text room in a swatch cell: four equal 80px cells beside the model, the menu widened to 452px (4.7.85). */
    private static final int COL4_SWATCH_LABEL_PX = UltraStyle.labelMaxWidth(UltraStyle.BTN_MIN_W);
    /**
     * Beside the 56px wheel (4.7.85), on the legacy grid: the hex field at 80 (70 wide) and Apply at 156 (84 wide).
     * The 452px menu scales them to clean cells right of the wheel: the field about 106px, Apply 127px.
     */
    private static final int WHEEL_FIELD_X = 80;
    private static final int WHEEL_FIELD_W = 70;
    private static final int WHEEL_APPLY_X = 156;
    private static final int WHEEL_APPLY_W = 84;

    /**
     * Story tab: saga reset (4.7.84, C-8; 4.8.12). Only the sagas you have completed, each a Reset button with its
     * price ({@link Offer#rowDetail()}); A to Z. A saga whose completion you bought has no reset, so it is not listed.
     */
    private static void openSagaReset(ServerPlayer player, int page) {
        List<Offer> offers = new ArrayList<>();
        List<Offer> loaded = SagaResetService.offers(player);
        if (loaded != null) {
            offers.addAll(loaded);
        }
        offers.sort(Comparator.comparingInt(UltraCharacterScreens::sagaGroup));
        int total = offers.size();
        int pages = Math.max(1, (total + DISCOVERY_PER_PAGE - 1) / DISCOVERY_PER_PAGE);
        int pg = Math.min(pages - 1, Math.max(0, page));
        int from = pg * DISCOVERY_PER_PAGE;
        int to = Math.min(total, from + DISCOVERY_PER_PAGE);
        UltraScreenSpec spec = base(player, "reset:" + pg, "story", false)
                .line(UltraStyle.LABEL + "Reset a saga to play it again. Each one shows its price before you confirm.");
        if (pages > 1) {
            spec.line(UltraStyle.LABEL + "Page " + (pg + 1) + " of " + pages);
        }
        spec.notice("Clears that saga's progress. This cannot be undone.");
        if (!SagaResetConfig.get().enabled) {
            spec.line(UltraStyle.danger(SagaResetService.RESET_OFF))
                    .buttonsAfterLines();
            spec.back();
            spec.send(player);
            return;
        }
        if (total == 0) {
            spec.line(UltraStyle.dim("No sagas are loaded right now. Ask staff to check the saga data."));
        }
        spec.buttonsAfterLines();
        int placed = 0;
        for (int i = from; i < to; i++) {
            Offer offer = offers.get(i);
            if (offer == null || offer.id() == null || offer.id().isBlank()) {
                continue;
            }
            String action = "page:saga_confirm:" + offer.id();
            String label;
            String style;
            if (offer.resettable()) {
                // 4.7.81: a saga is an option (its confirm page warns and asks) - normal, not green.
                // 4.8.12: the row carries its price ("Reset Saiyan Saga - 3 Gold").
                label = UltraStyle.plain(sagaResetCaption(sagaName(offer.name()), offer.rowDetail()));
                style = UltraStyle.STYLE_NORMAL;
            } else {
                String state = switch (offer.status()) {
                    case COMPLETED -> "Done";
                    case IN_PROGRESS -> "In progress";
                    case LOCKED -> "Locked";
                    case NOT_STARTED -> "Not started";
                };
                label = UltraStyle.dim(sagaStateCaption(sagaName(offer.name()), state));
                style = UltraStyle.STYLE_DIM;
            }
            if (placed % 2 == 0) {
                spec.buttonLeft(action, label, style);
            } else {
                spec.buttonRight(action, label, style);
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        if (placed == 0) {
            spec.line(UltraStyle.dim("You haven't finished a saga yet. Finished sagas show here with their reset price."));
        }
        if (hasPurchasedSaga(player)) {
            spec.line(UltraStyle.dim("Sagas you bought stay completed for good, so they aren't listed."));
        }
        placePager(spec, "page:reset:", pg, pages);
        spec.back();
        spec.send(player);
    }

    /** {@code Reset Saiyan Saga - 3 Gold}, shortened to fit a half-width button; the name alone is the last resort. */
    static String sagaResetCaption(String name, String price) {
        String full = "Reset " + name + " - " + price;
        if (UltraStyle.fitsButton(full)) {
            return full;
        }
        String shortName = name.replaceAll("(?i)\s+saga$", "").trim();
        for (String c : new String[] {"Reset " + shortName + " - " + price, shortName + " - " + price}) {
            if (UltraStyle.fitsButton(c)) {
                return c;
            }
        }
        return UltraStyle.buttonText("Reset " + name);
    }

    private static boolean hasPurchasedSaga(ServerPlayer player) {
        for (Offer offer : SagaResetService.allOffers(player)) {
            if (com.dbzlegacy.adaptivedifficulty.quest.SagaSkipService.isPurchased(player, offer.id())) {
                return true;
            }
        }
        return false;
    }

    /** Sort group: 0 resettable (done, in progress), 1 locked, 2 not started. */
    private static int sagaGroup(Offer offer) {
        if (offer == null || offer.status() == null) {
            return 3;
        }
        if (offer.resettable()) {
            return 0;
        }
        return offer.status() == SagaResetService.Status.LOCKED ? 1 : 2;
    }

    /** 4.7.84 (C-9): "Bl Arc Arrancar" -> "Bleach: Arrancar Arc", "Bleach X" -> "Bleach: X"; other names unchanged. */
    static String sagaName(String name) {
        String n = name == null ? "" : name.trim();
        String low = n.toLowerCase(Locale.ROOT);
        if (low.startsWith("bl arc ") && n.length() > 7) {
            return "Bleach: " + n.substring(7).trim() + " Arc";
        }
        if (low.startsWith("bleach ") && !low.startsWith("bleach:") && n.length() > 7) {
            return "Bleach: " + n.substring(7).trim();
        }
        return n;
    }

    /**
     * {@code Android Saga - In progress}; when that does not fit a button, the name without "Saga"
     * ({@code Android - In progress}) so the dim button still says why (4.7.81). The name alone is the last resort.
     */
    static String sagaStateCaption(String name, String state) {
        String full = name + " - " + state;
        if (UltraStyle.fitsButton(full)) {
            return full;
        }
        String shortName = name.replaceAll("(?i)\\s+saga$", "").trim();
        String brief = shortName + " - " + state;
        return UltraStyle.fitsButton(brief) ? brief : UltraStyle.buttonText(name);
    }

    private static void openSagaConfirm(ServerPlayer player, String sagaId) {
        Offer offer = SagaResetService.findOffer(player, sagaId);
        UltraScreenSpec spec = sub(player, "saga_confirm:" + sagaId, false);
        appendCompactLines(spec, SagaResetService.confirmLines(player, sagaId));
        boolean bought = offer != null
                && com.dbzlegacy.adaptivedifficulty.quest.SagaSkipService.isPurchased(player, offer.id());
        boolean ready = offer != null
                && offer.resettable()
                && !bought
                && SagaResetConfig.get().enabled
                && offer.id() != null
                && !offer.id().isBlank();
        // 4.8.12: the same can't-afford notice as the race page (cost, balance, shortfall) and Confirm locked.
        String short_ = ready ? notEnoughCoinsLine(player, offer.cost()) : null;
        if (bought) {
            // confirmLines already said why; no reset option.
        } else if (!ready) {
            String why = offer == null
                    ? SagaResetService.NOT_LOADED
                    : offer.status() == SagaResetService.Status.LOCKED
                            ? SagaResetService.SAGA_LOCKED
                            : offer.status() == SagaResetService.Status.NOT_STARTED
                                    ? SagaResetService.NOTHING_TO_RESET
                                    : SagaResetService.RESET_OFF;
            spec.line(UltraStyle.danger(why));
        } else if (short_ != null) {
            spec.line(short_);
        }
        spec.buttonsAfterLines();
        if (short_ != null) {
            spec.offerGetMore(UltraStyle.Shortfall.COINS, null);
        }
        if (ready && short_ == null) {
            spec.button(
                            "do:saga_reset:" + offer.id(),
                            UltraStyle.danger("Confirm reset"),
                            UltraStyle.STYLE_DANGER)
                    .rowGap();
        }
        spec.back();
        spec.send(player);
    }

    /**
     * Remove Android ask page (4.7.84, C-8): what removing does, that it is free, and the Remove button. Anyone
     * without the upgrade lands on Home. The server still asks for a second tap within 10 seconds
     * ({@code AndroidConversion.remove}), so the page says so; the page stays open between the two taps.
     */
    private static void openAndroidRemoveConfirm(ServerPlayer player) {
        if (AndroidConversion.eligibility(player) != AndroidConversion.Eligibility.UPGRADED) {
            openHome(player);
            return;
        }
        UltraScreenSpec spec = sub(player, PAGE_ANDROID_REMOVE_CONFIRM, false)
                .line(UltraStyle.header("Remove Android"))
                .line(UltraStyle.LABEL + "Remove Android? Your Super and Legendary forms come back. Race, stats and"
                        + " progression stay.")
                .labelValue("Cost", "Free")
                .notice("Tap Remove Android, then tap it again within 10 seconds to finish.")
                .buttonsAfterLines();
        spec.button("do:" + UltraStyle.PAGE_ANDROID_REMOVE, UltraStyle.danger("Remove Android"), UltraStyle.STYLE_DANGER)
                .rowGap();
        spec.back();
        spec.send(player);
    }

    /**
     * Confirm step for paying to convert: states the action and the exact cost (or the existing
     * free reason) before anything is charged, and that removing Android later is free. Anyone who can't convert
     * lands on Home (4.7.84: the Android tab folded into Home).
     */
    private static void openAndroidConvertConfirm(ServerPlayer player) {
        if (AndroidConversion.eligibility(player) != AndroidConversion.Eligibility.ELIGIBLE) {
            openHome(player);
            return;
        }
        long due = CharacterServicesSystem.androidAmountDue(player);
        UltraScreenSpec spec = sub(player, "android_convert_confirm", false)
                .line(UltraStyle.header("Convert to Android"))
                .line(CharacterServicesGuiApi.androidCostLine(player))
                .line(UltraStyle.dim("Price: 1 Gold, plus 1 Gold per 100 levels."))
                .notice("Converting replaces your Super and Legendary forms with Android forms."
                        + " Removing Android later is free and restores them.");
        String short_ = notEnoughCoinsLine(player, due);
        if (short_ != null) {
            spec.line(short_);
        }
        spec.buttonsAfterLines();
        if (short_ != null) {
            spec.offerGetMore(UltraStyle.Shortfall.COINS, null);   // 4.7.85 (N6)
        }
        spec.button("do:android_self", UltraStyle.confirm("Confirm and pay"), UltraStyle.STYLE_CONFIRM)
                .rowGap();
        spec.back();
        spec.send(player);
    }

    /**
     * Staff picker, target actions, and named confirm pages. {@code page:} is not staff-gated
     * in {@link UltraGuiActions#requiresStaff}, so these routes refuse non-staff here.
     */
    static boolean isStaffAndroidPage(String page) {
        String lower = page == null ? "" : page.toLowerCase(Locale.ROOT);
        return lower.equals("android_staff")
                || lower.startsWith("android_staff:")
                || lower.startsWith("android_target:")
                || lower.startsWith("android_confirm:");
    }

    private static void openAndroidStaff(ServerPlayer player, int pageIndex) {
        ServerPlayer viewer = actingViewer(player);
        List<String> args = RivalGuiApi.onlinePlayerArgs(viewer);
        int total = args == null ? 0 : args.size();
        int pages = Math.max(1, (total + ANDROID_PICK_PER_PAGE - 1) / ANDROID_PICK_PER_PAGE);
        int pg = Math.min(pages - 1, Math.max(0, pageIndex));
        int from = pg * ANDROID_PICK_PER_PAGE;
        int to = Math.min(total, from + ANDROID_PICK_PER_PAGE);
        String pageId = pg > 0 ? "android_staff:" + pg : "android_staff";
        UltraScreenSpec spec = sub(player, pageId, false)
                .line(UltraStyle.LABEL + "Another player's Android")
                .line(UltraStyle.dim("Staff only. You will confirm before anything changes."))
                .labelValue(
                        "Online",
                        total + (pages > 1 ? " | page " + (pg + 1) + "/" + pages : ""));
        if (total == 0) {
            spec.line(UltraStyle.dim("Nobody else is online right now. Try again when other players are on."));
        }
        spec.buttonsAfterLines();
        int placed = 0;
        for (int i = from; i < to; i++) {
            String arg = args.get(i);
            String canonical = canonicalUuidArg(arg);
            if (canonical == null) {
                continue;
            }
            String name = UltraStyle.buttonText(playerName(viewer, canonical));
            String action = "page:android_target:" + canonical;
            if (placed % 2 == 0) {
                spec.buttonLeft(action, UltraStyle.confirm(name), UltraStyle.STYLE_CONFIRM);
            } else {
                spec.buttonRight(action, UltraStyle.confirm(name), UltraStyle.STYLE_CONFIRM);
                spec.rowGap();
            }
            placed++;
        }
        if (placed % 2 == 1) {
            spec.rowGap();
        }
        if (pg > 0) {
            spec.buttonLeft(
                    "page:android_staff:" + (pg - 1), UltraStyle.LABEL + "Prev", UltraStyle.STYLE_NORMAL);
        }
        if (pg + 1 < pages) {
            if (pg > 0) {
                spec.buttonRight(
                        "page:android_staff:" + (pg + 1),
                        UltraStyle.LABEL + "Next",
                        UltraStyle.STYLE_NORMAL);
            } else {
                spec.buttonLeft(
                        "page:android_staff:" + (pg + 1),
                        UltraStyle.LABEL + "Next",
                        UltraStyle.STYLE_NORMAL);
            }
            spec.rowGap();
        } else if (pg > 0) {
            spec.rowGap();
        }
        spec.back();
        spec.send(player);
    }

    private static void openAndroidTarget(ServerPlayer player, String targetArg) {
        String canonical = canonicalUuidArg(targetArg);
        if (canonical == null) {
            openAndroidStaff(player, 0);
            return;
        }
        ServerPlayer viewer = actingViewer(player);
        String name = playerName(viewer, canonical);
        ServerPlayer target = RivalGuiApi.resolveOnline(viewer, canonical);
        String state;
        if (target == null) {
            state = "Offline";
        } else if (AndroidConversion.isAndroidUpgraded(target)) {
            state = "Upgraded Android";
        } else {
            state = "Not an Android";
        }
        // Only the button that applies to this target - never both. Staff tools stay free.
        AndroidConversion.Eligibility targetState =
                target == null ? AndroidConversion.Eligibility.UNKNOWN : AndroidConversion.eligibility(target);
        UltraScreenSpec spec = sub(player, "android_target:" + canonical, false)
                .line(UltraStyle.LABEL + "Android tools for " + name)
                .labelValue("Player", name)
                .labelValue("Status", state);
        if (targetState == AndroidConversion.Eligibility.INELIGIBLE
                || targetState == AndroidConversion.Eligibility.ANDROID_RACE) {
            spec.line(UltraStyle.LABEL + "Android conversion is only for certain races, and "
                            + name + "'s race is not one of them.")
                    .line(UltraStyle.dim("Eligible races: " + AndroidConversion.eligibleRaceHint()));
        } else if (targetState == AndroidConversion.Eligibility.UNKNOWN && target != null) {
            spec.line(UltraStyle.dim("Their character is still loading. Reopen this page in a moment."));
        }
        spec.buttonsAfterLines();
        if (targetState == AndroidConversion.Eligibility.ELIGIBLE) {
            spec.button(
                            "page:android_confirm:convert:" + canonical,
                            UltraStyle.confirm("Convert Android"),
                            UltraStyle.STYLE_CONFIRM)
                    .rowGap();
        } else if (targetState == AndroidConversion.Eligibility.UPGRADED) {
            spec.button(
                            "page:android_confirm:remove:" + canonical,
                            UltraStyle.danger("Remove Android"),
                            UltraStyle.STYLE_DANGER)
                    .rowGap();
        }
        spec.back();
        spec.send(player);
    }

    private static void openAndroidConfirm(ServerPlayer player, String rest) {
        String raw = rest == null ? "" : rest.trim();
        boolean convert;
        String targetArg;
        if (raw.regionMatches(true, 0, "convert:", 0, 8)) {
            convert = true;
            targetArg = raw.substring(8).trim();
        } else if (raw.regionMatches(true, 0, "remove:", 0, 7)) {
            convert = false;
            targetArg = raw.substring(7).trim();
        } else {
            openAndroidStaff(player, 0);
            return;
        }
        String canonical = canonicalUuidArg(targetArg);
        if (canonical == null) {
            openAndroidStaff(player, 0);
            return;
        }
        String name = playerName(actingViewer(player), canonical);
        String page = "android_confirm:" + (convert ? "convert:" : "remove:") + canonical;
        UltraScreenSpec spec = sub(player, page, false)
                .line(UltraStyle.LABEL + (convert ? "Convert Android" : "Remove Android"))
                .labelValue("Player", name)
                .line(UltraStyle.LABEL
                        + (convert
                                ? "Convert " + name + " to Android?"
                                : "Remove the Android upgrade from " + name + "?"))
                .notice(convert
                        ? ANDROID_FORMS_LINE
                        : ANDROID_FORMS_LINE + " Race, stats, and progression stay.");
        spec.buttonsAfterLines();
        spec.button(
                        "do:android_staff:" + (convert ? "convert:" : "remove:") + canonical,
                        convert
                                ? UltraStyle.confirm("Confirm convert")
                                : UltraStyle.danger("Confirm remove"),
                        convert ? UltraStyle.STYLE_CONFIRM : UltraStyle.STYLE_DANGER)
                .rowGap();
        String backToPlayer = "page:android_target:" + canonical;
        spec.back();
        spec.send(player);
    }

    private static ServerPlayer actingViewer(ServerPlayer fallback) {
        ServerPlayer viewer = UltraScreenSpec.inspectViewer();
        return viewer != null ? viewer : fallback;
    }

    /** Staff gate uses the clicking viewer, including while inspecting another player. */
    private static boolean staffMayEditOthers(ServerPlayer fallback) {
        return StaffAccess.isStaff(actingViewer(fallback));
    }

    /** Preview forms is staff-only (4.7.55): the same check as {@link #staffMayEditOthers}. */
    static boolean staffMayPreviewForms(ServerPlayer fallback) {
        return StaffAccess.isStaff(actingViewer(fallback));
    }

    private static int parseStaffListPage(String page) {
        String raw = page == null ? "" : page.trim();
        int colon = raw.indexOf(':');
        if (colon < 0 || colon + 1 >= raw.length()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(raw.substring(colon + 1).trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String canonicalUuidArg(String arg) {
        if (arg == null || !arg.regionMatches(true, 0, "uuid:", 0, 5)) {
            return null;
        }
        try {
            return "uuid:" + UUID.fromString(arg.substring(5).trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String playerName(ServerPlayer viewer, String uuidArg) {
        String shown = UltraStyle.plain(RivalGuiApi.displayPickerArg(viewer, uuidArg));
        if (shown == null || shown.isBlank()) {
            return "Unknown player. Check the spelling and try again.";
        }
        return shown;
    }

    /** Append every non-blank line. Long lines wrap; overflow scrolls. */
    private static void appendCompactLines(UltraScreenSpec spec, List<String> lines) {
        appendCompactLines(spec, lines, false, false, false);
    }

    private static void appendCompactLines(UltraScreenSpec spec, List<String> lines, boolean skipCost) {
        appendCompactLines(spec, lines, skipCost, false, false);
    }

    private static void appendCompactLines(
            UltraScreenSpec spec, List<String> lines, boolean skipCost, boolean keepInk) {
        appendCompactLines(spec, lines, skipCost, keepInk, false);
    }

    /**
     * @param skipCost when true, omit {@code Cost ...} body lines. The page pins that price
     *     separately with {@link UltraStyle#labelValue} so it stays above the buttons.
     * @param keepInk 4.7.84: keep each line's own colors (a red warning stays red) instead of one gray.
     * @param blockedOnly 4.7.84: only the red "turned off / not for your rank" lines (the page writes its own copy).
     */
    private static void appendCompactLines(
            UltraScreenSpec spec, List<String> lines, boolean skipCost, boolean keepInk, boolean blockedOnly) {
        if (spec == null || lines == null) {
            return;
        }
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            String plain = UltraStyle.plain(line).trim();
            if (plain.isEmpty()) {
                continue;
            }
            // Skip robotic duplicates already covered by the page title line.
            String lower = plain.toLowerCase(Locale.ROOT);
            if (lower.startsWith("choose the race")
                    || lower.startsWith("pick a new fighting class")
                    || lower.startsWith("opens the appearance editor")
                    || lower.startsWith("race | class")
                    || lower.startsWith("rebuild your character")
                    || (skipCost && lower.startsWith("cost "))) {
                continue;
            }
            boolean red = line.startsWith(UltraStyle.DANGER);
            if (blockedOnly && !red) {
                continue;
            }
            spec.line(keepInk ? line : UltraStyle.LABEL + plain);
        }
    }
}
