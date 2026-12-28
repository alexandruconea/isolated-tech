package com.evefarm.pictures.account;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record Stack(int quantity, String item) {

    private static final Pattern WITH_QUANTITY = Pattern.compile("(\\d+) (.+)");

    static List<Stack> of(String list) {
        return Arrays.stream(list.split(", ")).map(Stack::one).toList();
    }

    private static Stack one(String text) {
        Matcher counted = WITH_QUANTITY.matcher(text);
        return counted.matches() ? new Stack(Integer.parseInt(counted.group(1)), counted.group(2))
                : new Stack(1, text);
    }
}
