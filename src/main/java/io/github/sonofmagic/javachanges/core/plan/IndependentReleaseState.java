package io.github.sonofmagic.javachanges.core.plan;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.sonofmagic.javachanges.core.ChangesetPaths;
import io.github.sonofmagic.javachanges.core.ReleaseJsonUtils;
import io.github.sonofmagic.javachanges.core.ReleaseModuleUtils;
import io.github.sonofmagic.javachanges.core.VersionSupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class IndependentReleaseState {
    public static final String PATH = ChangesetPaths.DIR + "/release-state.json";

    private IndependentReleaseState() {
    }

    static void write(Path repoRoot, ReleasePlan plan) throws IOException {
        Files.write(repoRoot.resolve(PATH), Collections.singletonList(ReleaseJsonUtils.toPrettyJson(
            Collections.singletonMap("releaseTargets", plan.releaseTargetsPayload()))), StandardCharsets.UTF_8);
    }

    public static List<String> validatedTags(Path repoRoot) throws IOException {
        VersionSupport versions = new VersionSupport(repoRoot);
        JsonNode state = ReleaseJsonUtils.readTree(new String(Files.readAllBytes(repoRoot.resolve(PATH)),
            StandardCharsets.UTF_8));
        JsonNode targets = state.path("releaseTargets");
        if (!targets.isArray() || targets.size() == 0) {
            throw new IllegalArgumentException("No module release targets in " + PATH);
        }
        Set<String> modules = new LinkedHashSet<String>();
        List<String> tags = new ArrayList<String>();
        for (JsonNode target : targets) {
            String module = target.path("module").asText();
            String tag = target.path("tag").asText();
            if (module.isEmpty() || !module.equals(ReleaseModuleUtils.releaseModuleFromTag(tag))
                || !modules.add(module)) {
                throw new IllegalArgumentException("Invalid or duplicate module target in " + PATH + ": " + tag);
            }
            versions.assertReleaseTag(tag);
            tags.add(tag);
        }
        return tags;
    }
}
