package io.github.sonofmagic.javachanges.core;

import io.github.sonofmagic.javachanges.core.gitlab.GitlabMergeRequestClient;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleasePlanRequest;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleaseRequest;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleaseRuntime;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleaseSupport;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabTagRequest;
import io.github.sonofmagic.javachanges.core.plan.IndependentReleaseState;
import io.github.sonofmagic.javachanges.core.plan.ReleasePlan;
import io.github.sonofmagic.javachanges.core.plan.ReleasePlanner;
import io.github.sonofmagic.javachanges.core.plan.RepoFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitlabReleaseSupportTest {

    @Test
    void planMergeRequestOverwritesExistingRemoteBranchAndCreatesMrWhenNoOpenMr(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.noStagedChanges = false;
        runtime.remoteBranchHead = "abc123";
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        api.openMergeRequestIid = null;
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .planMergeRequest(planRequest());

        assertTrue(runtime.configuredBotIdentity);
        assertEquals("changeset-release/main", runtime.checkedOutBranch);
        assertEquals("pom.xml,CHANGELOG.md,.changesets", runtime.addedPaths);
        assertEquals("chore(release): apply changesets for v1.2.0", runtime.commitMessage);
        assertEquals("changeset-release/main", runtime.remoteBranchHeadBranch);
        assertEquals("abc123", runtime.pushExpectedOldSha);
        assertEquals("changeset-release/main", api.createdSourceBranch);
        assertEquals("main", api.createdTargetBranch);
        assertEquals("chore(release): release v1.2.0", api.createdTitle);
        assertTrue(api.createdDescription.contains("## Release Plan"));
        assertFalse(Files.exists(repoRoot.resolve(".changesets").resolve("release-plan.json")));
        assertFalse(Files.exists(repoRoot.resolve(".changesets").resolve("release-plan.md")));
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name()).contains("Created GitLab MR !42"));
    }

    @Test
    void planMergeRequestCanWriteCommittedReleasePlanFiles(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.noStagedChanges = false;
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        Map<String, String> options = new HashMap<String, String>();
        options.put("project-id", "123");
        options.put("target-branch", "main");
        options.put("release-branch", "changeset-release/main");
        options.put("execute", "true");
        options.put("write-plan-files", "true");

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .planMergeRequest(GitlabReleasePlanRequest.fromOptions(options));

        assertTrue(Files.exists(repoRoot.resolve(".changesets").resolve("release-plan.json")));
        assertTrue(Files.exists(repoRoot.resolve(".changesets").resolve("release-plan.md")));
    }

    @Test
    void planMergeRequestAppliesConfiguredReleaseVersionToRootBuildFile(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        Files.write(repoRoot.resolve(".changesets").resolve("config.jsonc"), (
            "{\n" +
                "  \"releasePlanVersionMode\": \"release\",\n" +
                "  \"releaseVersionSuffix\": \"-RELEASE\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.noStagedChanges = false;
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";

        new GitlabReleaseSupport(repoRoot, new PrintStream(new ByteArrayOutputStream(), true), runtime, api)
            .planMergeRequest(planRequest());

        assertEquals("1.2.0-RELEASE", BuildModelSupport.readRevision(repoRoot));
    }

    @Test
    void snapshotSourcePlanWritesFormalVersionAndManifest(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        Files.write(repoRoot.resolve(".changesets").resolve("config.jsonc"), (
            "{\n" +
                "  \"baseBranch\": \"main\",\n" +
                "  \"releaseBranch\": \"changeset-release/main\",\n" +
                "  \"snapshotBranch\": \"snapshot\",\n" +
                "  \"releasePlanSourceBranch\": \"snapshot\",\n" +
                "  \"releaseVersionSuffix\": \"-RELEASE\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.noStagedChanges = false;
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        Map<String, String> options = new HashMap<String, String>();
        options.put("project-id", "123");
        options.put("target-branch", "main");
        options.put("release-branch", "changeset-release/main");
        options.put("source-branch", "snapshot");
        options.put("execute", "true");

        new GitlabReleaseSupport(repoRoot, new PrintStream(new ByteArrayOutputStream(), true), runtime, api)
            .planMergeRequest(GitlabReleasePlanRequest.fromOptions(options));

        assertTrue(new String(Files.readAllBytes(repoRoot.resolve("pom.xml")), StandardCharsets.UTF_8)
            .contains("<revision>1.2.0-RELEASE</revision>"));
        assertTrue(Files.exists(repoRoot.resolve(".changesets").resolve("release-plan.json")));
        assertTrue(new String(Files.readAllBytes(repoRoot.resolve(".changesets").resolve("release-plan.json")),
            StandardCharsets.UTF_8).contains("1.2.0-RELEASE"));
    }

    @Test
    void planMergeRequestUpdatesExistingMrAndPushesWithoutLeaseWhenRemoteBranchDoesNotExist(@TempDir Path tempDir)
        throws Exception {
        Path repoRoot = createRepository(tempDir);
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.noStagedChanges = false;
        runtime.remoteBranchHead = null;
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        api.openMergeRequestIid = Integer.valueOf(7);
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .planMergeRequest(planRequest());

        assertEquals(null, runtime.pushExpectedOldSha);
        assertEquals(Integer.valueOf(7), api.updatedMergeRequestIid);
        assertEquals("chore(release): release v1.2.0", api.updatedTitle);
        assertTrue(api.updatedDescription.contains("## Release Plan"));
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name()).contains("Updated GitLab MR !7"));
    }

    @Test
    void syncReleaseWritesReleaseNotesAndCreatesGitlabRelease(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        run(repoRoot, "git", "init", "-q", "-b", "main");
        run(repoRoot, "git", "config", "user.name", "tester");
        run(repoRoot, "git", "config", "user.email", "tester@example.com");
        run(repoRoot, "git", "add", "pom.xml", "CHANGELOG.md", ".changesets");
        run(repoRoot, "git", "commit", "-qm", "init");
        run(repoRoot, "git", "tag", "fixture-app/v1.1.1");
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = new HashMap<String, String>();
        options.put("project-id", "123");
        options.put("tag", "fixture-app/v1.1.1");
        options.put("execute", "true");

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), new RecordingRuntime(repoRoot), api)
            .syncRelease(GitlabReleaseRequest.fromOptions(options));

        assertEquals("123", api.releaseProjectId);
        assertEquals("fixture-app/v1.1.1", api.releaseTag);
        assertTrue(api.releaseDescription.contains("## 1.1.1 - "));
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name()).contains("Created GitLab Release fixture-app/v1.1.1"));
        assertTrue(Files.exists(repoRoot.resolve("target").resolve("release-notes.md")));
    }

    @Test
    void syncReleaseJsonIncludesMachineReadableFields(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        run(repoRoot, "git", "init", "-q", "-b", "main");
        run(repoRoot, "git", "config", "user.name", "tester");
        run(repoRoot, "git", "config", "user.email", "tester@example.com");
        run(repoRoot, "git", "add", "pom.xml", "CHANGELOG.md", ".changesets");
        run(repoRoot, "git", "commit", "-qm", "init");
        run(repoRoot, "git", "tag", "fixture-app/v1.1.1");
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = new HashMap<String, String>();
        options.put("project-id", "123");
        options.put("tag", "fixture-app/v1.1.1");
        options.put("format", "json");

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), new RecordingRuntime(repoRoot), api)
            .syncRelease(GitlabReleaseRequest.fromOptions(options));

        String json = stdout.toString(StandardCharsets.UTF_8.name());
        assertTrue(json.contains("\"ok\":true"));
        assertTrue(json.contains("\"command\":\"gitlab-release\""));
        assertTrue(json.contains("\"releaseVersion\":\"1.1.1\""));
        assertTrue(json.contains("\"releaseModule\":\"fixture-app\""));
        assertTrue(json.contains("\"tag\":\"fixture-app/v1.1.1\""));
        assertTrue(json.contains("\"projectId\":\"123\""));
        assertTrue(json.contains("\"releaseNotesFile\":"));
        assertFalse(Files.exists(repoRoot.resolve("target").resolve("release-notes.md")));
    }

    @Test
    void syncReleaseCanSkipGitlabCatalogValidationFailure(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        run(repoRoot, "git", "init", "-q", "-b", "main");
        run(repoRoot, "git", "config", "user.name", "tester");
        run(repoRoot, "git", "config", "user.email", "tester@example.com");
        run(repoRoot, "git", "add", "pom.xml", "CHANGELOG.md", ".changesets");
        run(repoRoot, "git", "commit", "-qm", "init");
        run(repoRoot, "git", "tag", "v1.1.1");
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.failCatalogValidation = true;
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = new HashMap<String, String>();
        options.put("project-id", "123");
        options.put("tag", "v1.1.1");
        options.put("execute", "true");
        options.put("ignore-catalog-validation", "true");

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), new RecordingRuntime(repoRoot), api)
            .syncRelease(GitlabReleaseRequest.fromOptions(options));

        assertTrue(stdout.toString(StandardCharsets.UTF_8.name())
            .contains("GitLab Release was rejected by GitLab Catalog validation."));
    }

    @Test
    void tagFromReleasePlanCreatesPerModuleTags(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createRepository(tempDir);
        Files.write(
            repoRoot.resolve(".changesets").resolve("release-plan.json"),
            ("{\n" +
                "  \"releaseVersion\": \"1.2.0\",\n" +
                "  \"tagStrategy\": \"per-module\",\n" +
                "  \"releaseTargets\": [\n" +
                "    {\"module\": \"fixture-app\", \"tag\": \"fixture-app/v1.2.0\"},\n" +
                "    {\"module\": \"fixture-starter\", \"tag\": \"fixture-starter/v1.2.0\"}\n" +
                "  ]\n" +
                "}\n").getBytes(StandardCharsets.UTF_8)
        );
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put(".changesets/release-plan.json", Boolean.TRUE);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = new HashMap<String, String>();
        options.put("before-sha", "abc111");
        options.put("current-sha", "abc222");
        options.put("execute", "true");

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(options));

        assertEquals(2, runtime.createdTags.size());
        assertEquals("tag fixture-app/v1.2.0 abc222", runtime.createdTags.get(0));
        assertEquals("push https://bot:token@example.com/group/repo.git refs/tags/fixture-app/v1.2.0", runtime.pushes.get(0));
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name()).contains("fixture-starter/v1.2.0"));
    }

    @Test
    void tagFromReleasePlanFallsBackToFreshMetadataWhenManifestIsAbsent(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(tagOptions()));

        assertEquals(1, runtime.createdTags.size());
        assertEquals("tag v1.2.0 abc222", runtime.createdTags.get(0));
        assertEquals("push https://bot:token@example.com/group/repo.git refs/tags/v1.2.0", runtime.pushes.get(0));
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name()).contains("Created and pushed tag(s) [v1.2.0]"));
    }

    @Test
    void tagFromReleasePlanSkipsWhenNoManifestOrFreshReleaseStateChanged(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(tagOptions()));

        assertTrue(runtime.createdTags.isEmpty());
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name())
            .contains("No release plan manifest or fresh release state change detected."));
    }

    @Test
    void tagFromReleasePlanCanFallbackToReleaseCommitSubject(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.headCommitMessage = "chore(release): release v1.2.0\n\nMerged release plan";
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = tagOptions();
        options.put("fallback-from-release-commit", "true");
        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(options));

        assertEquals(1, runtime.createdTags.size());
        assertEquals("tag v1.2.0 abc222", runtime.createdTags.get(0));
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name()).contains("Created and pushed tag(s) [v1.2.0]"));
    }

    @Test
    void tagFromReleasePlanFreshOptionIgnoresChangedManifest(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        Files.write(
            repoRoot.resolve(".changesets").resolve("release-plan.json"),
            "{\"releaseVersion\":\"9.9.9\"}\n".getBytes(StandardCharsets.UTF_8)
        );
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put(".changesets/release-plan.json", Boolean.TRUE);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = tagOptions();
        options.put("fresh", "true");
        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(options));

        assertEquals(1, runtime.createdTags.size());
        assertEquals("tag v1.2.0 abc222", runtime.createdTags.get(0));
        assertFalse(stdout.toString(StandardCharsets.UTF_8.name()).contains("v9.9.9"));
    }

    @Test
    void tagFromReleasePlanSkipsReleaseBranchPipeline(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = tagOptions();
        options.put("current-branch", "changeset-release/main");
        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(options));

        assertTrue(runtime.createdTags.isEmpty());
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name())
            .contains("Current branch matches the configured release branch."));
    }

    @Test
    void tagFromReleasePlanSkipsNonBaseBranchPipeline(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        Map<String, String> options = tagOptions();
        options.put("current-branch", "feature/topic");
        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(options));

        assertTrue(runtime.createdTags.isEmpty());
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name())
            .contains("Current branch feature/topic does not match base branch main."));
    }

    @Test
    void tagFromReleasePlanSkipsWhenRemoteTagAlreadyExists(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        runtime.remoteTagExists = true;
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        new GitlabReleaseSupport(repoRoot, new PrintStream(stdout, true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(tagOptions()));

        assertTrue(runtime.createdTags.isEmpty());
        assertTrue(runtime.pushes.isEmpty());
        assertTrue(stdout.toString(StandardCharsets.UTF_8.name()).contains("Tag already exists remotely. Skip."));
    }

    @Test
    void tagFromReleasePlanFreshFallbackRejectsPerModuleWithoutManifest(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-SNAPSHOT");
        Files.write(
            repoRoot.resolve(".changesets").resolve("config.jsonc"),
            "{\n  \"tagStrategy\": \"per-module\"\n}\n".getBytes(StandardCharsets.UTF_8)
        );
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> new GitlabReleaseSupport(repoRoot, new PrintStream(new ByteArrayOutputStream(), true), runtime, api)
                .tagFromReleasePlan(GitlabTagRequest.fromOptions(tagOptions())));

        assertTrue(error.getMessage().contains("Fresh release metadata cannot infer per-module release targets"));
    }

    @Test
    void tagFromReleasePlanFreshFallbackRemovesConfiguredReleaseSuffix(@TempDir Path tempDir) throws Exception {
        Path repoRoot = createAppliedReleaseRepository(tempDir, "1.2.0-RELEASE");
        Files.write(
            repoRoot.resolve(".changesets").resolve("config.jsonc"),
            "{\n  \"releaseVersionSuffix\": \"-RELEASE\"\n}\n".getBytes(StandardCharsets.UTF_8)
        );
        RecordingRuntime runtime = new RecordingRuntime(repoRoot);
        runtime.changedPaths.put("pom.xml", Boolean.TRUE);
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = "https://bot:token@example.com/group/repo.git";

        new GitlabReleaseSupport(repoRoot, new PrintStream(new ByteArrayOutputStream(), true), runtime, api)
            .tagFromReleasePlan(GitlabTagRequest.fromOptions(tagOptions()));

        assertEquals(1, runtime.createdTags.size());
        assertEquals("tag v1.2.0 abc222", runtime.createdTags.get(0));
    }

    private static Path createRepository(Path tempDir) throws IOException {
        Path repoRoot = tempDir.resolve("repo");
        Files.createDirectories(repoRoot.resolve(".changesets"));
        Files.write(repoRoot.resolve("pom.xml"), singleModulePom().getBytes(StandardCharsets.UTF_8));
        Files.write(repoRoot.resolve("CHANGELOG.md"), "# Changelog\n\n".getBytes(StandardCharsets.UTF_8));
        Files.write(repoRoot.resolve(".changesets").resolve("README.md"), "# Changesets\n".getBytes(StandardCharsets.UTF_8));
        Files.write(
            repoRoot.resolve(".changesets").resolve("minor-release.md"),
            ("---\n" +
                "\"fixture-app\": minor\n" +
                "---\n" +
                "\n" +
                "publish a reviewed gitlab release plan\n").getBytes(StandardCharsets.UTF_8)
        );
        return repoRoot;
    }

    private static Path createAppliedReleaseRepository(Path tempDir, String revision) throws IOException {
        Path repoRoot = createRepository(tempDir);
        Files.delete(repoRoot.resolve(".changesets").resolve("minor-release.md"));
        Files.write(repoRoot.resolve("pom.xml"), singleModulePom(revision).getBytes(StandardCharsets.UTF_8));
        return repoRoot;
    }

    private static String singleModulePom() {
        return singleModulePom("1.1.1-SNAPSHOT");
    }

    private static String singleModulePom(String revision) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"\n"
            + "         xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n"
            + "         xsi:schemaLocation=\"http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd\">\n"
            + "    <modelVersion>4.0.0</modelVersion>\n"
            + "    <groupId>example</groupId>\n"
            + "    <artifactId>fixture-app</artifactId>\n"
            + "    <version>${revision}</version>\n"
            + "    <properties>\n"
            + "        <revision>" + revision + "</revision>\n"
            + "    </properties>\n"
            + "</project>\n";
    }

    private static Map<String, String> tagOptions() {
        Map<String, String> options = new HashMap<String, String>();
        options.put("before-sha", "abc111");
        options.put("current-sha", "abc222");
        options.put("execute", "true");
        return options;
    }

    private static GitlabReleasePlanRequest planRequest() {
        Map<String, String> options = new HashMap<String, String>();
        options.put("project-id", "123");
        options.put("target-branch", "main");
        options.put("release-branch", "changeset-release/main");
        options.put("execute", "true");
        return GitlabReleasePlanRequest.fromOptions(options);
    }

    @Test
    void independentReleasePlansAndCompletesMissingTagsWithoutMovingExistingTags(@TempDir Path directory) throws Exception {
        Path repo = Files.createDirectory(directory.resolve("project"));
        Path remote = Files.createDirectory(directory.resolve("remote.git"));
        run(remote, "git", "init", "--bare", "-q");
        run(repo, "git", "init", "-q");
        run(repo, "git", "config", "user.name", "Test");
        run(repo, "git", "config", "user.email", "test@example.com");
        write(repo, "pom.xml", "<project><groupId>example</groupId><artifactId>parent</artifactId>"
            + "<version>1.2.2-RELEASE</version><modules><module>bom</module><module>boot</module></modules></project>");
        String parent = "<groupId>example</groupId><artifactId>parent</artifactId><version>1.2.2-RELEASE</version>";
        write(repo, "bom/pom.xml", "<project><parent>" + parent + "</parent>"
            + "<artifactId>component-bom</artifactId><version>1.2.2-RELEASE</version></project>");
        write(repo, "boot/pom.xml", "<project><parent><groupId>example</groupId><artifactId>component-bom</artifactId>"
            + "<version>1.2.2-RELEASE</version></parent><artifactId>boot</artifactId><version>1.2.2-RELEASE</version></project>");
        write(repo, ".changesets/config.json", "{\"versioningMode\":\"independent\",\"releaseVersionSuffix\":\"-RELEASE\"}");
        write(repo, ".changesets/update.md", "---\ncomponent-bom: minor\nboot: patch\n---\nUpdate components.\n");
        run(repo, "git", "add", ".");
        run(repo, "git", "commit", "-qm", "before");
        String before = ReleaseProcessUtils.gitTextAllowEmpty(repo, "rev-parse", "HEAD").trim();

        ReleasePlan plan = new ReleasePlanner(repo).plan();
        assertEquals(java.util.Arrays.asList("component-bom/v1.3.0", "boot/v1.2.3"), plan.getPlannedTags());
        RepoFiles.writePlanBackup(repo, plan);
        RepoFiles.applyPlan(repo, plan, false);
        assertFalse(Files.exists(repo.resolve(".changesets/release-plan.json")));
        assertTrue(Files.exists(repo.resolve(IndependentReleaseState.PATH)));
        assertEquals("1.2.2-RELEASE", BuildModelSupport.readRevision(repo));
        assertTrue(new String(Files.readAllBytes(repo.resolve("boot/pom.xml")), StandardCharsets.UTF_8)
            .contains("<version>1.2.2-RELEASE</version></parent>"));
        assertThrows(IllegalStateException.class, () -> new VersionSupport(repo).assertReleaseTag("component-bom/v1.2.2"));
        RepoFiles.restorePlanBackup(repo);
        assertFalse(Files.exists(repo.resolve(IndependentReleaseState.PATH)));
        assertTrue(Files.exists(repo.resolve(".changesets/update.md")));
        RepoFiles.applyPlan(repo, plan, false);
        run(repo, "git", "add", "bom/pom.xml", "boot/pom.xml", ".changesets", "CHANGELOG.md");
        run(repo, "git", "commit", "-qm", "release modules");
        String head = ReleaseProcessUtils.gitTextAllowEmpty(repo, "rev-parse", "HEAD").trim();

        run(repo, "git", "push", "-q", remote.toString(), head + ":refs/tags/component-bom/v1.3.0");
        FakeGitlabApiClient api = new FakeGitlabApiClient();
        api.remoteUrl = remote.toString();
        GitlabReleaseRuntime runtime = new GitlabReleaseRuntime(repo);
        GitlabReleaseSupport support = new GitlabReleaseSupport(repo,
            new PrintStream(new ByteArrayOutputStream(), true), runtime, api);
        Map<String, String> options = new HashMap<String, String>();
        options.put("directory", repo.toString());
        options.put("current-branch", "main");
        options.put("before-sha", before);
        options.put("current-sha", head);
        options.put("execute", "true");
        support.tagFromReleasePlan(GitlabTagRequest.fromOptions(options));
        support.tagFromReleasePlan(GitlabTagRequest.fromOptions(options));
        assertEquals(head, runtime.remoteTagCommit("boot/v1.2.3", remote.toString()));
        assertEquals(head, runtime.remoteTagCommit("component-bom/v1.3.0", remote.toString()));

        run(repo, "git", "push", "-q", "--force", remote.toString(), before + ":refs/tags/boot/v1.2.3");
        assertThrows(IllegalStateException.class, () -> support.tagFromReleasePlan(GitlabTagRequest.fromOptions(options)));
        assertEquals(before, runtime.remoteTagCommit("boot/v1.2.3", remote.toString()));
    }

    private static void write(Path repo, String relative, String value) throws IOException {
        Path path = repo.resolve(relative);
        Files.createDirectories(path.getParent());
        Files.write(path, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void run(Path workingDirectory, String... command) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workingDirectory.toFile());
        Process process = builder.start();
        byte[] stdout = ReleaseProcessUtils.readAllBytes(process.getInputStream());
        byte[] stderr = ReleaseProcessUtils.readAllBytes(process.getErrorStream());
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IllegalStateException("Command failed with exit code " + exitCode
                + "\nstdout: " + new String(stdout, StandardCharsets.UTF_8)
                + "\nstderr: " + new String(stderr, StandardCharsets.UTF_8));
        }
    }

    private static final class RecordingRuntime extends GitlabReleaseRuntime {
        boolean configuredBotIdentity;
        boolean noStagedChanges;
        String remoteBranchHead;
        String checkedOutBranch;
        String addedPaths;
        String commitMessage;
        String remoteBranchHeadBranch;
        String pushExpectedOldSha;
        List<String> createdTags = new ArrayList<String>();
        List<String> pushes = new ArrayList<String>();
        Map<String, Boolean> changedPaths = new HashMap<String, Boolean>();
        boolean remoteTagExists;
        String headCommitMessage;

        RecordingRuntime(Path repoRoot) {
            super(repoRoot);
        }

        @Override
        public void configureBotIdentity() {
            configuredBotIdentity = true;
        }

        @Override
        public boolean hasNoStagedChanges() {
            return noStagedChanges;
        }

        @Override
        public void runGit(String... args) {
            if (args.length >= 3 && "checkout".equals(args[0]) && "-B".equals(args[1])) {
                checkedOutBranch = args[2];
                return;
            }
            if (args.length >= 4 && "add".equals(args[0])) {
                addedPaths = args[1] + "," + args[2] + "," + args[3];
                return;
            }
            if (args.length >= 3 && "commit".equals(args[0]) && "-m".equals(args[1])) {
                commitMessage = args[2];
                return;
            }
            if (args.length >= 3 && "tag".equals(args[0])) {
                createdTags.add(args[0] + " " + args[1] + " " + args[2]);
                return;
            }
            if (args.length >= 3 && "push".equals(args[0])) {
                pushes.add(args[0] + " " + args[1] + " " + args[2]);
            }
        }

        @Override
        public boolean remoteTagExists(String tagName, String remoteUrl) {
            return remoteTagExists;
        }

        @Override
        public boolean changedBetween(String beforeSha, String currentSha, String path) {
            Boolean changed = changedPaths.get(path);
            return changed != null && changed.booleanValue();
        }

        @Override
        public String headCommitMessage() {
            return headCommitMessage;
        }

        @Override
        public String remoteBranchHead(String branchName, String remoteUrl) {
            remoteBranchHeadBranch = branchName;
            return remoteBranchHead;
        }

        @Override
        public void pushReleaseBranch(String remoteUrl, String releaseBranch, String expectedOldSha) {
            pushExpectedOldSha = expectedOldSha;
        }
    }

    private static final class FakeGitlabApiClient implements GitlabMergeRequestClient {
        String remoteUrl;
        Integer openMergeRequestIid;
        String createdSourceBranch;
        String createdTargetBranch;
        String createdTitle;
        String createdDescription;
        Integer updatedMergeRequestIid;
        String updatedTitle;
        String updatedDescription;
        String releaseProjectId;
        String releaseTag;
        String releaseName;
        String releaseDescription;
        boolean releaseExists;
        boolean failCatalogValidation;

        @Override
        public Integer findOpenMergeRequestIid(String projectId, String sourceBranch, String targetBranch) {
            return openMergeRequestIid;
        }

        @Override
        public String createMergeRequest(String projectId, String sourceBranch, String targetBranch,
                                         String title, String description) {
            createdSourceBranch = sourceBranch;
            createdTargetBranch = targetBranch;
            createdTitle = title;
            createdDescription = description;
            return "{\"iid\":42}";
        }

        @Override
        public void updateMergeRequest(String projectId, int mergeRequestIid, String title, String description) {
            updatedMergeRequestIid = Integer.valueOf(mergeRequestIid);
            updatedTitle = title;
            updatedDescription = description;
        }

        @Override
        public String authenticatedRemoteUrl() {
            return remoteUrl;
        }

        @Override
        public int requiredJsonInt(String json, String field) {
            return 42;
        }

        @Override
        public boolean releaseExists(String projectId, String tagName) {
            return releaseExists;
        }

        @Override
        public void createRelease(String projectId, String tagName, String releaseName, String description) {
            if (failCatalogValidation) {
                throw new IllegalStateException("GitLab API POST /releases failed: {\"message\":\"Project must contain components\"}");
            }
            this.releaseProjectId = projectId;
            this.releaseTag = tagName;
            this.releaseName = releaseName;
            this.releaseDescription = description;
        }

        @Override
        public void updateRelease(String projectId, String tagName, String releaseName, String description) {
            if (failCatalogValidation) {
                throw new IllegalStateException("GitLab API PUT /releases failed: {\"message\":\"Project must contain components\"}");
            }
            this.releaseProjectId = projectId;
            this.releaseTag = tagName;
            this.releaseName = releaseName;
            this.releaseDescription = description;
        }
    }
}
