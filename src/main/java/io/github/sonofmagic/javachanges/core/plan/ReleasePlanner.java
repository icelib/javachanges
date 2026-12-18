package io.github.sonofmagic.javachanges.core.plan;

import io.github.sonofmagic.javachanges.core.CommandResult;
import io.github.sonofmagic.javachanges.core.BuildModelSupport;
import io.github.sonofmagic.javachanges.core.ReleaseLevel;
import io.github.sonofmagic.javachanges.core.MavenReactor;
import io.github.sonofmagic.javachanges.core.ReleaseMessages;
import io.github.sonofmagic.javachanges.core.ReleaseProcessUtils;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;
import io.github.sonofmagic.javachanges.core.ReleaseVersionUtils;
import io.github.sonofmagic.javachanges.core.config.ChangesetConfigSupport;
import io.github.sonofmagic.javachanges.core.changeset.Changeset;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ReleasePlanner {
    private final Path repoRoot;

    public ReleasePlanner(Path repoRoot) {
        this.repoRoot = repoRoot;
    }

    public ReleasePlan plan() throws IOException, InterruptedException {
        ChangesetConfigSupport.ChangesetConfig changesetConfig = RepoFiles.readChangesetConfig(repoRoot);
        if (changesetConfig.independentVersioning()) {
            MavenReactor reactor = MavenReactor.load(repoRoot);
            return independentPlan(reactor, RepoFiles.loadChangesets(repoRoot), changesetConfig.releaseVersionSuffix());
        }
        String currentRevision = BuildModelSupport.readRevision(repoRoot);
        List<Changeset> changesets = RepoFiles.loadChangesets(repoRoot);
        String latestTag = ReleaseVersionUtils.latestWholeRepoTag(gitTags(), changesetConfig.releaseVersionSuffix());

        if (changesets.isEmpty()) {
            String nextSnapshotVersion = ReleaseVersionUtils.snapshotVersion(
                currentRevision, latestTag, changesetConfig.releaseVersionSuffix());
            return new ReleasePlan(repoRoot, currentRevision, latestTag, Collections.<Changeset>emptyList(),
                null, null, nextSnapshotVersion,
                changesetConfig.releaseVersionSuffix(), changesetConfig.tagStrategy());
        }

        ReleaseLevel releaseLevel = ReleaseTextUtils.maxReleaseLevel(changesets);
        String releaseVersionText = ReleaseVersionUtils.releaseVersionForChanges(
            currentRevision, latestTag, releaseLevel, changesetConfig.releaseVersionSuffix());
        String nextSnapshotVersion = releaseVersionText + "-SNAPSHOT";

        return new ReleasePlan(repoRoot, currentRevision, latestTag, changesets, releaseLevel,
            releaseVersionText, nextSnapshotVersion, changesetConfig.releaseVersionSuffix(), changesetConfig.tagStrategy());
    }

    private ReleasePlan independentPlan(MavenReactor reactor, List<Changeset> changesets, String suffix)
        throws IOException, InterruptedException {
        Map<String, ReleaseLevel> levels = new LinkedHashMap<String, ReleaseLevel>();
        for (Changeset changeset : changesets) {
            for (String module : changeset.modules) {
                levels.merge(module, changeset.levelFor(module), (left, right) -> left.weight >= right.weight ? left : right);
            }
        }
        List<String> tags = levels.isEmpty() ? Collections.<String>emptyList() : gitTags();
        Map<String, String> versions = new LinkedHashMap<String, String>();
        List<ReleasePlan.ReleaseTarget> targets = new ArrayList<ReleasePlan.ReleaseTarget>();
        for (MavenReactor.Module module : reactor.modules()) {
            versions.put(module.artifactId, module.version);
            ReleaseLevel level = levels.get(module.artifactId);
            if (level == null) {
                continue;
            }
            List<String> moduleTags = new ArrayList<String>();
            String prefix = module.artifactId + "/";
            for (String tag : tags) {
                if (tag.startsWith(prefix)) {
                    moduleTags.add(tag.substring(prefix.length()));
                }
            }
            String latest = ReleaseVersionUtils.latestWholeRepoTag(moduleTags, "");
            String base = ReleaseVersionUtils.independentVersionForChanges(module.version, latest, level, suffix);
            targets.add(new ReleasePlan.ReleaseTarget(module.artifactId, prefix + "v" + base,
                module.version, ReleaseVersionUtils.releasePublishVersion(base, suffix), base + "-SNAPSHOT", level));
        }
        return ReleasePlan.independent(repoRoot, changesets, versions, targets);
    }

    private List<String> gitTags() throws IOException, InterruptedException {
        CommandResult result = ReleaseProcessUtils.runCapture(repoRoot, "git", "tag", "--list", "--sort=-v:refname");
        int exitCode = result.exitCode;
        if (exitCode != 0) {
            String error = result.stderrText().trim();
            if (error.contains("not a git repository")) {
                return Collections.emptyList();
            }
            throw new IllegalStateException(ReleaseMessages.gitTagFailed(error));
        }
        String output = result.stdoutText().trim();
        if (output.isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.asList(output.split("\\r?\\n"));
    }
}
