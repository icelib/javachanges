package io.github.sonofmagic.javachanges.core;

import io.github.sonofmagic.javachanges.core.plan.RepoFiles;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.HelpCommand;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;
import picocli.CommandLine.Model.CommandSpec;

import java.io.PrintStream;
import java.nio.file.Path;

@Command(
    name = "javachanges",
    mixinStandardHelpOptions = true,
    description = "Java Changesets for Maven and Gradle repositories and release-plan workflows.",
    subcommands = {
        InitCommand.class,
        SetupCommand.class,
        AddCommand.class,
        NextCommand.class,
        StatusCommand.class,
        ValidateCommand.class,
        PlanCommand.class,
        SyncSnapshotCommand.class,
        ManifestFieldCommand.class,
        VersionCommand.class,
        ModulesCommand.class,
        ReleaseVersionFromTagCommand.class,
        ReleaseModuleFromTagCommand.class,
        AssertModuleCommand.class,
        AssertSnapshotCommand.class,
        AssertReleaseTagCommand.class,
        ModuleSelectorArgsCommand.class,
        WriteSettingsCommand.class,
        InitGradleTasksCommand.class,
        InitEnvCommand.class,
        AuthHelpCommand.class,
        RenderVarsCommand.class,
        DoctorLocalCommand.class,
        DoctorPlatformCommand.class,
        SyncVarsCommand.class,
        AuditVarsCommand.class,
        DoctorPublishCommand.class,
        PreflightCommand.class,
        PublishCommand.class,
        GradlePublishCommand.class,
        GithubReleasePlanCommand.class,
        GithubTagFromPlanCommand.class,
        GithubReleasePublishStateCommand.class,
        GithubReleaseFromPlanCommand.class,
        InitGithubActionsCommand.class,
        GitlabReleasePlanCommand.class,
        GitlabTagFromPlanCommand.class,
        GitlabReleaseCommand.class,
        InitGitlabCiCommand.class,
        ReleaseNotesCommand.class,
        EnsureGpgPublicKeyCommand.class,
        HelpCommand.class
    }
)
final class JavaChangesCommand implements Runnable {
    private final PrintStream out;
    private final PrintStream err;

    @Spec
    private CommandSpec spec;

    @Option(
        names = "--directory",
        scope = CommandLine.ScopeType.INHERIT,
        description = "Repository root or subdirectory inside the repository."
    )
    private String directory;

    @Option(
        names = {"--language", "--lang"},
        scope = CommandLine.ScopeType.INHERIT,
        description = "Output language: en or zh-CN. Defaults to en, or JAVACHANGES_LANGUAGE when set."
    )
    private String language;

    JavaChangesCommand(PrintStream out, PrintStream err) {
        this.out = out;
        this.err = err;
    }

    @Override
    public void run() {
        spec.commandLine().usage(out);
    }

    PrintStream out() {
        applyLanguage();
        return out;
    }

    PrintStream err() {
        applyLanguage();
        return err;
    }

    Path repoRoot() {
        applyLanguage();
        return RepoFiles.resolveRepoRoot(directory);
    }

    ReleaseLanguage language() {
        String configured = ReleaseTextUtils.firstNonBlank(language, System.getenv(ReleaseLanguage.ENV_NAME));
        return ReleaseLanguage.parse(configured);
    }

    void applyLanguage() {
        ReleaseLanguageContext.set(language());
    }
}
