package com.coffeeshop.coffeeshopmanagement.controller;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The question about another shop on this computer is built like the first-run page and can only be answered "no" by leaving. */
public class OtherShopDialogTest {

    private static String read(String path) throws IOException {
        return Files.readString(Paths.get(path), StandardCharsets.UTF_8);
    }

    @Test
    public void itUsesTheFirstRunLookAndNoNewStyleRules() throws IOException {
        String dialog = read("src/main/java/com/coffeeshop/coffeeshopmanagement/controller/OtherShopDialog.java");
        for (String rule : new String[]{"firstrun-pane", "firstrun-title", "firstrun-lead", "firstrun-form", "firstrun-note"}) {
            assertTrue(rule, dialog.contains("\"" + rule + "\""));
        }
        assertFalse("no font size or colour in code: the sheet decides (TODO 5.44)", dialog.contains("setStyle(") || dialog.contains("setFont("));
    }

    @Test
    public void noAndTheCloseButtonLeaveWithoutMakingAShop() throws IOException {
        String dialog = read("src/main/java/com/coffeeshop/coffeeshopmanagement/controller/OtherShopDialog.java");
        assertTrue("\"No\" is the close button: Esc and the X reach it", dialog.contains("app.othershop.no\"), ButtonData.CANCEL_CLOSE"));
        assertTrue("only the green button gives true", dialog.contains("dialog.setResultConverter(type -> type == yes)"));
        assertTrue("both folders are shown", dialog.contains("path(oldShop)") && dialog.contains("path(thisFolder)"));
    }

    @Test
    public void everyTextOfTheQuestionExistsInBothLanguages() throws IOException {
        for (String language : new String[]{"en", "vi"}) {
            String texts = read("src/main/resources/i18n/messages_" + language + ".properties");
            for (String key : new String[]{"title", "lead", "old", "new", "note", "yes", "no"}) {
                assertTrue(language + " app.othershop." + key, texts.contains("app.othershop." + key + "="));
            }
            assertFalse("the old one-box text is gone", texts.contains("app.othershop.message="));
        }
    }
}
