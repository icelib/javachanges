package io.github.sonofmagic.javachanges.core;

import io.github.sonofmagic.javachanges.core.publish.PublishRequest;
import io.github.sonofmagic.javachanges.core.publish.PublishSupport;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.util.Map;

@Command(name = "doctor-publish", mixinStandardHelpOptions = true,
    description = "Validate publish readiness for a target repository.")
final class DoctorPublishCommand extends AbstractCliCommand {
    @Option(names = "--target", description = "Publish target. Currently supports maven-central.")
    private String target;

    @Option(names = "--mode", description = "Publish mode: auto, snapshot, or release.")
    private String mode;

    @Option(names = "--tag", description = "Release tag such as v1.2.3 or module/v1.2.3.")
    private String tag;

    @Option(names = "--module", description = "Target Maven artifactId or Gradle project name.")
    private String module;

    @Option(names = "--task", description = "Gradle publish task name. Defaults to publish for Gradle projects.")
    private String task;

    @Option(names = "--allow-dirty", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Allow a dirty working tree.")
    private boolean allowDirty;

    @Option(names = "--snapshot-build-stamp",
        description = "Explicit snapshot build stamp used to derive the publish revision.")
    private String snapshotBuildStamp;

    @Option(names = "--snapshot-version-mode",
        description = "Snapshot version mode: plain or stamped.")
    private String snapshotVersionMode;

    @Option(names = "--format", description = "Output format: text or json.")
    private String format;

    @Override
    public Integer call() throws Exception {
        Map<String, String> options = options(
            option("target", target),
            option("mode", mode),
            option("tag", tag),
            option("module", module),
            option("task", task),
            flag("allow-dirty", allowDirty),
            option("snapshot-build-stamp", snapshotBuildStamp),
            option("snapshot-version-mode", snapshotVersionMode),
            option("format", format)
        );
        OutputFormat outputFormat = OutputFormat.parse(format, OutputFormat.TEXT);
        return runJsonCommand("doctor-publish", outputFormat,
            (name, exception) -> PublishDoctorReport.errorJson(name, exception),
            () -> {
                PublishDoctorRequest request = PublishDoctorRequest.fromOptions(options);
                return publishDoctorSupport().doctor(request) ? success() : failure();
            });
    }
}

@Command(name = "preflight", mixinStandardHelpOptions = true,
    description = "Render or execute the Maven publish preflight checks.")
final class PreflightCommand extends AbstractCliCommand {
    @Option(names = "--snapshot", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Publish the current snapshot instead of a release tag.")
    private boolean snapshot;

    @Option(names = "--tag", description = "Release tag such as v1.2.3.")
    private String tag;

    @Option(names = "--allow-dirty", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Allow a dirty working tree.")
    private boolean allowDirty;

    @Option(names = "--module", description = "Target Maven module.")
    private String module;

    @Option(names = "--snapshot-build-stamp",
        description = "Explicit snapshot build stamp used to derive the publish revision.")
    private String snapshotBuildStamp;

    @Option(names = "--snapshot-version-mode",
        description = "Snapshot version mode: plain or stamped.")
    private String snapshotVersionMode;

    @Option(names = "--format", description = "Output format: text or json.")
    private String format;

    @Override
    public Integer call() throws Exception {
        Map<String, String> options = options(
            flag("snapshot", snapshot),
            option("tag", tag),
            flag("allow-dirty", allowDirty),
            option("module", module),
            option("snapshot-build-stamp", snapshotBuildStamp),
            option("snapshot-version-mode", snapshotVersionMode),
            option("format", format)
        );
        PublishRequest request = PublishRequest.fromOptions(options, false);
        return runAutomationCommand("preflight", request.format,
            () -> publishSupport().preflight(request));
    }
}

@Command(name = "publish", mixinStandardHelpOptions = true,
    description = "Render or execute the Maven publish command.")
final class PublishCommand extends AbstractCliCommand {
    @Option(names = "--snapshot", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Publish the current snapshot instead of a release tag.")
    private boolean snapshot;

    @Option(names = "--skip-unrelated-tags", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Skip tags outside the repository release scope without publishing.")
    private boolean skipUnrelatedTags;

    @Option(names = "--tag", description = "Release tag such as v1.2.3.")
    private String tag;

    @Option(names = "--allow-dirty", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Allow a dirty working tree.")
    private boolean allowDirty;

    @Option(names = "--execute", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Run the publish command instead of a dry run.")
    private boolean execute;

    @Option(names = "--module", description = "Target Maven module.")
    private String module;

    @Option(names = "--snapshot-build-stamp",
        description = "Explicit snapshot build stamp used to derive the publish revision.")
    private String snapshotBuildStamp;

    @Option(names = "--snapshot-version-mode",
        description = "Snapshot version mode: plain or stamped.")
    private String snapshotVersionMode;

    @Option(names = "--format", description = "Output format: text or json.")
    private String format;

    @Override
    public Integer call() throws Exception {
        Map<String, String> options = options(
            flag("snapshot", snapshot),
            option("tag", tag),
            flag("allow-dirty", allowDirty),
            flag("execute", execute),
            flag("skip-unrelated-tags", skipUnrelatedTags),
            option("module", module),
            option("snapshot-build-stamp", snapshotBuildStamp),
            option("snapshot-version-mode", snapshotVersionMode),
            option("format", format)
        );
        PublishRequest request = PublishRequest.fromOptions(options, true);
        return runAutomationCommand("publish", request.format,
            () -> {
                if (ReleaseTagSupport.skipUnrelatedTag(repoRoot(), request.tag, request.skipUnrelatedTags,
                    "publish", request.execute, request.format, out())) {
                    return;
                }
                BuildModelSupport.BuildModel model = BuildModelSupport.detect(repoRoot());
                if (model != null && model.type == BuildModelSupport.BuildType.GRADLE) {
                    gradlePublishSupport().publish(request);
                    return;
                }
                publishSupport().publish(request);
            });
    }
}

@Command(name = "gradle-publish", mixinStandardHelpOptions = true,
    description = "Render or execute the Gradle publish command.")
final class GradlePublishCommand extends AbstractCliCommand {
    @Option(names = "--snapshot", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Publish the current snapshot instead of a release tag.")
    private boolean snapshot;

    @Option(names = "--skip-unrelated-tags", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Skip tags outside the repository release scope without publishing.")
    private boolean skipUnrelatedTags;

    @Option(names = "--tag", description = "Release tag such as v1.2.3.")
    private String tag;

    @Option(names = "--allow-dirty", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Allow a dirty working tree.")
    private boolean allowDirty;

    @Option(names = "--execute", arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Run the Gradle publish command instead of a dry run.")
    private boolean execute;

    @Option(names = "--module", description = "Target Gradle project name.")
    private String module;

    @Option(names = "--task", description = "Gradle publish task name. Defaults to publish.")
    private String task;

    @Option(names = "--snapshot-build-stamp",
        description = "Explicit snapshot build stamp used to derive the publish version.")
    private String snapshotBuildStamp;

    @Option(names = "--snapshot-version-mode",
        description = "Snapshot version mode: plain or stamped.")
    private String snapshotVersionMode;

    @Option(names = "--format", description = "Output format: text or json.")
    private String format;

    @Override
    public Integer call() throws Exception {
        Map<String, String> options = options(
            flag("snapshot", snapshot),
            option("tag", tag),
            flag("allow-dirty", allowDirty),
            flag("execute", execute),
            flag("skip-unrelated-tags", skipUnrelatedTags),
            option("module", module),
            option("snapshot-build-stamp", snapshotBuildStamp),
            option("snapshot-version-mode", snapshotVersionMode),
            option("format", format)
        );
        PublishRequest request = PublishRequest.fromOptions(options, true);
        return runAutomationCommand("gradle-publish", request.format,
            () -> gradlePublishSupport().publish(request, task));
    }
}
