package io.github.sonofmagic.javachanges.core.plan;

import io.github.sonofmagic.javachanges.core.config.ChangesetConfigSupport;
import io.github.sonofmagic.javachanges.core.config.RepoRootResolver;
import io.github.sonofmagic.javachanges.core.changeset.Changeset;
import io.github.sonofmagic.javachanges.core.changeset.ChangesetFileSupport;
import io.github.sonofmagic.javachanges.core.changeset.ChangesetInput;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public final class RepoFiles {
    private RepoFiles() {
    }

    public static Path resolveRepoRoot(String directoryOption) {
        return RepoRootResolver.resolveRepoRoot(directoryOption);
    }

    public static void ensureChangesetReadme(Path repoRoot) throws IOException {
        ChangesetFileSupport.ensureChangesetReadme(repoRoot);
    }

    public static void writeDefaultChangesetReadme(Path repoRoot) throws IOException {
        ChangesetFileSupport.writeDefaultChangesetReadme(repoRoot);
    }

    public static Path writeChangeset(Path repoRoot, ChangesetInput input) throws IOException {
        return ChangesetFileSupport.writeChangeset(repoRoot, input);
    }

    public static List<Changeset> loadChangesets(Path repoRoot) throws IOException {
        return ChangesetFileSupport.loadChangesets(repoRoot);
    }

    public static String readManifestField(Path repoRoot, String field) throws IOException {
        return ChangesetFileSupport.readManifestField(repoRoot, field);
    }

    public static void applyPlan(Path repoRoot, ReleasePlan plan) throws IOException {
        ReleasePlanFiles.applyPlan(repoRoot, plan);
    }

    public static void applyPlan(Path repoRoot, ReleasePlan plan, boolean writeReleasePlanFiles) throws IOException {
        ReleasePlanFiles.applyPlan(repoRoot, plan, writeReleasePlanFiles);
    }

    public static void applyReleasePlan(Path repoRoot, ReleasePlan plan, boolean writeReleasePlanFiles) throws IOException {
        ReleasePlanFiles.applyReleasePlan(repoRoot, plan, writeReleasePlanFiles);
    }

    public static Path writePlanBackup(Path repoRoot, ReleasePlan plan) throws IOException {
        return ReleasePlanBackupFiles.writeBackup(repoRoot, plan);
    }

    public static Path restorePlanBackup(Path repoRoot) throws IOException {
        return ReleasePlanBackupFiles.restore(repoRoot);
    }

    public static ChangesetConfigSupport.ChangesetConfig readChangesetConfig(Path repoRoot) throws IOException {
        return ChangesetConfigSupport.load(repoRoot);
    }
}
