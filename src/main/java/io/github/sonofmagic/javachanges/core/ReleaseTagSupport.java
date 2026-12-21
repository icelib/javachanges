package io.github.sonofmagic.javachanges.core;

import io.github.sonofmagic.javachanges.core.automation.AutomationJsonSupport;
import io.github.sonofmagic.javachanges.core.config.ChangesetConfigSupport;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;

/** Separates unrelated tags from release candidates that still require strict validation. */
public final class ReleaseTagSupport {
    private ReleaseTagSupport() {
    }

    public static boolean isUnrelatedTag(Path repoRoot, String tag) throws IOException {
        if (ReleaseTextUtils.trimToNull(tag) == null) {
            return false;
        }
        ChangesetConfigSupport.ChangesetConfig config = ChangesetConfigSupport.load(repoRoot);
        // Keep malformed module release candidates on the validation path as well.
        if (tag.lastIndexOf("/v") > 0) {
            return false;
        }
        return config.independentVersioning() || !tag.startsWith("v") || tag.indexOf('/') >= 0;
    }

    public static boolean skipUnrelatedTag(Path repoRoot, String tag, boolean enabled, String command,
                                            boolean execute, OutputFormat format, PrintStream out) throws IOException {
        if (!enabled || !isUnrelatedTag(repoRoot, tag)) {
            return false;
        }
        AutomationJsonSupport.AutomationReport report = new AutomationJsonSupport.AutomationReport(command);
        report.action = "skip";
        report.skipped = true;
        report.reason = "unrelated-release-tag";
        report.tag = tag;
        report.execute = execute;
        report.dryRun = !execute;
        AutomationJsonSupport.print(out, format != OutputFormat.JSON, report,
            ReleaseMessages.skippedUnrelatedReleaseTag(tag));
        return true;
    }
}
