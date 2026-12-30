package com.evefarm.esi.dto;

import com.fasterxml.jackson.databind.util.StdConverter;

import java.util.Map;

public final class EnglishText extends StdConverter<Map<String, String>, String> {

    @Override
    public String convert(Map<String, String> byLanguage) {
        return byLanguage.get("en");
    }
}
