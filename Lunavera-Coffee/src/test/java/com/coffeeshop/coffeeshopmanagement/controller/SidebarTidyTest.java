package com.coffeeshop.coffeeshopmanagement.controller;

import com.coffeeshop.coffeeshopmanagement.util.I18n;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

/**
 * The sidebar of every screen: the buttons of an ordinary shift stay in sight and the rest wait behind "Thêm công cụ", so a new
 * employee meets four buttons and not eleven. No window is opened: the grouping is checked through its ids and its source.
 */
public class SidebarTidyTest {

    private static final Path SIDEBAR = Path.of("src", "main", "java", "com", "coffeeshop", "coffeeshopmanagement", "controller", "SidebarExtras.java");

    @Test
    public void theButtonsOfAnOrdinaryShiftAreNotHidden() {
        for (String everyday : new String[] {SidebarExtras.SHIFT_BUTTON_ID, SidebarExtras.CLOCK_BUTTON_ID, SidebarExtras.LOCK_BUTTON_ID,
                SidebarExtras.HELP_BUTTON_ID}) {
            assertFalse(everyday + " stays in sight", SidebarExtras.MORE_IDS.contains(everyday));
        }
    }

    @Test
    public void theRestWaitBehindTheMoreButtonAndNoIdIsListedTwice() {
        assertEquals(7, SidebarExtras.MORE_IDS.size());
        assertEquals(7, new java.util.HashSet<>(SidebarExtras.MORE_IDS).size());
        for (String hidden : new String[] {SidebarExtras.GIFT_BUTTON_ID, SidebarExtras.PIN_BUTTON_ID, SidebarExtras.BUTTON_ID,
                SidebarExtras.AUDIT_BUTTON_ID, SidebarExtras.EXPENSES_BUTTON_ID, SidebarExtras.VOUCHER_BUTTON_ID, SidebarExtras.PROMO_BUTTON_ID}) {
            assertTrue(hidden, SidebarExtras.MORE_IDS.contains(hidden));
        }
    }

    @Test
    public void everyScreenIsTidiedAfterTheExtrasAreAdded() throws IOException {
        String source = Files.readString(SIDEBAR, StandardCharsets.UTF_8);
        int add = source.indexOf("        addChangePasswordButton(root);\n        tidySidebar(root);\n    }");
        assertTrue("tidySidebar is the last step of addButtons", add > 0);
        assertTrue("safe to call twice", source.contains("pane.lookup(\"#\" + MORE_TOGGLE_ID) != null"));
    }

    @Test
    public void theToggleSpeaksBothLanguages() {
        for (String language : I18n.LANGUAGES) {
            I18n.setLanguage(language);
            assertFalse(language, I18n.t("sidebar.more").startsWith("!"));
            assertFalse(language, I18n.t("sidebar.less").startsWith("!"));
            assertNotEquals(I18n.t("sidebar.more"), I18n.t("sidebar.less"));
        }
        I18n.setLanguage(I18n.VI);
    }
}
