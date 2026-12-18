package io.github.sonofmagic.javachanges.core.config;

import io.github.sonofmagic.javachanges.core.ChangesetPaths;
import io.github.sonofmagic.javachanges.core.ReleaseTagStrategy;
import io.github.sonofmagic.javachanges.core.ReleaseJsonUtils;
import io.github.sonofmagic.javachanges.core.ReleasePlanVersionMode;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;
import io.github.sonofmagic.javachanges.core.SnapshotVersionMode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ChangesetConfigSupport {
    private ChangesetConfigSupport() {
    }

    public static ChangesetConfig load(Path repoRoot) throws IOException {
        Path configPath = resolveConfigPath(repoRoot);
        if (configPath == null) {
            return ChangesetConfig.defaults();
        }
        String json = stripJsonComments(new String(Files.readAllBytes(configPath), StandardCharsets.UTF_8));
        String baseBranch = field(json, "baseBranch");
        String releaseBranch = field(json, "releaseBranch");
        String snapshotBranch = field(json, "snapshotBranch");
        String releasePlanSourceBranch = field(json, "releasePlanSourceBranch");
        String releasePlanVersionMode = field(json, "releasePlanVersionMode");
        String snapshotVersionMode = field(json, "snapshotVersionMode");
        String tagStrategy = field(json, "tagStrategy");
        String versioningMode = field(json, "versioningMode");
        String releaseVersionSuffix = field(json, "releaseVersionSuffix");
        return ChangesetConfig.fromValues(baseBranch, releaseBranch, snapshotBranch, releasePlanSourceBranch,
            releasePlanVersionMode,
            snapshotVersionMode, tagStrategy, releaseVersionSuffix, versioningMode,
            ReleaseTextUtils.trimToNull(baseBranch) != null,
            ReleaseTextUtils.trimToNull(releaseBranch) != null,
            ReleaseTextUtils.trimToNull(snapshotBranch) != null,
            ReleaseTextUtils.trimToNull(releasePlanSourceBranch) != null,
            ReleaseTextUtils.trimToNull(releasePlanVersionMode) != null,
            ReleaseTextUtils.trimToNull(snapshotVersionMode) != null,
            ReleaseTextUtils.trimToNull(tagStrategy) != null,
            ReleaseTextUtils.trimToNull(releaseVersionSuffix) != null);
    }

    static Path resolveConfigRoot(Path start) {
        Path probe = start.toAbsolutePath().normalize();
        while (probe != null) {
            if (resolveConfigPath(probe) != null) {
                return probe;
            }
            probe = probe.getParent();
        }
        return null;
    }

    static Path resolveConfigPath(Path repoRoot) {
        Path changesetsDir = repoRoot.resolve(ChangesetPaths.DIR);
        Path jsonPath = changesetsDir.resolve(ChangesetPaths.CONFIG_JSON);
        if (Files.exists(jsonPath)) {
            return jsonPath;
        }
        Path jsoncPath = changesetsDir.resolve(ChangesetPaths.CONFIG_JSONC);
        if (Files.exists(jsoncPath)) {
            return jsoncPath;
        }
        return null;
    }

    private static String field(String json, String name) {
        com.fasterxml.jackson.databind.JsonNode root = ReleaseJsonUtils.readTree(json);
        com.fasterxml.jackson.databind.JsonNode value = root.get(name);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asText();
    }

    private static String stripJsonComments(String text) {
        StringBuilder result = new StringBuilder();
        boolean inString = false;
        boolean escaped = false;

        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);

            if (inString) {
                result.append(current);
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }

            if (current == '"') {
                inString = true;
                result.append(current);
                continue;
            }

            if (current == '/' && i + 1 < text.length()) {
                char next = text.charAt(i + 1);
                if (next == '/') {
                    i += 2;
                    while (i < text.length() && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
                        i++;
                    }
                    if (i < text.length()) {
                        result.append(text.charAt(i));
                    }
                    continue;
                }
                if (next == '*') {
                    i += 2;
                    while (i + 1 < text.length() && !(text.charAt(i) == '*' && text.charAt(i + 1) == '/')) {
                        i++;
                    }
                    i++;
                    continue;
                }
            }

            result.append(current);
        }

        return result.toString();
    }

    public static final class ChangesetConfig {
        private final String baseBranch;
        private final String releaseBranch;
        private final String snapshotBranch;
        private final String releasePlanSourceBranch;
        private final ReleasePlanVersionMode releasePlanVersionMode;
        private final SnapshotVersionMode snapshotVersionMode;
        private final ReleaseTagStrategy tagStrategy;
        private final String releaseVersionSuffix;
        private final boolean independentVersioning;
        private final boolean explicitBaseBranch;
        private final boolean explicitReleaseBranch;
        private final boolean explicitSnapshotBranch;
        private final boolean explicitReleasePlanSourceBranch;
        private final boolean explicitReleasePlanVersionMode;
        private final boolean explicitSnapshotVersionMode;
        private final boolean explicitTagStrategy;
        private final boolean explicitReleaseVersionSuffix;

        private ChangesetConfig(String baseBranch, String releaseBranch, String snapshotBranch,
                                String releasePlanSourceBranch,
                                ReleasePlanVersionMode releasePlanVersionMode, SnapshotVersionMode snapshotVersionMode,
                                ReleaseTagStrategy tagStrategy,
                                String releaseVersionSuffix, boolean independentVersioning,
                                boolean explicitBaseBranch, boolean explicitReleaseBranch,
                                boolean explicitSnapshotBranch, boolean explicitReleasePlanSourceBranch,
                                boolean explicitReleasePlanVersionMode,
                                boolean explicitSnapshotVersionMode,
                                boolean explicitTagStrategy, boolean explicitReleaseVersionSuffix) {
            this.baseBranch = baseBranch;
            this.releaseBranch = releaseBranch;
            this.snapshotBranch = snapshotBranch;
            this.releasePlanSourceBranch = releasePlanSourceBranch;
            this.releasePlanVersionMode = releasePlanVersionMode;
            this.snapshotVersionMode = snapshotVersionMode;
            this.tagStrategy = tagStrategy;
            this.releaseVersionSuffix = releaseVersionSuffix;
            this.independentVersioning = independentVersioning;
            this.explicitBaseBranch = explicitBaseBranch;
            this.explicitReleaseBranch = explicitReleaseBranch;
            this.explicitSnapshotBranch = explicitSnapshotBranch;
            this.explicitReleasePlanSourceBranch = explicitReleasePlanSourceBranch;
            this.explicitReleasePlanVersionMode = explicitReleasePlanVersionMode;
            this.explicitSnapshotVersionMode = explicitSnapshotVersionMode;
            this.explicitTagStrategy = explicitTagStrategy;
            this.explicitReleaseVersionSuffix = explicitReleaseVersionSuffix;
        }

        public static ChangesetConfig defaults() {
            return new ChangesetConfig("main", "changeset-release/main", "snapshot", "main",
                ReleasePlanVersionMode.RELEASE, SnapshotVersionMode.STAMPED, ReleaseTagStrategy.WHOLE_REPO, "",
                false, false, false, false, false, false, false, false, false);
        }

        static ChangesetConfig fromValues(String baseBranch, String releaseBranch, String snapshotBranch) {
            return fromValues(baseBranch, releaseBranch, snapshotBranch, null, null, null, null, null, null,
                ReleaseTextUtils.trimToNull(baseBranch) != null,
                ReleaseTextUtils.trimToNull(releaseBranch) != null,
                ReleaseTextUtils.trimToNull(snapshotBranch) != null,
                false,
                false,
                false,
                false,
                false);
        }

        static ChangesetConfig fromValues(String baseBranch, String releaseBranch, String snapshotBranch,
                                          String releasePlanSourceBranch,
                                          String releasePlanVersionMode, String snapshotVersionMode,
                                          String tagStrategy, String releaseVersionSuffix, String versioningMode,
                                          boolean explicitBaseBranch, boolean explicitReleaseBranch,
                                          boolean explicitSnapshotBranch, boolean explicitReleasePlanSourceBranch,
                                          boolean explicitReleasePlanVersionMode,
                                          boolean explicitSnapshotVersionMode,
                                          boolean explicitTagStrategy, boolean explicitReleaseVersionSuffix) {
            String resolvedBaseBranch = ReleaseTextUtils.trimToNull(baseBranch);
            if (resolvedBaseBranch == null) {
                resolvedBaseBranch = "main";
            }

            String resolvedReleaseBranch = ReleaseTextUtils.trimToNull(releaseBranch);
            if (resolvedReleaseBranch == null) {
                resolvedReleaseBranch = "changeset-release/" + resolvedBaseBranch;
            }

            String resolvedSnapshotBranch = ReleaseTextUtils.trimToNull(snapshotBranch);
            if (resolvedSnapshotBranch == null) {
                resolvedSnapshotBranch = "snapshot";
            }

            String resolvedReleasePlanSourceBranch = ReleaseTextUtils.trimToNull(releasePlanSourceBranch);
            if (resolvedReleasePlanSourceBranch == null) {
                resolvedReleasePlanSourceBranch = resolvedBaseBranch;
            }

            ReleasePlanVersionMode resolvedReleasePlanVersionMode =
                ReleasePlanVersionMode.parse(releasePlanVersionMode, ReleasePlanVersionMode.RELEASE);
            SnapshotVersionMode resolvedSnapshotVersionMode =
                SnapshotVersionMode.parse(snapshotVersionMode, SnapshotVersionMode.STAMPED);
            String mode = ReleaseTextUtils.trimToNull(versioningMode);
            boolean independent = "independent".equals(mode);
            if (mode != null && !independent && !"unified".equals(mode)) {
                throw new IllegalArgumentException("versioningMode must be unified or independent: " + mode);
            }
            ReleaseTagStrategy resolvedTagStrategy = ReleaseTagStrategy.parse(tagStrategy,
                independent ? ReleaseTagStrategy.PER_MODULE : ReleaseTagStrategy.WHOLE_REPO);
            if (independent && (resolvedTagStrategy != ReleaseTagStrategy.PER_MODULE
                || resolvedReleasePlanVersionMode != ReleasePlanVersionMode.RELEASE)) {
                throw new IllegalArgumentException(
                    "Independent Maven versioning requires per-module tags and releasePlanVersionMode: release.");
            }
            String resolvedReleaseVersionSuffix = ReleaseTextUtils.trimToNull(releaseVersionSuffix);
            if (resolvedReleaseVersionSuffix == null) {
                resolvedReleaseVersionSuffix = "";
            }

            return new ChangesetConfig(resolvedBaseBranch, resolvedReleaseBranch, resolvedSnapshotBranch,
                resolvedReleasePlanSourceBranch,
                resolvedReleasePlanVersionMode, resolvedSnapshotVersionMode, resolvedTagStrategy,
                resolvedReleaseVersionSuffix, independent, explicitBaseBranch, explicitReleaseBranch, explicitSnapshotBranch,
                explicitReleasePlanSourceBranch, explicitReleasePlanVersionMode, explicitSnapshotVersionMode, explicitTagStrategy,
                explicitReleaseVersionSuffix);
        }

        public String baseBranch() {
            return baseBranch;
        }

        public String releaseBranch() {
            return releaseBranch;
        }

        public String snapshotBranch() {
            return snapshotBranch;
        }

        public String releasePlanSourceBranch() {
            return releasePlanSourceBranch;
        }

        public ReleasePlanVersionMode releasePlanVersionMode() {
            return releasePlanVersionMode;
        }

        public SnapshotVersionMode snapshotVersionMode() {
            return snapshotVersionMode;
        }

        public ReleaseTagStrategy tagStrategy() {
            return tagStrategy;
        }

        public boolean independentVersioning() {
            return independentVersioning;
        }

        public String releaseVersionSuffix() {
            return releaseVersionSuffix;
        }

        public boolean hasBaseBranch() {
            return explicitBaseBranch;
        }

        public boolean hasReleaseBranch() {
            return explicitReleaseBranch;
        }

        public boolean hasSnapshotBranch() {
            return explicitSnapshotBranch;
        }

        public boolean hasReleasePlanSourceBranch() {
            return explicitReleasePlanSourceBranch;
        }

        public boolean hasReleasePlanVersionMode() {
            return explicitReleasePlanVersionMode;
        }

        public boolean hasSnapshotVersionMode() {
            return explicitSnapshotVersionMode;
        }

        public boolean hasTagStrategy() {
            return explicitTagStrategy;
        }

        public boolean hasReleaseVersionSuffix() {
            return explicitReleaseVersionSuffix;
        }
    }
}
