package io.github.sonofmagic.javachanges.core.gitlab;

import io.github.sonofmagic.javachanges.core.OutputFormat;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;
import io.github.sonofmagic.javachanges.core.config.RequestConfigSupport;

import java.util.Map;

public final class GitlabReleasePlanRequest {
    public final String projectId;
    public final String targetBranch;
    public final String releaseBranch;
    public final String sourceBranch;
    public final boolean execute;
    public final boolean writePlanFiles;
    public final OutputFormat format;

    private GitlabReleasePlanRequest(String projectId, String targetBranch, String releaseBranch, String sourceBranch,
                                     boolean execute, boolean writePlanFiles, OutputFormat format) {
        this.projectId = projectId;
        this.targetBranch = targetBranch;
        this.releaseBranch = releaseBranch;
        this.sourceBranch = sourceBranch;
        this.execute = execute;
        this.writePlanFiles = writePlanFiles;
        this.format = format;
    }

    public static GitlabReleasePlanRequest fromOptions(Map<String, String> options) {
        String repoRootOption = ReleaseTextUtils.trimToNull(options.get("directory"));
        String targetBranch = ReleaseTextUtils.firstNonBlank(
            ReleaseTextUtils.trimToNull(options.get("target-branch")),
            System.getenv("CI_DEFAULT_BRANCH")
        );
        if (targetBranch == null) {
            targetBranch = RequestConfigSupport.readConfiguredBaseBranch(repoRootOption);
        }
        String releaseBranch = ReleaseTextUtils.trimToNull(options.get("release-branch"));
        if (releaseBranch == null) {
            releaseBranch = RequestConfigSupport.readConfiguredReleaseBranch(repoRootOption, targetBranch);
        }
        String sourceBranch = ReleaseTextUtils.firstNonBlank(
            ReleaseTextUtils.trimToNull(options.get("source-branch")),
            ReleaseTextUtils.firstNonBlank(System.getenv("CI_COMMIT_BRANCH"), System.getenv("CI_COMMIT_REF_NAME"))
        );
        return new GitlabReleasePlanRequest(
            ReleaseTextUtils.firstNonBlank(ReleaseTextUtils.trimToNull(options.get("project-id")),
                System.getenv("CI_PROJECT_ID")),
            targetBranch,
            releaseBranch,
            sourceBranch,
            ReleaseTextUtils.isTrue(options.get("execute")),
            ReleaseTextUtils.isTrue(options.get("write-plan-files")),
            OutputFormat.parse(options.get("format"), OutputFormat.TEXT)
        );
    }
}
