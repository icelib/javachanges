package io.github.sonofmagic.javachanges.core.plan;

import io.github.sonofmagic.javachanges.core.ReleaseLevel;
import io.github.sonofmagic.javachanges.core.ReleaseJsonUtils;
import io.github.sonofmagic.javachanges.core.ReleaseModuleUtils;
import io.github.sonofmagic.javachanges.core.ReleaseMessages;
import io.github.sonofmagic.javachanges.core.ReleaseTagStrategy;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;
import io.github.sonofmagic.javachanges.core.ReleaseVersionUtils;
import io.github.sonofmagic.javachanges.core.changeset.Changeset;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ReleasePlan {
    private final Path repoRoot;
    private final String currentRevision;
    private final String latestWholeRepoTag;
    private final List<Changeset> changesets;
    private final ReleaseLevel releaseLevel;
    private final String releaseVersion;
    private final String nextSnapshotVersion;
    private final String releaseVersionSuffix;
    private final ReleaseTagStrategy tagStrategy;
    private final Map<String, String> moduleVersions;
    private final List<ReleaseTarget> independentTargets;

    ReleasePlan(Path repoRoot, String currentRevision, String latestWholeRepoTag,
                List<Changeset> changesets, ReleaseLevel releaseLevel,
                String releaseVersion, String nextSnapshotVersion, String releaseVersionSuffix,
                ReleaseTagStrategy tagStrategy) {
        this(repoRoot, currentRevision, latestWholeRepoTag, changesets, releaseLevel, releaseVersion,
            nextSnapshotVersion, releaseVersionSuffix, tagStrategy, null, Collections.<ReleaseTarget>emptyList());
    }

    private ReleasePlan(Path repoRoot, String currentRevision, String latestWholeRepoTag,
                        List<Changeset> changesets, ReleaseLevel releaseLevel, String releaseVersion,
                        String nextSnapshotVersion, String releaseVersionSuffix, ReleaseTagStrategy tagStrategy,
                        Map<String, String> moduleVersions, List<ReleaseTarget> independentTargets) {
        this.repoRoot = repoRoot;
        this.currentRevision = currentRevision;
        this.latestWholeRepoTag = latestWholeRepoTag;
        this.changesets = changesets;
        this.releaseLevel = releaseLevel;
        this.releaseVersion = releaseVersion;
        this.nextSnapshotVersion = nextSnapshotVersion;
        this.releaseVersionSuffix = releaseVersionSuffix == null ? "" : releaseVersionSuffix;
        this.tagStrategy = tagStrategy;
        this.moduleVersions = moduleVersions == null ? null : Collections.unmodifiableMap(
            new LinkedHashMap<String, String>(moduleVersions));
        this.independentTargets = Collections.unmodifiableList(new ArrayList<ReleaseTarget>(independentTargets));
    }

    static ReleasePlan independent(Path repoRoot, List<Changeset> changesets,
                                   Map<String, String> versions, List<ReleaseTarget> targets) {
        ReleaseTarget singleTarget = targets.size() == 1 ? targets.get(0) : null;
        ReleaseLevel level = changesets.isEmpty() ? null : ReleaseTextUtils.maxReleaseLevel(changesets);
        return new ReleasePlan(repoRoot, versions.values().iterator().next(), null, changesets, level,
            singleTarget == null ? null : ReleaseModuleUtils.releaseVersionFromTag(singleTarget.tag),
            singleTarget == null ? null : singleTarget.nextSnapshotVersion, "", ReleaseTagStrategy.PER_MODULE,
            versions, targets);
    }

    public boolean independentVersioning() {
        return moduleVersions != null;
    }

    public String releaseLabel() {
        return independentVersioning() ? String.join(", ", getPlannedTags()) : "v" + releaseVersion;
    }

    Map<String, String> moduleVersions() {
        return moduleVersions;
    }

    public Path getRepoRoot() {
        return repoRoot;
    }

    String getCurrentRevision() {
        return currentRevision;
    }

    String getLatestWholeRepoTag() {
        return latestWholeRepoTag;
    }

    List<Changeset> getChangesets() {
        return changesets;
    }

    public boolean hasPendingChangesets() {
        return !changesets.isEmpty();
    }

    public int getChangesetCount() {
        return changesets.size();
    }

    ReleaseLevel getReleaseLevel() {
        return releaseLevel;
    }

    public String getReleaseVersion() {
        return releaseVersion;
    }

    public String getNextSnapshotVersion() {
        return nextSnapshotVersion;
    }

    public String getReleasePublishVersion() {
        return releaseVersion == null || independentVersioning() ? null
            : ReleaseVersionUtils.releasePublishVersion(releaseVersion, releaseVersionSuffix);
    }

    public ReleaseTagStrategy getTagStrategy() {
        return tagStrategy;
    }

    public List<String> getAffectedPackages() {
        Set<String> packages = new LinkedHashSet<String>();
        for (Changeset changeset : changesets) {
            packages.addAll(changeset.modules);
        }
        return new ArrayList<String>(packages);
    }

    public String toStatusJson() {
        return ReleaseJsonUtils.toPrettyJson(toStatusPayload()) + "\n";
    }

    public Map<String, Object> toStatusPayload() {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("repository", repoRoot.toString());
        payload.put("currentRevision", currentRevision);
        payload.put("latestWholeRepoTag", latestWholeRepoTag);
        payload.put("pendingChangesets", Integer.valueOf(changesets.size()));
        payload.put("hasPendingChangesets", Boolean.valueOf(hasPendingChangesets()));
        payload.put("releaseLevel", releaseLevel == null ? null : releaseLevel.id);
        payload.put("releaseVersion", releaseVersion);
        payload.put("nextSnapshotVersion", nextSnapshotVersion);
        payload.put("releasePublishVersion", getReleasePublishVersion());
        payload.put("tagStrategy", tagStrategy.id);
        payload.put("tags", Collections.unmodifiableList(new ArrayList<String>(getPlannedTags())));
        payload.put("releaseTargets", releaseTargetsPayload());
        if (independentVersioning()) {
            payload.put("versioningMode", "independent");
            payload.put("moduleVersions", moduleVersions);
        }
        payload.put("affectedPackages", Collections.unmodifiableList(new ArrayList<String>(getAffectedPackages())));
        payload.put("changesets", changesetsPayload());
        return payload;
    }

    public List<ReleaseTarget> getReleaseTargets() {
        if (independentVersioning()) {
            return independentTargets;
        }
        List<ReleaseTarget> targets = new ArrayList<ReleaseTarget>();
        if (releaseVersion == null) {
            return targets;
        }
        if (tagStrategy == ReleaseTagStrategy.PER_MODULE) {
            for (String module : getAffectedPackages()) {
                targets.add(new ReleaseTarget(module, module + "/v" + releaseVersion));
            }
            return targets;
        }
        targets.add(new ReleaseTarget(null, "v" + releaseVersion));
        return targets;
    }

    public List<String> getPlannedTags() {
        List<String> tags = new ArrayList<String>();
        for (ReleaseTarget target : getReleaseTargets()) {
            tags.add(target.tag);
        }
        return tags;
    }

    String changelogVersion() {
        return independentVersioning() ? releaseLabel() : releaseVersion;
    }

    String renderChangelogSection() {
        StringBuilder builder = new StringBuilder();
        builder.append("## ").append(changelogVersion()).append(" - ")
            .append(LocalDate.now().toString()).append("\n\n");

        Map<ReleaseLevel, List<Changeset>> grouped = new LinkedHashMap<ReleaseLevel, List<Changeset>>();
        grouped.put(ReleaseLevel.MAJOR, new ArrayList<Changeset>());
        grouped.put(ReleaseLevel.MINOR, new ArrayList<Changeset>());
        grouped.put(ReleaseLevel.PATCH, new ArrayList<Changeset>());
        for (Changeset changeset : changesets) {
            grouped.get(changeset.release).add(changeset);
        }

        boolean wroteSection = false;
        for (ReleaseLevel level : Arrays.asList(ReleaseLevel.MAJOR, ReleaseLevel.MINOR, ReleaseLevel.PATCH)) {
            List<Changeset> levelChangesets = grouped.get(level);
            if (levelChangesets == null || levelChangesets.isEmpty()) {
                continue;
            }
            builder.append("### ").append(ReleaseTextUtils.releaseLevelHeading(level)).append("\n\n");
            for (Changeset changeset : levelChangesets) {
                builder.append("- ").append(changeset.summary);
                builder.append(" (").append(ReleaseMessages.changelogPackagesLabel()).append(": ")
                    .append(ReleaseModuleUtils.joinModules(changeset.modules)).append(")");
                String notes = notesLine(changeset);
                if (!notes.isEmpty()) {
                    builder.append(" ");
                    builder.append(notes);
                }
                builder.append("\n");
            }
            builder.append("\n");
            wroteSection = true;
        }

        if (!wroteSection) {
            builder.append("- ").append(ReleaseMessages.noUserFacingChanges()).append("\n\n");
        }

        return builder.toString().trim() + "\n";
    }

    public List<String> toPullRequestBodyLines() {
        List<String> lines = new ArrayList<String>();
        lines.add("## " + ReleaseMessages.releasePlanTitle());
        lines.add("");
        lines.add("> " + ReleaseMessages.releasePlanIntro());
        lines.add("");
        lines.add("| " + ReleaseMessages.fieldHeader() + " | " + ReleaseMessages.valueHeader() + " |");
        lines.add("| --- | --- |");
        lines.add("| 🚦 " + ReleaseMessages.releaseTypeField() + " | `" + releaseLevel.id + "` |");
        lines.add("| 📦 " + ReleaseMessages.affectedPackagesField() + " | `" + ReleaseModuleUtils.joinModules(getAffectedPackages()) + "` |");
        lines.add("| 🏷️ " + ReleaseMessages.releaseVersionField() + " | `" + releaseLabel() + "` |");
        lines.add("| 🔖 " + ReleaseMessages.tagStrategyField() + " | `" + tagStrategy.id + "` |");
        lines.add("| 🧾 " + ReleaseMessages.plannedTagsField() + " | `" + ReleaseModuleUtils.joinModules(getPlannedTags()) + "` |");
        if (!independentVersioning()) {
            lines.add("| 🔁 " + ReleaseMessages.nextSnapshotField() + " | `" + nextSnapshotVersion + "` |");
        }
        if (independentVersioning()) {
            lines.add("");
            lines.add("| Module | Current version | Bump | Release version | Snapshot version |");
            lines.add("| --- | --- | --- | --- | --- |");
            for (ReleaseTarget target : independentTargets) {
                lines.add("| " + target.module + " | " + target.currentVersion + " | " + target.level.id
                    + " | " + target.version + " | " + target.nextSnapshotVersion + " |");
            }
        }
        lines.add("");
        lines.add("## " + ReleaseMessages.includedChangesetsTitle());
        lines.add("");
        Map<ReleaseLevel, List<Changeset>> grouped = new LinkedHashMap<ReleaseLevel, List<Changeset>>();
        grouped.put(ReleaseLevel.MAJOR, new ArrayList<Changeset>());
        grouped.put(ReleaseLevel.MINOR, new ArrayList<Changeset>());
        grouped.put(ReleaseLevel.PATCH, new ArrayList<Changeset>());
        for (Changeset changeset : changesets) {
            grouped.get(changeset.release).add(changeset);
        }
        for (ReleaseLevel level : Arrays.asList(ReleaseLevel.MAJOR, ReleaseLevel.MINOR, ReleaseLevel.PATCH)) {
            List<Changeset> levelChangesets = grouped.get(level);
            if (levelChangesets == null || levelChangesets.isEmpty()) {
                continue;
            }
            lines.add("### " + releaseLevelEmoji(level) + " " + ReleaseTextUtils.releaseLevelHeading(level));
            lines.add("");
            for (Changeset changeset : levelChangesets) {
                String visibleType = ReleaseTextUtils.renderVisibleType(changeset.type);
                lines.add("- **" + changeset.summary + "**");
                lines.add("  - 🚦 " + ReleaseMessages.releaseLabel() + ": `" + changeset.release.id + "`");
                lines.add("  - 📦 " + ReleaseMessages.packagesLabel() + ": `" + ReleaseModuleUtils.joinModules(changeset.modules) + "`");
                if (!visibleType.isEmpty()) {
                    lines.add("  - 🧩 " + ReleaseMessages.typeLabel() + ": `" + visibleType + "`");
                }
                String notes = notesLine(changeset);
                if (!notes.isEmpty()) {
                    lines.add("  - 📝 " + ReleaseMessages.notesLabel() + ": " + notes);
                }
            }
            lines.add("");
        }
        lines.add("## " + ReleaseMessages.whatHappensNextTitle());
        lines.add("");
        lines.add("- " + ReleaseMessages.mergeTriggersTagPush());
        lines.add("- " + ReleaseMessages.workflowsReuseMetadata());
        return lines;
    }

    public String toJson() {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("releaseVersion", releaseVersion);
        payload.put("nextSnapshotVersion", nextSnapshotVersion);
        payload.put("releasePublishVersion", getReleasePublishVersion());
        payload.put("releaseLevel", releaseLevel == null ? null : releaseLevel.id);
        payload.put("tagStrategy", tagStrategy.id);
        payload.put("tags", Collections.unmodifiableList(new ArrayList<String>(getPlannedTags())));
        payload.put("releaseTargets", releaseTargetsPayload());
        payload.put("generatedAt", OffsetDateTime.now().toString());
        payload.put("changesets", changesetsPayload());
        return ReleaseJsonUtils.toPrettyJson(payload) + "\n";
    }

    List<Map<String, Object>> releaseTargetsPayload() {
        List<Map<String, Object>> renderedTargets = new ArrayList<Map<String, Object>>();
        for (ReleaseTarget target : getReleaseTargets()) {
            Map<String, Object> entry = new LinkedHashMap<String, Object>();
            entry.put("module", target.module);
            entry.put("tag", target.tag);
            if (independentVersioning()) {
                entry.put("version", target.version);
                entry.put("currentVersion", target.currentVersion);
                entry.put("nextSnapshotVersion", target.nextSnapshotVersion);
                entry.put("releaseLevel", target.level.id);
            }
            renderedTargets.add(entry);
        }
        return renderedTargets;
    }

    private List<Map<String, Object>> changesetsPayload() {
        List<Map<String, Object>> renderedChangesets = new ArrayList<Map<String, Object>>();
        for (Changeset changeset : changesets) {
            Map<String, Object> entry = new LinkedHashMap<String, Object>();
            entry.put("file", changeset.fileName);
            entry.put("release", changeset.release.id);
            entry.put("type", changeset.type);
            entry.put("summary", changeset.summary);
            entry.put("modules", Collections.unmodifiableList(new ArrayList<String>(changeset.modules)));
            renderedChangesets.add(entry);
        }
        return renderedChangesets;
    }

    private static String notesLine(Changeset changeset) {
        String firstBodyLine = ReleaseTextUtils.firstBodyLine(changeset.body);
        return firstBodyLine.equals(changeset.summary) ? "" : firstBodyLine;
    }

    private static String releaseLevelEmoji(ReleaseLevel level) {
        if (level == ReleaseLevel.MAJOR) {
            return "💥";
        }
        if (level == ReleaseLevel.MINOR) {
            return "✨";
        }
        return "🛠️";
    }

    public static final class ReleaseTarget {
        public final String module;
        public final String tag;
        public final String currentVersion;
        public final String version;
        public final String nextSnapshotVersion;
        public final ReleaseLevel level;

        public ReleaseTarget(String module, String tag) {
            this(module, tag, null, null, null, null);
        }

        ReleaseTarget(String module, String tag, String currentVersion, String version,
                      String nextSnapshotVersion, ReleaseLevel level) {
            this.module = module;
            this.tag = tag;
            this.currentVersion = currentVersion;
            this.version = version;
            this.nextSnapshotVersion = nextSnapshotVersion;
            this.level = level;
        }
    }
}
