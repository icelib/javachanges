package io.github.sonofmagic.javachanges.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleaseRequest;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleaseSupport;
import io.github.sonofmagic.javachanges.core.publish.GradlePublishSupport;
import io.github.sonofmagic.javachanges.core.publish.PublishRequest;
import io.github.sonofmagic.javachanges.core.publish.PublishSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReleaseTagSupportTest {
    @TempDir
    Path repo;

    @Test
    void independentModeSkipsWholeRepositoryTagsAndKeepsModuleCandidatesStrict() throws Exception {
        configure(true);
        for (String tag : Arrays.asList("v1.0.0-20261218-release", "v1.2.3", "docs-2026", "backup/2026")) {
            assertTrue(ReleaseTagSupport.isUnrelatedTag(repo, tag), tag);
        }
        for (String tag : Arrays.asList("api/v1.2.3", "unknown/v1.2.3", "api/vbad", "api/v", "api/v1.2.3-rc.1")) {
            assertFalse(ReleaseTagSupport.isUnrelatedTag(repo, tag), tag);
        }
        assertFalse(ReleaseTagSupport.isUnrelatedTag(repo, null));
    }

    @Test
    void unifiedModeRetainsExistingRepositoryAndModuleTagValidation() throws Exception {
        configure(false);
        for (String tag : Arrays.asList("v1.2.3", "api/v1.2.3", "v1.2.3-rc.1", "vbad", "v")) {
            assertFalse(ReleaseTagSupport.isUnrelatedTag(repo, tag), tag);
        }
        assertTrue(ReleaseTagSupport.isUnrelatedTag(repo, "docs-2026"));
    }

    @Test
    void allPublishEntrypointsSkipBeforeLoadingReactorOrCredentials() throws Exception {
        configure(true);
        for (String command : Arrays.asList("publish", "gradle-publish", "gitlab-release")) {
            Result result = execute(command, "--directory", repo.toString(), "--tag", "v1.0.0-20261218-release",
                "--skip-unrelated-tags", "--execute", "--format", "json");
            assertEquals(0, result.code, result.output);
            JsonNode report = ReleaseJsonUtils.readTree(result.output);
            assertTrue(report.get("ok").asBoolean());
            assertTrue(report.get("skipped").asBoolean());
            assertEquals(command, report.get("command").asText());
            assertEquals("unrelated-release-tag", report.get("reason").asText());
            assertEquals("v1.0.0-20261218-release", report.get("tag").asText());
        }
        assertFalse(Files.exists(repo.resolve(".m2")));
        assertFalse(Files.exists(repo.resolve("target")));
        try (java.util.stream.Stream<Path> files = Files.list(repo)) {
            assertEquals(3, files.count());
        }
    }

    @Test
    void serviceEntrypointsShareTheSameGuard() throws Exception {
        configure(true);
        Map<String, String> options = new LinkedHashMap<String, String>();
        options.put("directory", repo.toString());
        options.put("tag", "v1.2.3");
        options.put("skip-unrelated-tags", "true");
        options.put("execute", "true");
        options.put("format", "json");
        PublishRequest request = PublishRequest.fromOptions(options, true);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes);
        new PublishSupport(repo, out).publish(request);
        new GradlePublishSupport(repo, out).publish(request);
        new GitlabReleaseSupport(repo, out).syncRelease(GitlabReleaseRequest.fromOptions(options));
        assertEquals(3, bytes.toString("UTF-8").trim().split("\n").length);
        assertFalse(Files.exists(repo.resolve("target")));
    }

    @Test
    void skipMessageSupportsChinese() throws Exception {
        configure(true);
        Result result = execute("--language", "zh-CN", "publish", "--directory", repo.toString(),
            "--tag", "v1.2.3", "--skip-unrelated-tags");
        assertEquals(0, result.code, result.output);
        assertTrue(result.output.contains("已跳过 tag v1.2.3"), result.output);
    }

    @Test
    void enablingTagFilteringLeavesSnapshotPublicationUnchanged() throws Exception {
        configure(true);
        writePom("1.2.3-SNAPSHOT");
        Files.write(repo.resolve(ReleaseProcessUtils.mavenWrapperPath()), "#!/bin/sh\nexit 99\n".getBytes(StandardCharsets.UTF_8));
        for (String tool : Arrays.asList("maven", "gradle")) {
            if ("gradle".equals(tool)) {
                configure(false);
                Files.delete(repo.resolve("pom.xml"));
                Files.write(repo.resolve("gradle.properties"), "revision=1.2.3-SNAPSHOT\n".getBytes(StandardCharsets.UTF_8));
                Files.write(repo.resolve("settings.gradle"), "rootProject.name = 'api'\n".getBytes(StandardCharsets.UTF_8));
                Files.write(repo.resolve("build.gradle"), "plugins { id 'java-library' }\n".getBytes(StandardCharsets.UTF_8));
                Files.write(repo.resolve(ReleaseProcessUtils.gradleWrapperPath()), "#!/bin/sh\nexit 99\n".getBytes(StandardCharsets.UTF_8));
            }
            for (String command : "gradle".equals(tool)
                ? Arrays.asList("publish", "gradle-publish") : Arrays.asList("publish")) {
                Result baseline = snapshotDryRun(command, false);
                Result filtered = snapshotDryRun(command, true);
                assertEquals(0, baseline.code, baseline.output);
                assertEquals(0, filtered.code, filtered.output);
                JsonNode report = ReleaseJsonUtils.readTree(filtered.output);
                assertEquals(ReleaseJsonUtils.readTree(baseline.output), report);
                assertFalse(report.get("skipped").asBoolean());
                assertEquals("publish-snapshot", report.get("action").asText());
            }
        }
    }

    @Test
    void optOutAndAssertionsRemainStrict() throws Exception {
        configure(true);
        writePom("1.2.3-RELEASE");
        Result publish = execute("publish", "--directory", repo.toString(), "--tag", "v1.2.3", "--format", "json");
        assertNotEquals(0, publish.code);
        assertFalse(ReleaseJsonUtils.readTree(publish.output).get("skipped").asBoolean());
        Result assertion = execute("assert-release-tag", "--directory", repo.toString(), "--tag", "v1.2.3");
        assertNotEquals(0, assertion.code);
        Result preflight = execute("preflight", "--directory", repo.toString(), "--tag", "v1.2.3");
        assertNotEquals(0, preflight.code);
    }

    @Test
    void candidateErrorsAreNeverConvertedToSkips() throws Exception {
        configure(true);
        writePom("1.2.3-RELEASE");
        for (String tag : Arrays.asList("unknown/v1.2.3", "api/v1.2.4", "api/vbad", "api/v1.2.3-rc.1")) {
            for (String command : Arrays.asList("publish", "gradle-publish", "gitlab-release")) {
                Result result = execute(command, "--directory", repo.toString(), "--tag", tag,
                    "--skip-unrelated-tags", "--execute", "--format", "json");
                assertNotEquals(0, result.code, command + " " + tag);
                JsonNode report = ReleaseJsonUtils.readTree(result.output);
                assertFalse(report.get("ok").asBoolean());
                assertFalse(report.get("skipped").asBoolean());
            }
        }
        new VersionSupport(repo).assertReleaseTag("api/v1.2.3");
    }

    @Test
    void gitlabEnvironmentTagIsSkippedWithoutChangingExplicitTagPrecedence() throws Exception {
        configure(true);
        ProcessBuilder builder = cliProcess("publish", "--directory", repo.toString(),
            "--skip-unrelated-tags", "--execute", "--format", "json");
        builder.environment().put("CI_COMMIT_TAG", "v1.0.0-20261218-release");
        Process process = builder.start();
        String output = new String(ReleaseProcessUtils.readAllBytes(process.getInputStream()), StandardCharsets.UTF_8);
        assertEquals(0, process.waitFor(), output);
        assertTrue(ReleaseJsonUtils.readTree(output).get("skipped").asBoolean());

        writePom("1.2.3-RELEASE");
        ProcessBuilder explicit = cliProcess("publish", "--directory", repo.toString(), "--tag", "unknown/v1.2.3",
            "--skip-unrelated-tags", "--format", "json");
        explicit.environment().put("CI_COMMIT_TAG", "v1.2.3");
        Process explicitProcess = explicit.start();
        String explicitOutput = new String(ReleaseProcessUtils.readAllBytes(explicitProcess.getInputStream()), StandardCharsets.UTF_8);
        assertNotEquals(0, explicitProcess.waitFor(), explicitOutput);
        assertFalse(ReleaseJsonUtils.readTree(explicitOutput).get("skipped").asBoolean());
    }

    @Test
    void missingPublishCredentialsStillFailForAValidModuleTag() throws Exception {
        configure(true);
        writePom("1.2.3-RELEASE");
        ProcessBuilder builder = cliProcess("publish", "--directory", repo.toString(), "--tag", "api/v1.2.3",
            "--allow-dirty", "--skip-unrelated-tags", "--execute", "--format", "json");
        builder.environment().keySet().removeIf(key -> key.contains("PASSWORD") || key.contains("USERNAME"));
        builder.environment().put("MAVEN_RELEASE_REPOSITORY_URL", "https://example.test/releases");
        Process process = builder.start();
        String output = new String(ReleaseProcessUtils.readAllBytes(process.getInputStream()), StandardCharsets.UTF_8);
        assertNotEquals(0, process.waitFor(), output);
        JsonNode report = ReleaseJsonUtils.readTree(output);
        assertFalse(report.get("skipped").asBoolean());
        assertTrue(report.get("reason").asText().contains("MAVEN_REPOSITORY"), output);
    }

    @Test
    void generatedMavenAndGradlePipelinesFilterReleaseAndSyncJobsTogether() throws Exception {
        for (boolean independent : new boolean[]{true, false}) {
            configure(independent);
            for (String tool : Arrays.asList("maven", "gradle")) {
                Path output = repo.resolve(tool + ".yml");
                Result result = execute("init-gitlab-ci", "--directory", repo.toString(), "--build-tool", tool,
                    "--javachanges-version", "1.18.0-RELEASE", "--output", output.toString(), "--force");
                assertEquals(0, result.code, result.output);
                String yaml = new String(Files.readAllBytes(output), StandardCharsets.UTF_8);
                JsonNode document = new ObjectMapper(new YAMLFactory()).readTree(yaml);
                assertEquals(document.get("publish_release").get("rules"), document.get("sync_snapshot").get("rules"));
                String condition = document.get("publish_release").get("rules").get(0).get("if").asText();
                Pattern pattern = Pattern.compile(condition.substring(condition.indexOf("/") + 1, condition.length() - 1));
                assertTrue(pattern.matcher("api/v1.2.3").matches());
                assertEquals(!independent, pattern.matcher("v1.2.3").matches());
                assertEquals(!independent, pattern.matcher("v1.0.0-20261218-release").matches());
                assertFalse(pattern.matcher("docs-2026").matches());
                String release = document.get("publish_release").get("script").toString();
                assertEquals(2, release.split("--skip-unrelated-tags", -1).length - 1);
                assertFalse(document.get("publish_snapshot").get("script").toString().contains("--skip-unrelated-tags"));
            }
        }
    }

    @Test
    void generatedPipelinesPreserveOlderToolCompatibility() throws Exception {
        configure(true);
        Result result = execute("init-gitlab-ci", "--directory", repo.toString(), "--javachanges-version", "1.16.1");
        assertEquals(0, result.code, result.output);
        String yaml = new String(Files.readAllBytes(repo.resolve(".gitlab-ci.yml")), StandardCharsets.UTF_8);
        assertFalse(yaml.contains("--skip-unrelated-tags"));
        assertTrue(yaml.contains("$CI_COMMIT_TAG =~"));
        for (String version : Arrays.asList("1.18.0", "1.18.0-RELEASE", "1.19.0", "1.100.0", "2.0.0")) {
            assertTrue(JavaChangesVersion.supportsSkipUnrelatedTags(version), version);
        }
        for (String version : Arrays.asList("1.16.1", "1.17.9-RELEASE", "0.99.0", "custom", "latest")) {
            assertFalse(JavaChangesVersion.supportsSkipUnrelatedTags(version), version);
        }
    }

    private void configure(boolean independent) throws Exception {
        Process init = new ProcessBuilder("git", "init", "-q", repo.toString()).start();
        assertEquals(0, init.waitFor());
        writePom("${revision}");
        Files.createDirectories(repo.resolve(".changesets"));
        Files.write(repo.resolve(".changesets/config.jsonc"), ("{\n // Release configuration\n"
            + "\"versioningMode\": \"" + (independent ? "independent" : "unified") + "\",\n"
            + "\"releaseVersionSuffix\": \"-RELEASE\",\n"
            + "\"releasePlanSourceBranch\": \"snapshot\"\n}\n").getBytes(StandardCharsets.UTF_8));
    }

    private void writePom(String version) throws Exception {
        Files.write(repo.resolve("pom.xml"), ("<project><modelVersion>4.0.0</modelVersion>"
            + "<groupId>example</groupId><artifactId>api</artifactId><version>" + version + "</version></project>")
            .getBytes(StandardCharsets.UTF_8));
    }

    private static Result execute(String... args) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = JavaChangesCli.execute(args, new PrintStream(out), new PrintStream(err));
        return new Result(code, out.toString("UTF-8") + err.toString("UTF-8"));
    }

    private Result snapshotDryRun(String command, boolean skipUnrelatedTags) throws Exception {
        ProcessBuilder builder = cliProcess(command, "--directory", repo.toString(), "--snapshot",
            "--snapshot-build-stamp", "123", "--allow-dirty", "--skip-unrelated-tags",
            Boolean.toString(skipUnrelatedTags), "--format", "json");
        builder.environment().remove("CI_COMMIT_TAG");
        builder.environment().put("MAVEN_SNAPSHOT_REPOSITORY_URL", "https://example.test/snapshots");
        builder.environment().put("MAVEN_SNAPSHOT_REPOSITORY_USERNAME", "test-user");
        builder.environment().put("MAVEN_SNAPSHOT_REPOSITORY_PASSWORD", "test-password");
        Process process = builder.start();
        String output = new String(ReleaseProcessUtils.readAllBytes(process.getInputStream()), StandardCharsets.UTF_8);
        return new Result(process.waitFor(), output);
    }

    private static ProcessBuilder cliProcess(String... args) {
        List<String> command = new ArrayList<String>();
        command.add(Paths.get(System.getProperty("java.home"), "bin", "java").toString());
        command.add("-cp");
        command.add(System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")));
        command.add(JavaChangesCli.class.getName());
        command.addAll(Arrays.asList(args));
        return new ProcessBuilder(command).redirectErrorStream(true);
    }

    private static final class Result {
        final int code;
        final String output;

        Result(int code, String output) {
            this.code = code;
            this.output = output;
        }
    }
}
