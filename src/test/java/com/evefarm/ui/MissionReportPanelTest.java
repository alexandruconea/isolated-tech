package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.WalletJournalDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.LoyaltyApi;
import com.evefarm.model.JournalEntry;
import com.evefarm.service.MissionIncome.Period;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.JLabel;
import java.awt.Component;
import java.util.List;

import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockConstruction;

class MissionReportPanelTest {

    private static final long PILOT = 42;
    private static final int AGENT = 3_014_399;

    private MissionReportPanel page;

    private static JournalEntry paid(long id, String kind, double amount) {
        return new JournalEntry(id, "2026-10-28T20:55:10Z", kind, amount, 0, "", "", AGENT, (int) PILOT, 0, null);
    }

    private void open(JournalEntry... entries) {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Pilot", List.of(), "owner");
        new SettingsDao(database).set(SettingsDao.MISSION_REPORT_PERIOD, Period.ALL_TIME.name());
        new WalletJournalDao(database).saveForCharacter(PILOT, List.of(entries));
        try (MockedConstruction<EsiHttpClient> ignoredClient = mockConstruction(EsiHttpClient.class);
             MockedConstruction<LoyaltyApi> ignoredApi = mockConstruction(LoyaltyApi.class)) {
            AppContext context = new AppContext(database);
            runInTheWindow(() -> {
                page = new MissionReportPanel(context, target -> {
                });
                page.onShown();
            });
        }
    }

    private List<String> cutTexts() {
        return Parts.all(page, CardPanel.class).stream().filter(Component::isVisible)
                .flatMap(card -> Parts.all(card, JLabel.class).stream())
                .filter(label -> label.getWidth() < label.getPreferredSize().width).map(JLabel::getText).toList();
    }

    @Test
    void theSummaryHasRoomForTensOfBillions() throws Exception {
        open(paid(1, "agent_mission_reward", 20_000_000_000.0),
                paid(2, "agent_mission_time_bonus_reward", 12_345_678_901.0), paid(3, "bounty_prizes", 9_876_543_210.0));
        Parts.until(() -> Parts.texts(page).contains("42,222,222,111.00 ISK"), () -> Parts.texts(page));

        runInTheWindow(() -> {
            page.setSize(1_400, 900);
            for (int pass = 0; pass < 5; pass++) {
                Parts.layOut(page);
            }
            assertEquals(List.of(), cutTexts());
        });
    }

    @Test
    void theSummaryGrowsWithTheLettersOfTheScreenItIsShownOn() throws Exception {
        open(paid(1, "bounty_prizes", 1), paid(2, "agent_mission_reward", 42_222_222_110.0));
        Parts.until(() -> Parts.texts(page).contains("42,222,222,111.00 ISK"), () -> Parts.texts(page));

        runInTheWindow(() -> {
            page.setSize(1_400, 900);
            Parts.all(page, CardPanel.class).stream().flatMap(card -> Parts.all(card, JLabel.class).stream())
                    .forEach(label -> label.setFont(label.getFont().deriveFont(label.getFont().getSize2D() * 1.2f)));
            for (int pass = 0; pass < 5; pass++) {
                Parts.layOut(page);
            }
            assertEquals(List.of(), cutTexts());
        });
    }
}
