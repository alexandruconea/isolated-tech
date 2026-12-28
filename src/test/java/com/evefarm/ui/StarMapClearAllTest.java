package com.evefarm.ui;

import com.evefarm.ui.StarMapClearAll.Answer;
import com.evefarm.ui.base.Answers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class StarMapClearAllTest {

    @Test
    void nothingIsAskedWhenNothingYouMadeIsLost() {
        try (Answers answers = new Answers()) {
            assertEquals(Answer.EVERYTHING, inTheWindow(() -> StarMapClearAll.ask(null, 0, 0)));
            assertEquals(List.of(), answers.said());
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1 | 0 | This also removes your pin.",
            "3 | 0 | This also removes your 3 pins.",
            "0 | 1 | This also lets your routes go through the system you avoid now.",
            "0 | 2 | This also lets your routes go through the 2 systems you avoid now.",
            "3 | 2 | This also removes your 3 pins and lets your routes go through the 2 systems you avoid now."})
    void theQuestionSaysWhatIsLost(int pins, int avoided, String question) {
        try (Answers answers = new Answers().then(0)) {
            assertEquals(Answer.EVERYTHING, inTheWindow(() -> StarMapClearAll.ask(null, pins, avoided)));
            assertEquals(List.of(question), answers.said());
        }
    }

    @ParameterizedTest
    @CsvSource({"2, 0, EVERYTHING", "2, 1, ALL_BUT_THE_PINS", "2, 2, NOTHING", "2, -1, NOTHING", "0, 0, EVERYTHING",
            "0, 1, NOTHING", "0, -1, NOTHING"})
    void thePinsCanBeKeptOnlyWhenThereAreSome(int pins, int pressed, Answer meant) {
        try (Answers answers = new Answers().then(pressed)) {
            assertEquals(meant, inTheWindow(() -> StarMapClearAll.ask(null, pins, 1)));
            assertEquals(0, answers.left());
        }
    }
}
