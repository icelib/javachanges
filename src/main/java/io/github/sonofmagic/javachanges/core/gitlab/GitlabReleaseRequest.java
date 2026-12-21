package io.github.sonofmagic.javachanges.core.gitlab;

import io.github.sonofmagic.javachanges.core.OutputFormat;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;

import java.util.Map;

public final class GitlabReleaseRequest {
    public final String tag;
    public final String projectId;
    public final String gitlabHost;
    public final String releaseNotesFile;
    public final boolean execute;
    public final boolean skipUnrelatedTags;
    public final boolean ignoreCatalogValidation;
    public final OutputFormat format;

    private GitlabReleaseRequest(String tag, String projectId, String gitlabHost, String releaseNotesFile,
                                 boolean execute, boolean ignoreCatalogValidation, OutputFormat format, boolean skipUnrelatedTags) {
        this.tag = tag;
        this.projectId = projectId;
        this.gitlabHost = gitlabHost;
        this.releaseNotesFile = releaseNotesFile;
        this.execute = execute;
        this.ignoreCatalogValidation = ignoreCatalogValidation;
        this.format = format;
        this.skipUnrelatedTags = skipUnrelatedTags;
    }

    public static GitlabReleaseRequest fromOptions(Map<String, String> options) {
        return new GitlabReleaseRequest(
            ReleaseTextUtils.firstNonBlank(ReleaseTextUtils.trimToNull(options.get("tag")),
                ReleaseTextUtils.trimToNull(System.getenv("CI_COMMIT_TAG"))),
            ReleaseTextUtils.firstNonBlank(ReleaseTextUtils.trimToNull(options.get("project-id")),
                ReleaseTextUtils.trimToNull(System.getenv("CI_PROJECT_ID"))),
            ReleaseTextUtils.firstNonBlank(ReleaseTextUtils.trimToNull(options.get("gitlab-host")),
                ReleaseTextUtils.trimToNull(System.getenv("CI_SERVER_HOST"))),
            ReleaseTextUtils.trimToNull(options.get("release-notes-file")),
            ReleaseTextUtils.isTrue(options.get("execute")),
            ReleaseTextUtils.isTrue(options.get("ignore-catalog-validation")),
            OutputFormat.parse(options.get("format"), OutputFormat.TEXT),
            ReleaseTextUtils.isTrue(options.get("skip-unrelated-tags"))
        );
    }
}
