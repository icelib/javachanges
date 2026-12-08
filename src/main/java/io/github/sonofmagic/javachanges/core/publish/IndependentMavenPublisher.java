package io.github.sonofmagic.javachanges.core.publish;

import io.github.sonofmagic.javachanges.core.MavenCommand;
import io.github.sonofmagic.javachanges.core.MavenReactor;
import io.github.sonofmagic.javachanges.core.MavenSettingsWriter;
import io.github.sonofmagic.javachanges.core.OutputFormat;
import io.github.sonofmagic.javachanges.core.ReleaseMessages;
import io.github.sonofmagic.javachanges.core.ReleaseModuleUtils;
import io.github.sonofmagic.javachanges.core.ReleaseProcessUtils;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;
import io.github.sonofmagic.javachanges.core.SnapshotVersionMode;
import io.github.sonofmagic.javachanges.core.VersionSupport;
import io.github.sonofmagic.javachanges.core.automation.AutomationJsonSupport.AutomationReport;
import io.github.sonofmagic.javachanges.core.automation.ReleaseNotesGenerator;
import io.github.sonofmagic.javachanges.core.plan.ReleasePlan;
import io.github.sonofmagic.javachanges.core.plan.ReleasePlanner;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class IndependentMavenPublisher {
    private final Path repoRoot;
    private final PublishRuntime runtime;
    private final VersionSupport versions;
    private final PrintStream out;

    IndependentMavenPublisher(Path repoRoot, PublishRuntime runtime, VersionSupport versions, PrintStream out) {
        this.repoRoot = repoRoot;
        this.runtime = runtime;
        this.versions = versions;
        this.out = out;
    }

    void run(PublishRequest request, boolean preflight) throws IOException, InterruptedException {
        MavenReactor reactor = MavenReactor.load(repoRoot);
        Map<String, String> targets = targets(request, reactor);
        List<MavenReactor.Module> order = reactor.publishOrder(targets);
        AutomationReport report = buildReport(request, preflight, targets);
        if (targets.isEmpty()) {
            report.skipped = true;
            report.reason = "no-module-snapshots";
            printReport(request, report);
            return;
        }

        boolean dirty = runtime.hasDirtyWorktree();
        if (dirty && !request.allowDirty) {
            throw new IllegalStateException(ReleaseMessages.dirtyWorktree());
        }
        String deployUrl = ReleaseTextUtils.requireEnv(request.snapshot
            ? "MAVEN_SNAPSHOT_REPOSITORY_URL" : "MAVEN_RELEASE_REPOSITORY_URL");
        String repositoryId = request.snapshot ? MavenSettingsWriter.snapshotServerId() : MavenSettingsWriter.releaseServerId();
        Path scratch = Files.createTempDirectory("javachanges-maven-publish-");
        ReleaseProcessUtils.restrictOwnerOnly(scratch);
        try {
            Path settings = scratch.resolve("settings.xml");
            MavenSettingsWriter.writeIndependent(settings, request.snapshot
                ? MavenSettingsWriter.RepositoryMode.SNAPSHOT : MavenSettingsWriter.RepositoryMode.RELEASE);
            MavenCommand maven = ReleaseProcessUtils.resolveMavenCommand(repoRoot);
            if (maven == null) {
                throw new IllegalStateException(ReleaseMessages.noMavenCommandFound());
            }
            report.reason = preflight ? "preflight-passed" : "dry-run";
            if (request.execute && !preflight) {
                Path notes = null;
                if (!request.snapshot && runtime.gitRefExists(request.tag)) {
                    notes = scratch.resolve("release-notes.md");
                    new ReleaseNotesGenerator(repoRoot).writeReleaseNotes(request.tag, notes);
                }
                deploy(request, targets, order, maven, scratch, settings, repositoryId + "::" + deployUrl, dirty);
                if (notes != null) {
                    Path output = repoRoot.resolve("target/release-notes.md");
                    Files.createDirectories(output.getParent());
                    Files.copy(notes, output, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    report.releaseNotesFile = output.toString();
                }
                report.reason = "published";
            }
            printReport(request, report);
        } finally {
            ReleaseProcessUtils.deleteRecursively(scratch);
        }
    }

    private Map<String, String> targets(PublishRequest request, MavenReactor reactor) throws IOException, InterruptedException {
        Map<String, String> targets = new LinkedHashMap<String, String>();
        if (!request.snapshot) {
            versions.assertReleaseTag(request.tag);
            String module = ReleaseModuleUtils.releaseModuleFromTag(request.tag);
            if (request.module != null && !request.module.equals(module)) {
                throw new IllegalArgumentException(ReleaseMessages.explicitModuleDoesNotMatchTagModule(request.module, module));
            }
            targets.put(module, reactor.requireModule(module).version);
            return targets;
        }

        Map<String, String> candidates = new LinkedHashMap<String, String>();
        for (MavenReactor.Module module : reactor.modules()) {
            if (module.version.endsWith("-SNAPSHOT")) {
                candidates.put(module.artifactId, module.version);
            }
        }
        for (ReleasePlan.ReleaseTarget target : new ReleasePlanner(repoRoot).plan().getReleaseTargets()) {
            candidates.put(target.module, target.nextSnapshotVersion);
        }
        if (request.module != null) {
            reactor.requireModule(request.module);
            if (!candidates.containsKey(request.module)) {
                throw new IllegalArgumentException("No snapshot version for " + request.module
                    + ". Add a changeset for the module or give it an explicit -SNAPSHOT version.");
            }
        }
        String stamp = request.snapshotVersionMode == SnapshotVersionMode.STAMPED
            ? (request.snapshotBuildStamp == null ? runtime.snapshotBuildStamp() : request.snapshotBuildStamp) : null;
        for (Map.Entry<String, String> entry : candidates.entrySet()) {
            if (request.module == null || request.module.equals(entry.getKey())) {
                String version = stamp == null ? entry.getValue()
                    : versions.resolveSnapshotPublishVersion(entry.getValue(), stamp);
                targets.put(entry.getKey(), version);
            }
        }
        return targets;
    }

    private void deploy(PublishRequest request, Map<String, String> targets, List<MavenReactor.Module> order,
                        MavenCommand maven, Path scratch, Path settings, String deployRepository, boolean dirty)
        throws IOException, InterruptedException {
        try (MavenPublishWorktree worktree = MavenPublishWorktree.create(repoRoot, scratch.resolve("checkout"), dirty)) {
            Path staged = worktree.projectDirectory();
            MavenReactor.load(staged).preparePublish(targets);
            Path localRepository = runtime.localMavenRepositoryPath();
            // Maven 3.9's split local repository isolates installed staging artifacts from cached downloads.
            List<String> args = new ArrayList<String>(Arrays.asList(maven.command, "--batch-mode", "--no-transfer-progress",
                "--non-recursive", "-s", settings.toString(), "-Dmaven.repo.local=" + localRepository,
                "-Daether.enhancedLocalRepository.split=true", "-Daether.enhancedLocalRepository.localPrefix="
                    + scratch.getFileName()));
            try {
                if (order.size() > 1) {
                    for (MavenReactor.Module module : order) {
                        runMaven(staged, args, module, request.format, "install", null);
                    }
                }
                for (MavenReactor.Module module : order) {
                    runMaven(staged, args, module, request.format, "deploy", deployRepository);
                }
            } finally {
                ReleaseProcessUtils.deleteRecursively(localRepository.resolve(scratch.getFileName()));
            }
        }
    }

    private void runMaven(Path staged, List<String> base, MavenReactor.Module module, OutputFormat format,
                          String goal, String deployRepository) throws IOException, InterruptedException {
        List<String> command = new ArrayList<String>(base);
        command.add("-f");
        command.add(module.pom.toString());
        if (deployRepository != null) {
            command.add("-DaltDeploymentRepository=" + deployRepository);
            command.add("-DaltReleaseDeploymentRepository=" + deployRepository);
            command.add("-DaltSnapshotDeploymentRepository=" + deployRepository);
        }
        command.add("clean");
        command.add(goal);
        if (format == OutputFormat.TEXT) {
            out.println(ReleaseTextUtils.renderCommand(command));
        }
        int exit = MavenPublishWorktree.runMaven(staged, command, format);
        if (exit != 0) {
            throw new IllegalStateException("Maven " + goal + " failed for " + module.artifactId + " (exit " + exit + ").");
        }
    }

    private static AutomationReport buildReport(PublishRequest request, boolean preflight, Map<String, String> targets) {
        AutomationReport report = new AutomationReport(preflight ? "preflight" : "publish");
        report.action = preflight ? "preflight" : request.snapshot ? "publish-snapshot" : "publish-release";
        report.execute = request.execute;
        report.dryRun = !request.execute;
        report.tag = request.tag;
        report.publishTargets = targets;
        if (targets.size() == 1) {
            Map.Entry<String, String> target = targets.entrySet().iterator().next();
            report.releaseModule = target.getKey();
            report.releaseVersion = target.getValue();
            report.effectiveVersion = target.getValue();
        }
        if (request.snapshot) {
            report.snapshotVersionMode = request.snapshotVersionMode.id;
            report.snapshotBuildStampApplied = request.snapshotVersionMode == SnapshotVersionMode.STAMPED && !targets.isEmpty();
        }
        return report;
    }

    private void printReport(PublishRequest request, AutomationReport report) {
        if (request.format == OutputFormat.JSON) {
            out.println(report.toJson());
            return;
        }
        if (report.skipped) {
            out.println("No Maven modules have a snapshot to publish.");
            return;
        }
        report.publishTargets.forEach((module, version) -> out.println(module + ": " + version));
        out.println(report.reason);
    }
}
