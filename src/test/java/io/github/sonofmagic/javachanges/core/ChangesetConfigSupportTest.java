package io.github.sonofmagic.javachanges.core;

import io.github.sonofmagic.javachanges.core.config.ChangesetConfigSupport;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleasePlanRequest;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabTagRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangesetConfigSupportTest {

    @Test
    void loadsDefaultsWhenConfigMissing(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Files.createDirectories(repoRoot.resolve(".changesets"));

        ChangesetConfigSupport.ChangesetConfig config = ChangesetConfigSupport.load(repoRoot);

        assertEquals("main", config.baseBranch());
        assertEquals("changeset-release/main", config.releaseBranch());
        assertEquals("snapshot", config.snapshotBranch());
        assertEquals("main", config.releasePlanSourceBranch());
        assertEquals(ReleasePlanVersionMode.RELEASE, config.releasePlanVersionMode());
        assertEquals(SnapshotVersionMode.STAMPED, config.snapshotVersionMode());
        assertEquals(ReleaseTagStrategy.WHOLE_REPO, config.tagStrategy());
        assertEquals("", config.releaseVersionSuffix());
    }

    @Test
    void loadsConfiguredBranches(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Path changesetsDir = repoRoot.resolve(".changesets");
        Files.createDirectories(changesetsDir);
        Files.write(changesetsDir.resolve("config.json"), (
            "{\n" +
                "  \"baseBranch\": \"develop\",\n" +
                "  \"releaseBranch\": \"changeset-release/develop\",\n" +
                "  \"snapshotBranch\": \"snapshot-dev\",\n" +
                "  \"releasePlanSourceBranch\": \"snapshot-dev\",\n" +
                "  \"releasePlanVersionMode\": \"release\",\n" +
                "  \"snapshotVersionMode\": \"plain\",\n" +
                "  \"releaseVersionSuffix\": \"-RELEASE\",\n" +
                "  \"tagStrategy\": \"per-module\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));

        ChangesetConfigSupport.ChangesetConfig config = ChangesetConfigSupport.load(repoRoot);

        assertEquals("develop", config.baseBranch());
        assertEquals("changeset-release/develop", config.releaseBranch());
        assertEquals("snapshot-dev", config.snapshotBranch());
        assertEquals("snapshot-dev", config.releasePlanSourceBranch());
        assertEquals(ReleasePlanVersionMode.RELEASE, config.releasePlanVersionMode());
        assertEquals(SnapshotVersionMode.PLAIN, config.snapshotVersionMode());
        assertEquals(ReleaseTagStrategy.PER_MODULE, config.tagStrategy());
        assertEquals("-RELEASE", config.releaseVersionSuffix());
        assertTrue(config.hasBaseBranch());
        assertTrue(config.hasReleaseBranch());
        assertTrue(config.hasSnapshotBranch());
        assertTrue(config.hasReleasePlanSourceBranch());
        assertTrue(config.hasReleasePlanVersionMode());
        assertTrue(config.hasSnapshotVersionMode());
        assertTrue(config.hasTagStrategy());
        assertTrue(config.hasReleaseVersionSuffix());
    }

    @Test
    void rejectsUnsupportedReleasePlanVersionMode(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Path changesetsDir = repoRoot.resolve(".changesets");
        Files.createDirectories(changesetsDir);
        Files.write(changesetsDir.resolve("config.json"), (
            "{\"releasePlanVersionMode\": \"next\"}\n").getBytes(StandardCharsets.UTF_8));

        IllegalArgumentException exception = org.junit.jupiter.api.Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> ChangesetConfigSupport.load(repoRoot));

        assertTrue(exception.getMessage().contains("release plan version mode"));
    }

    @Test
    void loadsJsonConfigWithComments(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Path changesetsDir = repoRoot.resolve(".changesets");
        Files.createDirectories(changesetsDir);
        Files.write(changesetsDir.resolve("config.json"), (
            "{\n" +
                "  // branch conventions\n" +
                "  \"baseBranch\": \"develop\",\n" +
                "  /* generated release branch */\n" +
                "  \"releaseBranch\": \"changeset-release/develop\",\n" +
                "  \"snapshotBranch\": \"snapshot-dev\" // snapshot lane\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));

        ChangesetConfigSupport.ChangesetConfig config = ChangesetConfigSupport.load(repoRoot);

        assertEquals("develop", config.baseBranch());
        assertEquals("changeset-release/develop", config.releaseBranch());
        assertEquals("snapshot-dev", config.snapshotBranch());
    }

    @Test
    void loadsJsoncConfig(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Path changesetsDir = repoRoot.resolve(".changesets");
        Files.createDirectories(changesetsDir);
        Files.write(changesetsDir.resolve("config.jsonc"), (
            "{\n" +
                "  // jsonc config\n" +
                "  \"baseBranch\": \"develop\",\n" +
                "  \"releaseBranch\": \"changeset-release/develop\",\n" +
                "  \"snapshotBranch\": \"snapshot-dev\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));

        ChangesetConfigSupport.ChangesetConfig config = ChangesetConfigSupport.load(repoRoot);

        assertEquals("develop", config.baseBranch());
        assertEquals("changeset-release/develop", config.releaseBranch());
        assertEquals("snapshot-dev", config.snapshotBranch());
    }

    @Test
    void prefersJsonWhenBothJsonAndJsoncExist(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Path changesetsDir = repoRoot.resolve(".changesets");
        Files.createDirectories(changesetsDir);
        Files.write(changesetsDir.resolve("config.json"), (
            "{\n" +
                "  \"baseBranch\": \"json-main\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));
        Files.write(changesetsDir.resolve("config.jsonc"), (
            "{\n" +
                "  \"baseBranch\": \"jsonc-main\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));

        ChangesetConfigSupport.ChangesetConfig config = ChangesetConfigSupport.load(repoRoot);

        assertEquals("json-main", config.baseBranch());
    }

    @Test
    void defaultsReportNoExplicitBranchOverrides(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Files.createDirectories(repoRoot.resolve(".changesets"));

        ChangesetConfigSupport.ChangesetConfig config = ChangesetConfigSupport.load(repoRoot);

        assertFalse(config.hasBaseBranch());
        assertFalse(config.hasReleaseBranch());
        assertFalse(config.hasSnapshotBranch());
        assertFalse(config.hasReleasePlanSourceBranch());
        assertFalse(config.hasReleasePlanVersionMode());
        assertFalse(config.hasSnapshotVersionMode());
        assertFalse(config.hasTagStrategy());
        assertFalse(config.hasReleaseVersionSuffix());
    }

    @Test
    void gitlabReleasePlanRequestFallsBackToChangesetConfigFromNestedDirectory(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Path changesetsDir = repoRoot.resolve(".changesets");
        Path nestedDirectory = repoRoot.resolve("apps/api");
        Files.createDirectories(changesetsDir);
        Files.createDirectories(nestedDirectory);
        Files.write(changesetsDir.resolve("config.json"), (
            "{\n" +
                "  \"baseBranch\": \"develop\",\n" +
                "  \"releaseBranch\": \"release/from-config\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));

        Map<String, String> options = new LinkedHashMap<String, String>();
        options.put("directory", nestedDirectory.toString());

        GitlabReleasePlanRequest request = GitlabReleasePlanRequest.fromOptions(options);

        assertEquals("develop", request.targetBranch);
        assertEquals("release/from-config", request.releaseBranch);
    }

    @Test
    void gitlabTagRequestReadsBaseAndReleaseBranchFromChangesetConfig(@TempDir Path tempDir) throws Exception {
        Path repoRoot = tempDir.resolve("repo");
        Path changesetsDir = repoRoot.resolve(".changesets");
        Files.createDirectories(changesetsDir);
        Files.write(changesetsDir.resolve("config.json"), (
            "{\n" +
                "  \"baseBranch\": \"develop\",\n" +
                "  \"releaseBranch\": \"release/from-config\"\n" +
                "}\n").getBytes(StandardCharsets.UTF_8));

        Map<String, String> options = new LinkedHashMap<String, String>();
        options.put("directory", repoRoot.toString());

        GitlabTagRequest request = GitlabTagRequest.fromOptions(options);

        assertEquals("develop", request.baseBranch);
        assertEquals("release/from-config", request.releaseBranch);
    }
}
