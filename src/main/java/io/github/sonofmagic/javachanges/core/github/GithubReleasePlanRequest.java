package io.github.sonofmagic.javachanges.core.github;

import io.github.sonofmagic.javachanges.core.OutputFormat;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;
import io.github.sonofmagic.javachanges.core.config.RequestConfigSupport;

import java.util.Map;

public final class GithubReleasePlanRequest {
    public final String githubRepo;
    public final String targetBranch;
    public final String releaseBranch;
    public final String sourceBranch;
    public final boolean execute;
    public final boolean writePlanFiles;
    public final OutputFormat format;

    private GithubReleasePlanRequest(String githubRepo, String targetBranch, String releaseBranch, String sourceBranch,
                                     boolean execute, boolean writePlanFiles, OutputFormat format) {
        this.githubRepo = githubRepo;
        this.targetBranch = targetBranch;
        this.releaseBranch = releaseBranch;
        this.sourceBranch = sourceBranch;
        this.execute = execute;
        this.writePlanFiles = writePlanFiles;
        this.format = format;
    }

    public static GithubReleasePlanRequest fromOptions(Map<String, String> options) {
        String repoRootOption = ReleaseTextUtils.trimToNull(options.get("directory"));
        String targetBranch = ReleaseTextUtils.firstNonBlank(
            ReleaseTextUtils.trimToNull(options.get("target-branch")),
            System.getenv("GITHUB_BASE_REF")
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
            ReleaseTextUtils.firstNonBlank(System.getenv("GITHUB_REF_NAME"), System.getenv("GITHUB_HEAD_REF"))
        );
        return new GithubReleasePlanRequest(
            ReleaseTextUtils.firstNonBlank(ReleaseTextUtils.trimToNull(options.get("github-repo")),
                System.getenv("GITHUB_REPOSITORY")),
            targetBranch,
            releaseBranch,
            sourceBranch,
            ReleaseTextUtils.isTrue(options.get("execute")),
            ReleaseTextUtils.isTrue(options.get("write-plan-files")),
            OutputFormat.parse(options.get("format"), OutputFormat.TEXT)
        );
    }
}
