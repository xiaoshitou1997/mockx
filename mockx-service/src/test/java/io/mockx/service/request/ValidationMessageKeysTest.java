package io.mockx.service.request;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ValidationMessageKeysTest {

    private static final Pattern MESSAGE_KEY = Pattern.compile("\\{(validation\\.[A-Za-z0-9.]+)}");

    private static final Path DTO_ROOT = Path.of("src/main/java/io/mockx/service");

    private static boolean isCarrier(Path p) {
        return p.toString().contains(java.io.File.separator + "request" + java.io.File.separator)
                || p.toString().contains(java.io.File.separator + "response" + java.io.File.separator);
    }

    @Test
    void everyCarrierValidationKeyResolvesBilingually() throws IOException {
        Set<String> keys = new HashSet<>();
        try (Stream<Path> files = Files.walk(DTO_ROOT)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java") && isCarrier(p)).toList()) {
                Matcher matcher = MESSAGE_KEY.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    keys.add(matcher.group(1));
                }
            }
        }
        assertThat(keys).as("carrier scan must find validation keys").isNotEmpty();

        ResourceBundle zh = ResourceBundle.getBundle("messages", Locale.SIMPLIFIED_CHINESE);
        ResourceBundle en = ResourceBundle.getBundle("messages", Locale.US);
        List<String> missing = new ArrayList<>();
        for (String key : keys) {
            if (!zh.containsKey(key)) {
                missing.add("zh_CN:" + key);
            }
            if (!en.containsKey(key)) {
                missing.add("en_US:" + key);
            }
        }
        assertThat(missing).as("missing validation messages").isEmpty();
    }

    @Test
    void zhAndEnBundlesCarrySameValidationKeys() {
        ResourceBundle zh = ResourceBundle.getBundle("messages", Locale.SIMPLIFIED_CHINESE);
        ResourceBundle en = ResourceBundle.getBundle("messages", Locale.US);
        Set<String> zhKeys = new HashSet<>();
        Set<String> enKeys = new HashSet<>();
        zh.keySet().stream().filter(k -> k.startsWith("validation.")).forEach(zhKeys::add);
        en.keySet().stream().filter(k -> k.startsWith("validation.")).forEach(enKeys::add);

        assertThat(zhKeys).as("validation key sets must match across locales").isEqualTo(enKeys);
    }
}
