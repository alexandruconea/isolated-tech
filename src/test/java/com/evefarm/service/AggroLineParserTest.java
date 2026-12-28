package com.evefarm.service;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AggroLineParserTest {

    private static Optional<String> attacker(String line) {
        return AggroLineParser.attack(line).map(AggroLineParser.Attack::attacker);
    }

    @Test
    void damageTakenNamesTheAttacker() {
        assertEquals(Optional.of("Lucifer Dramiel"), attacker("[ 2026.09.28 11:21:43 ] (combat) "
                + "<color=0xffcc0000><b>13</b> <color=0x77ffffff><font size=10>from</font> <b><color=0xffffffff>"
                + "Lucifer Dramiel</b><font size=10><color=0x77ffffff> - Hits\r"));
    }

    @Test
    void aMissIsAggroToo() {
        assertEquals(Optional.of("Lucifer Swordspine"),
                attacker("[ 2026.09.28 11:21:37 ] (combat) Lucifer Swordspine misses you completely"));
    }

    @Test
    void warpScramblesAndIncomingNeutsCount() {
        assertEquals(Optional.of("Lucifer Echo"), attacker("[ 2026.09.28 11:22:06 ] (combat) "
                + "<color=0xffffffff><b>Warp scramble attempt</b> <color=0x77ffffff><font size=10>from</font> "
                + "<color=0xffffffff><b>Lucifer Echo</b> <color=0x77ffffff><font size=10>to <b><color=0xffffffff>"
                + "</font>you!"));
        assertEquals(Optional.of("Lucid Sentinel"), attacker("[ 2026.09.28 11:39:23 ] (combat) "
                + "<color=0xffe57f7f><b>5 GJ</b><color=0x77ffffff><font size=10> energy neutralized </font><b>"
                + "<color=0xffffffff>Lucid Sentinel</b><color=0x77ffffff><font size=10> - Lucid Sentinel</font>"));
    }

    @Test
    void aPlayerIsToldApartByTheTickerOrTheShip() {
        assertEquals(Optional.of(new AggroLineParser.Attack("Some Pilot[TICK](Zirnitra)", true)),
                AggroLineParser.attack("[ 2026.09.28 11:21:43 ] (combat) <color=0xffcc0000><b>375</b> "
                        + "<color=0x77ffffff><font size=10>from</font> <b><color=0xffffffff>"
                        + "Some Pilot[TICK](Zirnitra)</b><font size=10><color=0x77ffffff> - Dark Blood Large EMP "
                        + "Smartbomb - Hits"));
        assertEquals(Optional.of(new AggroLineParser.Attack("Some Pilot (Sabre)", true)), AggroLineParser.attack(
                "[ 2026.09.28 11:21:43 ] (combat) Some Pilot (Sabre) misses you completely - 200mm AutoCannon II"));
        assertEquals(Optional.of(new AggroLineParser.Attack("Lucifer Dramiel", false)),
                AggroLineParser.attack("[ 2026.09.28 11:21:43 ] (combat) 13 from Lucifer Dramiel - Hits"));
    }

    @Test
    void capacitorTakenByAPlayerIsToldByItsColour() {
        String neut = "<b>100 GJ</b><color=0x77ffffff><font size=10> energy neutralized </font><b>"
                + "<color=0xffffffff>Some Pilot Proteus &lt;ABC&gt;</b><color=0x77ffffff><font size=10> - "
                + "Medium Energy Neutralizer II</font>";
        assertEquals(Optional.of(new AggroLineParser.Attack("Some Pilot Proteus <ABC>", true)),
                AggroLineParser.attack("[ 2026.09.28 11:39:23 ] (combat) <color=0xffe57f7f>" + neut));
        assertEquals(Optional.empty(),
                AggroLineParser.attack("[ 2026.09.28 11:39:23 ] (combat) <color=0xff7fffff>" + neut));
        assertEquals(Optional.of(new AggroLineParser.Attack("Some Pilot Punisher", true)),
                AggroLineParser.attack("[ 2026.09.28 11:39:23 ] (combat) <color=0xffe57f7f><b>-8 GJ</b> energy "
                        + "drained to Some Pilot Punisher - Small Knave Scoped Energy Nosferatu"));
        assertEquals(Optional.of(new AggroLineParser.Attack("Some Pilot Punisher <ABC>", true)),
                AggroLineParser.attack("[ 2026.09.28 11:39:23 ] (combat) Some Pilot Punisher &lt;ABC&gt; misses "
                        + "you completely - 200mm AutoCannon II"));
    }

    @Test
    void jammingIsAnAttack() {
        assertEquals(Optional.of(new AggroLineParser.Attack("Pith Communications Officer", false)),
                AggroLineParser.attack("[ 2026.09.28 11:39:23 ] (combat) You're jammed by Pith Communications "
                        + "Officer - Pith Exterminator"));
    }

    @Test
    void onlyALostCloakIsADecloak() {
        assertEquals(Optional.of("proximity to a nearby Amarr Trade Post"), AggroLineParser.decloakCause(
                "[ 2026.09.28 11:39:23 ] (notify) Your cloak deactivates due to proximity to a nearby Amarr "
                        + "Trade Post."));
        assertEquals(Optional.of("a pulse from a Mobile Observatory deployed by Some Pilot"),
                AggroLineParser.decloakCause("[ 2026.09.28 11:39:23 ] (notify) Your cloak deactivates due to a "
                        + "pulse from a Mobile Observatory deployed by Some Pilot."));
        assertEquals(Optional.empty(), AggroLineParser.decloakCause("[ 2026.09.28 11:39:23 ] (notify) Your "
                + "cloaking systems are unable to activate due to your ship being within 2000 meters of the "
                + "nearby Stargate."));
        assertEquals(Optional.empty(), AggroLineParser.decloakCause(
                "[ 2026.09.28 11:39:23 ] (None) Your cloak deactivates due to proximity to a nearby Astero."));
        assertEquals(Optional.empty(), AggroLineParser.decloakCause("  Listener: Malpais Legate"));
    }

    @Test
    void ourOwnShotsRepairsAndOtherLinesAreNotAggro() {
        assertEquals(Optional.empty(), attacker(
                "[ 2026.09.28 11:21:44 ] (combat) 212 to Lucifer Dramiel - Small Focused Beam Laser II - Penetrates"));
        assertEquals(Optional.empty(), attacker(
                "[ 2026.09.28 11:21:44 ] (combat) Malpais Legate misses Renewing Rodiva completely - Small Focused Beam Laser II"));
        assertEquals(Optional.empty(), attacker(
                "[ 2026.09.28 11:21:45 ] (combat) 64 remote armor repaired by Nozeu - Small Remote Armor Repairer II"));
        assertEquals(Optional.empty(), attacker(
                "[ 2026.09.28 11:21:45 ] (combat) 30 GJ energy neutralized Lucid Sentinel - Small Energy Neutralizer II"));
        assertEquals(Optional.empty(), attacker(
                "[ 2026.09.28 11:21:46 ] (notify) Lucifer Dramiel misses you completely"));
        assertEquals(Optional.empty(), attacker("  Listener: Malpais Legate"));
    }
}
