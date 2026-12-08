package io.github.sonofmagic.javachanges.core.gitlab;

import io.github.sonofmagic.javachanges.core.CommandResult;
import io.github.sonofmagic.javachanges.core.ReleaseMessages;
import io.github.sonofmagic.javachanges.core.ReleaseProcessUtils;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

public class GitlabReleaseRuntime {
    private final Path repoRoot;

    public GitlabReleaseRuntime(Path repoRoot) {
        this.repoRoot = repoRoot;
    }

    public void configureBotIdentity() throws IOException, InterruptedException {
        String botUsername = ReleaseTextUtils.requireEnv("GITLAB_RELEASE_BOT_USERNAME");
        String gitlabHost = firstNonBlank(System.getenv("CI_SERVER_HOST"), "gitlab.example.com");
        runGit("config", "user.name", "gitlab-release-bot");
        runGit("config", "user.email", botUsername + "@users.noreply." + gitlabHost);
    }

    public boolean hasNoStagedChanges() throws IOException, InterruptedException {
        return runGitAllowFailure("diff", "--cached", "--quiet") == 0;
    }

    public boolean changedBetween(String beforeSha, String currentSha, String path) throws IOException, InterruptedException {
        return runGitAllowFailure("diff", "--quiet", beforeSha, currentSha, "--", path) != 0;
    }

    public String headCommitMessage() throws IOException, InterruptedException {
        CommandResult result = runGitCapture("log", "-1", "--pretty=%B");
        if (result.exitCode != 0) {
            throw gitCommandException(result, "log", "-1", "--pretty=%B");
        }
        return result.stdoutText();
    }

    public String resolveCommit(String ref) throws IOException, InterruptedException {
        CommandResult result = runGitCapture("rev-parse", "--verify", "--end-of-options", ref + "^{commit}");
        if (result.exitCode != 0) {
            throw gitCommandException(result, "rev-parse", ref);
        }
        return result.stdoutText().trim();
    }

    public boolean releaseStateChanged(String beforeSha, String currentSha, String path)
        throws IOException, InterruptedException {
        String previous = resolveCommit(beforeSha);
        CommandResult result = runGitCapture("diff", "--quiet", previous, currentSha, "--", path);
        if (result.exitCode > 1) {
            throw gitCommandException(result, "diff", previous, currentSha, "--", path);
        }
        return result.exitCode == 1;
    }

    public String remoteTagCommit(String tag, String remoteUrl) throws IOException, InterruptedException {
        String ref = "refs/tags/" + tag;
        CommandResult result = runGitCapture("ls-remote", "--tags", remoteUrl, ref, ref + "^{}");
        if (result.exitCode != 0) {
            throw gitCommandException(result, "ls-remote", "--tags", remoteUrl, ref);
        }
        String direct = null;
        for (String line : result.stdoutText().split("\\r?\\n")) {
            String[] parts = line.split("\\t", 2);
            if (parts.length == 2 && (ref + "^{}").equals(parts[1])) {
                return parts[0];
            }
            if (parts.length == 2 && ref.equals(parts[1])) {
                direct = parts[0];
            }
        }
        return direct;
    }

    public boolean remoteTagExists(String tagName, String remoteUrl) throws IOException, InterruptedException {
        CommandResult result = runGitCapture("ls-remote", "--tags", remoteUrl, "refs/tags/" + tagName);
        if (result.exitCode != 0) {
            throw gitCommandException(result, "ls-remote", "--tags", remoteUrl, "refs/tags/" + tagName);
        }
        return ReleaseTextUtils.trimToNull(result.stdoutText()) != null;
    }

    public String remoteBranchHead(String branchName, String remoteUrl) throws IOException, InterruptedException {
        CommandResult result = runGitCapture("ls-remote", "--heads", remoteUrl, "refs/heads/" + branchName);
        if (result.exitCode != 0) {
            String error = ReleaseTextUtils.trimToNull(ReleaseTextUtils.redactSensitiveText(result.stderrText()));
            throw new IllegalStateException(error == null
                ? ReleaseMessages.gitCommandFailed("[ls-remote, --heads, "
                    + ReleaseTextUtils.redactSensitiveText(remoteUrl) + ", refs/heads/" + branchName + "]")
                : error);
        }
        String stdout = ReleaseTextUtils.trimToNull(result.stdoutText());
        if (stdout == null) {
            return null;
        }
        int tabIndex = stdout.indexOf('\t');
        if (tabIndex <= 0) {
            throw new IllegalStateException(ReleaseMessages.unexpectedGitLsRemoteOutput(stdout));
        }
        return stdout.substring(0, tabIndex).trim();
    }

    public void pushReleaseBranch(String remoteUrl, String releaseBranch, String expectedOldSha)
        throws IOException, InterruptedException {
        String destination = "HEAD:refs/heads/" + releaseBranch;
        if (ReleaseTextUtils.trimToNull(expectedOldSha) == null) {
            runGit("push", remoteUrl, destination);
            return;
        }
        runGit(
            "push",
            "--force-with-lease=refs/heads/" + releaseBranch + ":" + expectedOldSha,
            remoteUrl,
            destination
        );
    }

    public void runGit(String... args) throws IOException, InterruptedException {
        CommandResult result = runGitCapture(args);
        if (result.exitCode != 0) {
            throw gitCommandException(result, args);
        }
    }

    private int runGitAllowFailure(String... args) throws IOException, InterruptedException {
        return runGitCapture(args).exitCode;
    }

    private CommandResult runGitCapture(String... args) throws IOException, InterruptedException {
        String[] command = new String[args.length + 1];
        command[0] = "git";
        System.arraycopy(args, 0, command, 1, args.length);
        return ReleaseProcessUtils.runCapture(repoRoot, command);
    }

    private IllegalStateException gitCommandException(CommandResult result, String... args) {
        String error = ReleaseTextUtils.trimToNull(ReleaseTextUtils.redactSensitiveText(result.stderrText()));
        return new IllegalStateException(error == null
            ? ReleaseMessages.gitCommandFailed(ReleaseTextUtils.redactSensitiveText(Arrays.asList(args).toString()))
            : error);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            String trimmed = ReleaseTextUtils.trimToNull(value);
            if (trimmed != null) {
                return trimmed;
            }
        }
        return null;
    }
}
