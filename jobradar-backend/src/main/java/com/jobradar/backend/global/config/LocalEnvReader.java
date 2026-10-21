package com.jobradar.backend.global.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** 로컬 개발 환경의 .env.local 값을 읽는 보조 컴포넌트다. */
@Slf4j
@Component
public class LocalEnvReader {

    public String get(String key) {
        for (Path envPath : List.of(Path.of(".env.local"), Path.of("..", ".env.local"))) {
            try {
                if (!Files.isRegularFile(envPath)) {
                    continue;
                }

                for (String line : Files.readAllLines(envPath)) {
                    String trimmed = line.strip();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue;
                    }

                    int separator = trimmed.indexOf('=');
                    if (separator < 1 || !trimmed.substring(0, separator).strip().equals(key)) {
                        continue;
                    }

                    return stripQuotes(trimmed.substring(separator + 1).strip());
                }
            } catch (IOException e) {
                log.warn("[LocalEnv] .env.local 읽기 실패: {}", e.getMessage());
            }
        }
        return null;
    }

    public String firstNonBlank(String configuredValue, String key) {
        if (configuredValue != null && !configuredValue.isBlank()) {
            return configuredValue.strip();
        }
        return get(key);
    }

    private String stripQuotes(String value) {
        if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
