package io.github.sonofmagic.javachanges.core;

import io.github.sonofmagic.javachanges.core.config.ChangesetConfigSupport;
import io.github.sonofmagic.javachanges.core.plan.IndependentReleaseState;
import io.github.sonofmagic.javachanges.core.plan.ReleasePlan;
import io.github.sonofmagic.javachanges.gradle.GradleModelSupport;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BuildModelSupport {
    private BuildModelSupport() {
    }

    public static boolean isSupportedRepository(Path repoRoot) {
        return detect(repoRoot) != null;
    }

    static BuildModel detect(Path repoRoot) {
        BuildModel gradleModel = detectGradle(repoRoot);
        if (gradleModel != null) {
            return gradleModel;
        }

        Path pomPath = repoRoot.resolve("pom.xml");
        if (Files.exists(pomPath)) {
            try {
                if (!ReleaseModuleUtils.detectMavenModules(repoRoot).isEmpty()) {
                    return BuildModel.maven(pomPath);
                }
            } catch (RuntimeException ignored) {
                // Keep reporting no supported build model.
            }
        }

        return null;
    }

    private static BuildModel detectGradle(Path repoRoot) {
        Path gradlePropertiesPath = repoRoot.resolve("gradle.properties");
        if (Files.exists(gradlePropertiesPath)
            && (GradleModelSupport.settingsFile(repoRoot) != null || GradleModelSupport.buildFile(repoRoot) != null)) {
            try {
                GradleModelSupport.readRevision(gradlePropertiesPath);
                List<String> modules = GradleModelSupport.detectModules(repoRoot);
                if (!modules.isEmpty()) {
                    return BuildModel.gradle(gradlePropertiesPath);
                }
            } catch (RuntimeException ignored) {
                // No supported Gradle version property.
            } catch (IOException ignored) {
                // Unreadable build model.
            }
        }

        return null;
    }

    public static String readRevision(Path repoRoot) throws IOException {
        if (ChangesetConfigSupport.load(repoRoot).independentVersioning()) {
            return MavenReactor.load(repoRoot).modules().get(0).version;
        }
        BuildModel model = require(repoRoot);
        if (model.type == BuildType.MAVEN) {
            return PomModelSupport.readRevision(model.versionFile);
        }
        return GradleModelSupport.readRevision(model.versionFile);
    }

    public static void writeRevision(Path repoRoot, String revision) throws IOException {
        BuildModel model = require(repoRoot);
        if (model.type == BuildType.MAVEN) {
            PomModelSupport.writeRevision(model.versionFile, revision);
            return;
        }
        GradleModelSupport.writeRevision(model.versionFile, revision);
    }

    public static PomModelSupport.VersionSource mavenVersionSource(Path repoRoot) throws IOException {
        BuildModel model = require(repoRoot);
        if (model.type != BuildType.MAVEN) {
            return null;
        }
        return PomModelSupport.versionSource(model.versionFile);
    }

    public static void writeMavenVersionCopy(Path repoRoot, Path outputPath, String version) throws IOException {
        BuildModel model = require(repoRoot);
        if (model.type != BuildType.MAVEN) {
            throw new IllegalStateException(ReleaseMessages.cannotFindSupportedBuildModel(repoRoot));
        }
        PomModelSupport.writeVersionCopy(model.versionFile, outputPath, version);
    }

    public static List<String> detectKnownModules(Path repoRoot) {
        try {
            if (ChangesetConfigSupport.load(repoRoot).independentVersioning()) {
                List<String> modules = new ArrayList<String>();
                for (MavenReactor.Module module : MavenReactor.load(repoRoot).modules()) {
                    modules.add(module.artifactId);
                }
                return modules;
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to load Maven module versions", exception);
        }
        BuildModel model = detect(repoRoot);
        if (model == null) {
            return Collections.emptyList();
        }
        if (model.type == BuildType.MAVEN) {
            return ReleaseModuleUtils.detectMavenModules(repoRoot);
        }
        try {
            return GradleModelSupport.detectModules(repoRoot);
        } catch (IOException exception) {
            throw new IllegalStateException(ReleaseMessages.failedToDetectGradleModules(repoRoot), exception);
        }
    }

    public static String revisionFileLabel(Path repoRoot) {
        BuildModel model = detect(repoRoot);
        if (model == null) {
            return "build model";
        }
        return repoRoot.relativize(model.versionFile).toString();
    }

    public static String[] releasePlanGitAddPaths(Path repoRoot) {
        List<String> paths = new ArrayList<String>();
        BuildModel model = detect(repoRoot);
        if (model != null) {
            paths.add(repoRoot.relativize(model.versionFile).toString());
        }
        paths.add("CHANGELOG.md");
        paths.add(ChangesetPaths.DIR);
        if (detectKnownModules(repoRoot).contains("javachanges")) {
            addIfExists(repoRoot, paths, "README.md");
            addIfExists(repoRoot, paths, "README.zh-CN.md");
        }
        return paths.toArray(new String[0]);
    }

    public static String[] releasePlanGitAddPaths(Path repoRoot, ReleasePlan plan) throws IOException {
        if (!plan.independentVersioning()) {
            return releasePlanGitAddPaths(repoRoot);
        }
        MavenReactor reactor = MavenReactor.load(repoRoot);
        List<String> paths = new ArrayList<String>();
        for (ReleasePlan.ReleaseTarget target : plan.getReleaseTargets()) {
            paths.add(reactor.requireModule(target.module).pom.toString());
        }
        paths.add("CHANGELOG.md");
        paths.add(ChangesetPaths.DIR);
        // Git can stage the state through the changesets directory even when old manifests are ignored.
        if (!Files.exists(repoRoot.resolve(IndependentReleaseState.PATH))) {
            throw new IllegalStateException("The applied independent release plan is missing " + IndependentReleaseState.PATH);
        }
        return paths.toArray(new String[0]);
    }

    public static String[] releaseStateGitPaths(Path repoRoot) {
        List<String> paths = new ArrayList<String>();
        BuildModel model = detect(repoRoot);
        if (model != null) {
            paths.add(repoRoot.relativize(model.versionFile).toString());
        }
        paths.add("CHANGELOG.md");
        return paths.toArray(new String[0]);
    }

    private static void addIfExists(Path repoRoot, List<String> paths, String path) {
        if (Files.exists(repoRoot.resolve(path))) {
            paths.add(path);
        }
    }

    private static BuildModel require(Path repoRoot) {
        BuildModel model = detect(repoRoot);
        if (model == null) {
            throw new IllegalStateException(ReleaseMessages.cannotFindSupportedBuildModel(repoRoot));
        }
        return model;
    }

    enum BuildType {
        MAVEN,
        GRADLE
    }

    static final class BuildModel {
        final BuildType type;
        final Path versionFile;

        private BuildModel(BuildType type, Path versionFile) {
            this.type = type;
            this.versionFile = versionFile;
        }

        static BuildModel maven(Path versionFile) {
            return new BuildModel(BuildType.MAVEN, versionFile);
        }

        static BuildModel gradle(Path versionFile) {
            return new BuildModel(BuildType.GRADLE, versionFile);
        }
    }
}
