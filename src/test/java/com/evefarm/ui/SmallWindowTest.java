package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.LoyaltyApi;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static com.evefarm.ui.base.Parts.layOut;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockConstruction;

class SmallWindowTest {

    private static void everythingIsInSight(Function<AppContext, JComponent> page, String... expected)
            throws Exception {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        AppContext context;
        try (MockedConstruction<EsiHttpClient> ignoredClient = mockConstruction(EsiHttpClient.class);
             MockedConstruction<LoyaltyApi> ignoredApi = mockConstruction(LoyaltyApi.class)) {
            context = new AppContext(database);
        }
        List<String> names = new ArrayList<>();
        List<String> hidden = new ArrayList<>();
        JComponent[] shown = new JComponent[1];
        SwingUtilities.invokeAndWait(() -> {
            shown[0] = page.apply(context);
            shown[0].setSize(980, 600);
        });
        for (int pass = 0; pass < 5; pass++) {
            SwingUtilities.invokeAndWait(() -> layOut(shown[0]));
        }
        SwingUtilities.invokeAndWait(() -> look(shown[0], names, hidden));
        assertEquals(List.of(), hidden);
        assertTrue(names.containsAll(List.of(expected)), names::toString);
    }

    private static void look(Container parent, List<String> names, List<String> hidden) {
        for (Component child : parent.getComponents()) {
            if (!child.isVisible() || child instanceof JScrollPane) {
                continue;
            }
            if (child instanceof JComboBox || child instanceof JTextField
                    || child instanceof AbstractButton button && !button.getText().isBlank()) {
                JComponent control = (JComponent) child;
                String name = child instanceof AbstractButton button ? button.getText()
                        : child.getClass().getSimpleName() + " " + control.getToolTipText();
                names.add(name);
                if (control.getWidth() == 0 || !control.getVisibleRect().getSize().equals(control.getSize())) {
                    hidden.add(name);
                }
            } else if (child instanceof Container container) {
                look(container, names, hidden);
            }
        }
    }

    @Test
    void theHintOfTheCalculatorIsReadToTheEnd() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JComponent card = new IndustryResultCard().component();
            card.setSize(270, 200);
            layOut(card);
            Component hint = card.getComponent(0);
            assertTrue(hint.getWidth() >= hint.getPreferredSize().width, hint::toString);
        });
    }

    @Test
    void tracker() throws Exception {
        everythingIsInSight(TrackerPanel::new, "Show", "Skill Point Filters...", "Manage Snapshots...");
    }

    @Test
    void lpStoreOffers() throws Exception {
        everythingIsInSight(LpStorePanel::new, "Show Offers", "LP History...", "Record Purchase...", "Load...");
    }

    @Test
    void lpStoreReport() throws Exception {
        everythingIsInSight(context -> new MissionReportPanel(context, target -> {
        }), "Today", "Save Report...");
    }

    @Test
    void npcKills() throws Exception {
        everythingIsInSight(context -> new KillsPanel(context.tableServices, context.characterService,
                context.killService, context.killsReportService), "Show", "Export PDF...", "All Profiles");
        everythingIsInSight(context -> new SpawnsPanel(context.tableServices, context.officerService),
                "Save as .txt...");
        everythingIsInSight(context -> new OfficersPanel(context.tableServices, context.officerService,
                context.killService), "Scan Gamelogs", "Add...", "Save");
    }

    @Test
    void whatToBuild() throws Exception {
        everythingIsInSight(context -> new WhatToBuildPanel(context.tableServices, context.settingsDao,
                context.buildRankingService, context.characterService, () -> null, ranked -> {
        }), "Other", "JComboBox Show only one category of products, such as Ship or Charge");
    }

    @Test
    void planetary() throws Exception {
        everythingIsInSight(context -> new PlanetaryPanel(context.planetaryService, context.characterService,
                context.settingsDao, context.itemIconService), "Only colonies that need attention", "Back to Now");
    }

    @Test
    void planetPlanner() throws Exception {
        for (int tab = 0; tab < 3; tab++) {
            int shown = tab;
            everythingIsInSight(context -> {
                PlanetPlannerPanel page = new PlanetPlannerPanel(context);
                sideTabs(page).setSelectedIndex(shown);
                return page;
            }, "Browse...", "Only", "Extraction and Tax...", "After tax and fees", "Refresh Prices",
                    "JComboBox What your colonies are going to make");
        }
    }

    @Test
    void planetSchematics() throws Exception {
        everythingIsInSight(context -> new PlanetSchemaPanel(context, typeId -> {
        }, typeId -> {
        }), "Browse...", "Dim what isn't there");
    }

    @Test
    void planetTemplates() throws Exception {
        everythingIsInSight(PlanetTemplatesPanel::new, "New Template...", "Import...", "Paste", "Find Templates",
                "Template Folder...", "Browse...", "Only what fits there");
    }

    @Test
    void whatToMine() throws Exception {
        everythingIsInSight(context -> new OreValuesPanel(context, typeId -> {
        }), "Refresh Prices", "Improved grades", "Pochven", "After tax and fees",
                "JComboBox Show only what is found near this empire");
        everythingIsInSight(context -> {
            OreValuesPanel page = new OreValuesPanel(context, typeId -> {
            });
            sideTabs(page).setSelectedIndex(4);
            return page;
        }, "Refresh Prices", "After tax and fees");
    }

    @Test
    void refining() throws Exception {
        for (int tab = 0; tab < 3; tab++) {
            int shown = tab;
            everythingIsInSight(context -> {
                RefiningPanel page = new RefiningPanel(context, typeId -> {
                });
                sideTabs(page).setSelectedIndex(shown);
                return page;
            }, "Refresh Prices", "After tax and fees");
        }
    }

    @Test
    void priceHistory() throws Exception {
        everythingIsInSight(PriceHistoryPanel::new, "Refresh Prices", "3 months", "All", "Hide outliers", "Forecast",
                "Lowest to highest");
    }

    @Test
    void compareMarkets() throws Exception {
        everythingIsInSight(context -> new CompareMarketsPanel(context, typeId -> {
        }), "Refresh Prices", "JComboBox Compare one more trade hub or region");
    }

    @Test
    void skills() throws Exception {
        everythingIsInSight(SkillsPanel::new, "From Skill Queue", "Copy as Text");
    }

    @Test
    void clones() throws Exception {
        everythingIsInSight(context -> new ClonesPanel(context.cloneService, context.characterService,
                context.itemIconService), "CharacterCombo null");
    }

    @Test
    void standings() throws Exception {
        everythingIsInSight(context -> new StandingsPanel(context.tableServices, context.settingsDao,
                context.agentImportService, context.standingService, agent -> {
        }), "Save...", "Load...");
    }

    @Test
    void agents() throws Exception {
        everythingIsInSight(context -> new AgentsPanel(context.tableServices, context.agentService,
                context.agentImportService, context.settingsDao, agent -> {
        }), "Refresh Agent Data...", "Show on Map");
    }

    @Test
    void map() throws Exception {
        everythingIsInSight(SmallWindowTest::map, "My characters", "Thera and Turnur", "Avoid",
                "JComboBox The security status of each system");
        everythingIsInSight(context -> {
            StarMapPanel map = map(context);
            sideTabs(map).setSelectedIndex(2);
            return map;
        }, "Clear", "Thera", "Turnur", "JComboBox The fewest jumps");
    }

    private static StarMapPanel map(AppContext context) {
        return new StarMapPanel(context, agent -> {
        });
    }

    private static JTabbedPane sideTabs(Container parent) {
        for (Component child : parent.getComponents()) {
            JTabbedPane found = child instanceof JTabbedPane tabs ? tabs
                    : child instanceof Container container ? sideTabs(container) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    void abyss() throws Exception {
        everythingIsInSight(context -> new AbyssPanel(context, (title, text) -> {
        }), "Open the run window after each run");
    }
}
