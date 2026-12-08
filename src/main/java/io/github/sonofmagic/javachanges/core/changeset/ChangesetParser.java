package io.github.sonofmagic.javachanges.core.changeset;

import io.github.sonofmagic.javachanges.core.ReleaseLevel;
import io.github.sonofmagic.javachanges.core.ReleaseMessages;
import io.github.sonofmagic.javachanges.core.ReleaseModuleUtils;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;
import io.github.sonofmagic.javachanges.core.config.ChangesetConfigSupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ChangesetParser {
    private ChangesetParser() {
    }

    static Changeset parse(Path repoRoot, Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        if (lines.size() < 3 || !"---".equals(lines.get(0))) {
            throw new IllegalStateException(ReleaseMessages.invalidChangesetFrontmatter(path));
        }
        Map<String, String> frontmatter = new LinkedHashMap<String, String>();
        int index = 1;
        for (; index < lines.size(); index++) {
            String line = lines.get(index);
            if ("---".equals(line)) {
                index++;
                break;
            }
            int separator = line.indexOf(':');
            if (separator <= 0) {
                throw new IllegalStateException(ReleaseMessages.invalidChangesetLine(path, line));
            }
            String key = ReleaseTextUtils.stripWrappingQuotes(line.substring(0, separator).trim());
            String value = line.substring(separator + 1).trim();
            frontmatter.put(key, value);
        }

        List<String> bodyLines = new ArrayList<String>();
        for (; index < lines.size(); index++) {
            bodyLines.add(lines.get(index));
        }
        String body = ReleaseTextUtils.trimTrailingBlankLines(bodyLines);

        if (frontmatter.containsKey("release")) {
            return parseLegacyChangeset(repoRoot, path, frontmatter, body);
        }
        return parseOfficialChangeset(repoRoot, path, frontmatter, body);
    }

    private static Changeset parseLegacyChangeset(Path repoRoot, Path path, Map<String, String> frontmatter, String body) {
        String releaseValue = required(frontmatter, "release", path);
        String typeValue = optional(frontmatter, "type", "other");
        String modulesValue = optional(frontmatter, "modules", "all");
        String summaryValue = ReleaseTextUtils.trimToNull(frontmatter.get("summary"));
        if (summaryValue == null) {
            summaryValue = fallbackSummary(path, body);
        }

        return new Changeset(
            path,
            path.getFileName().toString(),
            ReleaseLevel.parse(releaseValue),
            ReleaseModuleUtils.normalizeType(typeValue),
            ReleaseModuleUtils.parseModules(repoRoot, modulesValue),
            summaryValue,
            body
        );
    }

    private static Changeset parseOfficialChangeset(Path repoRoot, Path path, Map<String, String> frontmatter, String body) throws IOException {
        List<String> knownModules = ReleaseModuleUtils.detectKnownModules(repoRoot);
        Map<String, ReleaseLevel> moduleLevels = new LinkedHashMap<String, ReleaseLevel>();
        boolean independent = ChangesetConfigSupport.load(repoRoot).independentVersioning();
        ReleaseLevel releaseLevel = ReleaseLevel.PATCH;
        String typeValue = optional(frontmatter, "type", "other");

        for (Map.Entry<String, String> entry : frontmatter.entrySet()) {
            String key = entry.getKey();
            if ("type".equals(key)) {
                continue;
            }
            List<String> targets = independent && "all".equals(key)
                ? knownModules : java.util.Collections.singletonList(key);
            ReleaseLevel declared = ReleaseLevel.parse(entry.getValue());
            for (String module : targets) {
                if (!knownModules.contains(module)) {
                    throw new IllegalArgumentException(
                        ReleaseModuleUtils.unknownModuleMessage(repoRoot, module, knownModules));
                }
                moduleLevels.merge(module, declared, (left, right) -> left.weight >= right.weight ? left : right);
            }
            if (declared.weight > releaseLevel.weight) {
                releaseLevel = declared;
            }
        }

        if (moduleLevels.isEmpty()) {
            throw new IllegalStateException(ReleaseMessages.missingPackageReleaseEntries(path));
        }

        return new Changeset(
            path,
            path.getFileName().toString(),
            releaseLevel,
            ReleaseModuleUtils.normalizeType(typeValue),
            new ArrayList<String>(moduleLevels.keySet()),
            fallbackSummary(path, body),
            body,
            moduleLevels
        );
    }

    private static String required(Map<String, String> frontmatter, String key, Path path) {
        String value = frontmatter.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(ReleaseMessages.missingKeyIn(key, path));
        }
        return value.trim();
    }

    private static String optional(Map<String, String> frontmatter, String key, String defaultValue) {
        String value = ReleaseTextUtils.trimToNull(frontmatter.get(key));
        return value == null ? defaultValue : value;
    }

    private static String fallbackSummary(Path path, String body) {
        String fromBody = ReleaseTextUtils.firstBodyLine(body);
        if (!fromBody.isEmpty()) {
            return fromBody;
        }
        String fileName = path.getFileName().toString().replaceFirst("\\.md$", "");
        return fileName.replaceFirst("^\\d{8}-", "").replace('-', ' ').trim();
    }
}
