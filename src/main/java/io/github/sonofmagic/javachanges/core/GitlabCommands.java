package io.github.sonofmagic.javachanges.core;

import io.github.sonofmagic.javachanges.core.config.ChangesetConfigSupport;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleaseSupport;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleasePlanRequest;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabReleaseRequest;
import io.github.sonofmagic.javachanges.core.gitlab.GitlabTagRequest;
import io.github.sonofmagic.javachanges.core.plan.RepoFiles;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@Command(name = "gitlab-release-plan", mixinStandardHelpOptions = true,
    description = "Create or update a GitLab release-plan merge request.")
final class GitlabReleasePlanCommand extends AbstractCliCommand {
    @Option(names = "--project-id", description = "GitLab project ID.")
    private String projectId;

    @Option(names = "--target-branch", description = "Default branch to open the MR against.")
    private String targetBranch;

    @Option(names = "--release-branch", description = "Release plan branch name.")
    private String releaseBranch;

    @Option(names = "--source-branch", description = "Branch that supplies pending changesets.")
    private String sourceBranch;

    @Option(names = "--execute", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Call the GitLab API instead of a dry run.")
    private boolean execute;

    @Option(names = "--write-plan-files", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Write .changesets/release-plan.json and .changesets/release-plan.md into the release branch.")
    private boolean writePlanFiles;

    @Option(names = "--format", description = "Output format: text or json.")
    private String format;

    @Override
    public Integer call() throws Exception {
        Map<String, String> options = options(
            option("project-id", projectId),
            option("target-branch", targetBranch),
            option("release-branch", releaseBranch),
            option("source-branch", sourceBranch),
            flag("execute", execute),
            flag("write-plan-files", writePlanFiles),
            option("format", format)
        );
        GitlabReleasePlanRequest request = GitlabReleasePlanRequest.fromOptions(options);
        return runAutomationCommand("gitlab-release-plan", request.format,
            () -> gitlabReleaseSupport().planMergeRequest(request));
    }
}

@Command(name = "gitlab-tag-from-plan", mixinStandardHelpOptions = true,
    description = "Tag a release from the generated release plan manifest.")
final class GitlabTagFromPlanCommand extends AbstractCliCommand {
    @Option(names = "--before-sha", description = "Previous commit SHA.")
    private String beforeSha;

    @Option(names = "--current-sha", description = "Current commit SHA.")
    private String currentSha;

    @Option(names = "--execute", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Push tags instead of a dry run.")
    private boolean execute;

    @Option(names = "--fresh", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Derive release metadata from the current repository state instead of .changesets/release-plan.json.")
    private boolean fresh;

    @Option(names = "--fallback-from-release-commit", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "When no release metadata changed, derive a whole-repo tag from a chore(release): release vX.Y.Z commit.")
    private boolean fallbackFromReleaseCommit;

    @Option(names = "--format", description = "Output format: text or json.")
    private String format;

    @Override
    public Integer call() throws Exception {
        Map<String, String> options = options(
            option("before-sha", beforeSha),
            option("current-sha", currentSha),
            flag("execute", execute),
            flag("fresh", fresh),
            flag("fallback-from-release-commit", fallbackFromReleaseCommit),
            option("format", format)
        );
        GitlabTagRequest request = GitlabTagRequest.fromOptions(options);
        return runAutomationCommand("gitlab-tag-from-plan", request.format,
            () -> gitlabReleaseSupport().tagFromReleasePlan(request));
    }
}

@Command(name = "gitlab-release", mixinStandardHelpOptions = true,
    description = "Generate release notes and optionally create or update a GitLab Release for the current CI tag.")
final class GitlabReleaseCommand extends AbstractCliCommand {
    @Option(names = "--tag", description = "Release tag such as v1.2.3 or artifactId/v1.2.3. Defaults to CI_COMMIT_TAG.")
    private String tag;

    @Option(names = "--project-id", description = "GitLab project ID. Defaults to CI_PROJECT_ID.")
    private String projectId;

    @Option(names = "--gitlab-host", description = "GitLab host. Defaults to CI_SERVER_HOST.")
    private String gitlabHost;

    @Option(names = "--release-notes-file",
        description = "Release notes output path. Relative paths resolve from the repository root.")
    private String releaseNotesFile;

    @Option(names = "--skip-unrelated-tags", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Skip tags outside the repository release scope without creating a GitLab Release.")
    private boolean skipUnrelatedTags;

    @Option(names = "--execute", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Call the GitLab Releases API instead of a dry run.")
    private boolean execute;

    @Option(names = "--ignore-catalog-validation", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Treat GitLab Catalog component validation failures as a skipped GitLab Release page.")
    private boolean ignoreCatalogValidation;

    @Option(names = "--format", description = "Output format: text or json.")
    private String format;

    @Override
    public Integer call() throws Exception {
        Map<String, String> options = options(
            option("tag", tag),
            option("project-id", projectId),
            option("gitlab-host", gitlabHost),
            option("release-notes-file", releaseNotesFile),
            flag("execute", execute),
            flag("skip-unrelated-tags", skipUnrelatedTags),
            flag("ignore-catalog-validation", ignoreCatalogValidation),
            option("format", format)
        );
        GitlabReleaseRequest request = GitlabReleaseRequest.fromOptions(options);
        return runAutomationCommand("gitlab-release", request.format,
            () -> gitlabReleaseSupport().syncRelease(request));
    }
}

@Command(name = "init-gitlab-ci", mixinStandardHelpOptions = true,
    description = "Write a minimal GitLab CI template that runs javachanges release-plan, tag, publish, and GitLab Release jobs.")
final class InitGitlabCiCommand extends AbstractCliCommand {
    @Option(names = "--output", description = "Target GitLab CI file path.", defaultValue = ".gitlab-ci.yml")
    private String output;

    @Option(names = "--force", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Overwrite the target file when it already exists.")
    private boolean force;

    @Option(names = "--javachanges-version",
        description = "Released javachanges Maven plugin version used by the generated pipeline.")
    private String javachangesVersion;

    @Option(names = "--build-tool", description = "Build tool template: auto, maven, or gradle.", defaultValue = "auto")
    private String buildTool;

    @Override
    public Integer call() throws Exception {
        Path repoRoot = repoRoot();
        Path target = RepoPathSupport.resolveOutputPath(repoRoot, output, "--output");
        if (Files.exists(target) && !force) {
            throw new IllegalStateException(ReleaseMessages.targetFileExists(target));
        }
        ChangesetConfigSupport.ChangesetConfig config = RepoFiles.readChangesetConfig(repoRoot);
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(target, renderTemplate(repoRoot, config, effectiveVersion(), buildTool).getBytes(StandardCharsets.UTF_8));
        out().println(ReleaseMessages.generatedGitlabCiTemplate(repoRoot.relativize(target)));
        return success();
    }

    private String effectiveVersion() {
        return JavaChangesVersion.releasedVersion(javachangesVersion);
    }

    private String renderTemplate(Path repoRoot, ChangesetConfigSupport.ChangesetConfig config, String version, String buildTool) {
        String resolvedBuildTool = resolveBuildTool(repoRoot, buildTool);
        if ("gradle".equals(resolvedBuildTool)) {
            return renderGradleTemplate(config, version);
        }
        return renderMavenTemplate(config, version);
    }

    private String resolveBuildTool(Path repoRoot, String buildTool) {
        String explicit = ReleaseTextUtils.trimToNull(buildTool);
        if (explicit == null || "auto".equalsIgnoreCase(explicit)) {
            BuildModelSupport.BuildModel model = BuildModelSupport.detect(repoRoot);
            return model != null && model.type == BuildModelSupport.BuildType.GRADLE ? "gradle" : "maven";
        }
        String normalized = explicit.toLowerCase(java.util.Locale.ROOT);
        if (!"maven".equals(normalized) && !"gradle".equals(normalized)) {
            throw new IllegalArgumentException(ReleaseMessages.unsupportedBuildTool(buildTool));
        }
        return normalized;
    }

    private String renderMavenTemplate(ChangesetConfigSupport.ChangesetConfig config, String version) {
        String skipUnrelatedTags = JavaChangesVersion.supportsSkipUnrelatedTags(version)
            ? " --skip-unrelated-tags true" : "";
        String baseBranch = config.baseBranch();
        String snapshotBranch = config.snapshotBranch();
        String sourceBranch = config.releasePlanSourceBranch();
        boolean releasePlanFromAlternateBranch = !sourceBranch.equals(baseBranch);
        String sourceBranchOption = releasePlanFromAlternateBranch ? " --source-branch " + sourceBranch : "";
        String writePlanFiles = releasePlanFromAlternateBranch ? "true" : "false";
        String template = ""
            + "stages:\n"
            + "  - verify\n"
            + "  - release-plan\n"
            + "  - tag\n"
            + "  - publish\n"
            + "\n"
            + "default:\n"
            + "  image: maven:3.9.9-eclipse-temurin-8\n"
            + "  cache:\n"
            + "    key:\n"
            + "      files:\n"
            + "        - pom.xml\n"
            + "    paths:\n"
            + "      - .m2/repository\n"
            + "\n"
            + "variables:\n"
            + "  MAVEN_OPTS: \"-Dmaven.repo.local=.m2/repository\"\n"
            + "  JAVACHANGES_VERSION: \"" + version + "\"\n"
            + "\n"
            + "before_script:\n"
            + "  - |\n"
            + "    git_exclude_file=\"$(git rev-parse --git-path info/exclude)\"\n"
            + "    mkdir -p \"$(dirname \"${git_exclude_file}\")\"\n"
            + "    touch \"${git_exclude_file}\"\n"
            + "    grep -Fqx '/.m2/repository/' \"${git_exclude_file}\" || printf '%s\\n' '/.m2/repository/' >> \"${git_exclude_file}\"\n"
            + "  - |\n"
            + "    run_javachanges() {\n"
            + "      javachanges_command=\"$1\"\n"
            + "      javachanges_execute=\"${2:-true}\"\n"
            + "      javachanges_args=\"${javachanges_command} --directory ${CI_PROJECT_DIR}\"\n"
            + "      if [ \"${javachanges_execute}\" = \"true\" ]; then\n"
            + "        javachanges_args=\"${javachanges_args} --execute true\"\n"
            + "      fi\n"
            + "      mvn --batch-mode --non-recursive \"io.github.sonofmagic:javachanges:${JAVACHANGES_VERSION}:run\" \\\n"
            + "        \"-Djavachanges.args=${javachanges_args}\"\n"
            + "    }\n"
            + "\n"
            + "verify:\n"
            + "  stage: verify\n"
            + "  script:\n"
            + "    - mvn -B verify\n"
            + "    - run_javachanges \"status\" false\n"
            + "  rules:\n"
            + "    - if: $CI_PIPELINE_SOURCE == \"merge_request_event\"\n"
            + "    - if: $CI_COMMIT_BRANCH\n"
            + "\n"
            + "release_plan_mr:\n"
            + "  stage: release-plan\n"
            + "  script:\n"
            + "    - run_javachanges \"gitlab-release-plan" + sourceBranchOption + " --write-plan-files " + writePlanFiles + "\"\n"
            + "  rules:\n"
            + "    - if: $CI_COMMIT_BRANCH == \"" + sourceBranch + "\"\n"
            + "\n"
            + "release_tag:\n"
            + "  stage: tag\n"
            + "  script:\n"
            + "    - run_javachanges \"gitlab-tag-from-plan --fresh true --fallback-from-release-commit true\"\n"
            + "  rules:\n"
            + "    - if: $CI_COMMIT_BRANCH == \"" + baseBranch + "\"\n"
            + "\n"
            + "publish_snapshot:\n"
            + "  stage: publish\n"
            + "  script:\n"
            + "    - run_javachanges \"publish\"\n"
            + "  rules:\n"
            + "    - if: $CI_COMMIT_BRANCH == \"" + snapshotBranch + "\"\n"
            + "\n"
            + "publish_release:\n"
            + "  stage: publish\n"
            + "  script:\n"
            + "    - run_javachanges \"publish" + skipUnrelatedTags + "\"\n"
            + "    - run_javachanges \"gitlab-release" + skipUnrelatedTags + " --ignore-catalog-validation true\"\n"
            + "  rules:\n"
            + renderReleaseTagRule(config);
        return template + (releasePlanFromAlternateBranch ? renderSnapshotSyncJob(snapshotBranch, true, config) : "");
    }

    private String renderGradleTemplate(ChangesetConfigSupport.ChangesetConfig config, String version) {
        String skipUnrelatedTags = JavaChangesVersion.supportsSkipUnrelatedTags(version)
            ? " --skip-unrelated-tags true" : "";
        String baseBranch = config.baseBranch();
        String snapshotBranch = config.snapshotBranch();
        String sourceBranch = config.releasePlanSourceBranch();
        boolean releasePlanFromAlternateBranch = !sourceBranch.equals(baseBranch);
        String writePlanFiles = releasePlanFromAlternateBranch ? "true" : "false";
        String template = ""
            + "stages:\n"
            + "  - verify\n"
            + "  - release-plan\n"
            + "  - tag\n"
            + "  - publish\n"
            + "\n"
            + "default:\n"
            + "  image: eclipse-temurin:17\n"
            + "  cache:\n"
            + "    key:\n"
            + "      files:\n"
            + "        - gradle.properties\n"
            + "        - settings.gradle.kts\n"
            + "    paths:\n"
            + "      - .gradle/caches\n"
            + "      - .gradle/wrapper\n"
            + "      - .javachanges\n"
            + "\n"
            + "variables:\n"
            + "  GRADLE_USER_HOME: \"$CI_PROJECT_DIR/.gradle\"\n"
            + "  JAVACHANGES_VERSION: \"" + version + "\"\n"
            + "\n"
            + "before_script:\n"
            + "  - ./gradlew --version\n"
            + "  - mkdir -p .javachanges\n"
            + "  - >\n"
            + "    test -f \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\" ||\n"
            + "    curl -fsSL\n"
            + "    \"https://repo1.maven.org/maven2/io/github/sonofmagic/javachanges/${JAVACHANGES_VERSION}/javachanges-${JAVACHANGES_VERSION}.jar\"\n"
            + "    -o \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\"\n"
            + "\n"
            + "verify:\n"
            + "  stage: verify\n"
            + "  script:\n"
            + "    - ./gradlew --no-daemon build\n"
            + "    - java -jar \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\" status --directory \"$CI_PROJECT_DIR\"\n"
            + "  rules:\n"
            + "    - if: $CI_PIPELINE_SOURCE == \"merge_request_event\"\n"
            + "    - if: $CI_COMMIT_BRANCH\n"
            + "\n"
            + "release_plan_mr:\n"
            + "  stage: release-plan\n"
            + "  script:\n"
            + "    - >\n"
            + "      java -jar \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\"\n"
            + "      gitlab-release-plan\n"
            + "      --directory \"$CI_PROJECT_DIR\"\n"
            + "      --project-id \"$CI_PROJECT_ID\"\n"
            + (releasePlanFromAlternateBranch ? "      --source-branch \"" + sourceBranch + "\"\n" : "")
            + "      --write-plan-files " + writePlanFiles + "\n"
            + "      --execute true\n"
            + "  rules:\n"
            + "    - if: $CI_COMMIT_BRANCH == \"" + sourceBranch + "\"\n"
            + "\n"
            + "release_tag:\n"
            + "  stage: tag\n"
            + "  script:\n"
            + "    - java -jar \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\" gitlab-tag-from-plan --directory \"$CI_PROJECT_DIR\" --fresh true --fallback-from-release-commit true --execute true\n"
            + "  rules:\n"
            + "    - if: $CI_COMMIT_BRANCH == \"" + baseBranch + "\"\n"
            + "\n"
            + "publish_snapshot:\n"
            + "  stage: publish\n"
            + "  script:\n"
            + "    - java -jar \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\" gradle-publish --directory \"$CI_PROJECT_DIR\" --execute true\n"
            + "  rules:\n"
            + "    - if: $CI_COMMIT_BRANCH == \"" + snapshotBranch + "\"\n"
            + "\n"
            + "publish_release:\n"
            + "  stage: publish\n"
            + "  script:\n"
            + "    - java -jar \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\" gradle-publish" + skipUnrelatedTags + " --directory \"$CI_PROJECT_DIR\" --execute true\n"
            + "    - java -jar \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\" gitlab-release" + skipUnrelatedTags + " --directory \"$CI_PROJECT_DIR\" --ignore-catalog-validation true --execute true\n"
            + "  rules:\n"
            + renderReleaseTagRule(config);
        return template + (releasePlanFromAlternateBranch ? renderSnapshotSyncJob(snapshotBranch, false, config) : "");
    }

    private String renderReleaseTagRule(ChangesetConfigSupport.ChangesetConfig config) {
        String pattern = config.independentVersioning()
            ? "^[^\\/]+\\/v[0-9]+\\.[0-9]+\\.[0-9]+$"
            : "^(v[^\\/]+|[^\\/]+\\/v[^\\/]+)$";
        return "    - if: '$CI_COMMIT_TAG =~ /" + pattern + "/'\n";
    }

    private String renderSnapshotSyncJob(String snapshotBranch, boolean maven, ChangesetConfigSupport.ChangesetConfig config) {
        String command = maven
            ? "    - run_javachanges \"sync-snapshot --release-plan-file /tmp/javachanges-release-plan.json --apply true\"\n"
            : "    - java -jar \".javachanges/javachanges-${JAVACHANGES_VERSION}.jar\" sync-snapshot --directory \"$CI_PROJECT_DIR\" --release-plan-file /tmp/javachanges-release-plan.json --apply true\n";
        return "\n"
            + "sync_snapshot:\n"
            + "  stage: publish\n"
            + "  needs: [publish_release]\n"
            + "  script:\n"
            + "    - cp .changesets/release-plan.json /tmp/javachanges-release-plan.json\n"
            + "    - cp CHANGELOG.md /tmp/javachanges-release-changelog.md\n"
            + "    - git fetch origin \"" + snapshotBranch + "\"\n"
            + "    - git checkout -B changeset-sync/snapshot FETCH_HEAD\n"
            + "    - cp /tmp/javachanges-release-changelog.md CHANGELOG.md\n"
            + command
            + "    - git add -A\n"
            + "    - |\n"
            + "      if ! git diff --cached --quiet; then\n"
            + "        git config user.name \"gitlab-release-bot\"\n"
            + "        git config user.email \"${GITLAB_RELEASE_BOT_USERNAME}@users.noreply.${CI_SERVER_HOST}\"\n"
            + "        remote_url=\"https://${GITLAB_RELEASE_BOT_USERNAME}:${GITLAB_RELEASE_BOT_TOKEN}@${CI_SERVER_HOST}/${CI_PROJECT_PATH}.git\"\n"
            + "        git commit -m \"chore(release): sync snapshot after ${CI_COMMIT_TAG}\"\n"
            + "        expected=\"$(git ls-remote \"${remote_url}\" refs/heads/changeset-sync/snapshot | cut -f1)\"\n"
            + "        if [ -n \"${expected}\" ]; then\n"
            + "          git push --force-with-lease=refs/heads/changeset-sync/snapshot:${expected} \"${remote_url}\" HEAD:refs/heads/changeset-sync/snapshot\n"
            + "        else\n"
            + "          git push \"${remote_url}\" HEAD:refs/heads/changeset-sync/snapshot\n"
            + "        fi\n"
            + "        open_mr=\"$(curl --fail --silent --show-error --header \"PRIVATE-TOKEN: ${GITLAB_RELEASE_BOT_TOKEN}\" \"${CI_API_V4_URL}/projects/${CI_PROJECT_ID}/merge_requests?state=opened&source_branch=changeset-sync%2Fsnapshot&target_branch=" + snapshotBranch + "\")\"\n"
            + "        if [ -z \"$(printf '%s' \"${open_mr}\" | jq -r '.[0].iid // empty')\" ]; then\n"
            + "          curl --fail --silent --show-error --request POST --header \"PRIVATE-TOKEN: ${GITLAB_RELEASE_BOT_TOKEN}\" --data-urlencode \"source_branch=changeset-sync/snapshot\" --data-urlencode \"target_branch=" + snapshotBranch + "\" --data-urlencode \"title=chore(release): sync snapshot after ${CI_COMMIT_TAG}\" --data-urlencode \"description=Advance the snapshot branch after ${CI_COMMIT_TAG}.\" \"${CI_API_V4_URL}/projects/${CI_PROJECT_ID}/merge_requests\"\n"
            + "        fi\n"
            + "      fi\n"
            + "  rules:\n"
            + renderReleaseTagRule(config);
    }
}
