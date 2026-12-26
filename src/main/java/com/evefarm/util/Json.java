package com.evefarm.util;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

public final class Json {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new SimpleModule().addDeserializer(String.class, new PlainText())).build();

    private static final class PlainText extends StdScalarDeserializer<String> {

        private PlainText() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            return Text.neverHtml(StringDeserializer.instance.deserialize(parser, context));
        }
    }

    public static <T> T read(String json, Class<T> type, String what) {
        return read(json, MAPPER.constructType(type), what);
    }

    public static <T> T read(String json, TypeReference<T> type, String what) {
        return read(json, MAPPER.constructType(type), what);
    }

    private static <T> T read(String json, JavaType type, String what) {
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to parse " + what, e);
        }
    }

    public static JsonNode tree(String json, String what) {
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to parse " + what, e);
        }
    }

    public static <T> T resource(String path, TypeReference<T> type) {
        try (InputStream in = Json.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException(path + " is missing");
            }
            return MAPPER.readValue(in, type);
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't read " + path, e);
        }
    }

    public static String errorIn(String answer) {
        try {
            return answer == null || answer.isBlank() ? "" : MAPPER.readTree(answer).path("error").asText("");
        } catch (JsonProcessingException e) {
            return "";
        }
    }

    public static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Couldn't write " + value.getClass().getSimpleName() + " as JSON", e);
        }
    }

    private Json() {
    }
}
