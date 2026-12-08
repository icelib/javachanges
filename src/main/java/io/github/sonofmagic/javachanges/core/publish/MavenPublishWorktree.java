package io.github.sonofmagic.javachanges.core.publish;

import io.github.sonofmagic.javachanges.core.CommandResult;
import io.github.sonofmagic.javachanges.core.OutputFormat;
import io.github.sonofmagic.javachanges.core.ReleaseProcessUtils;
import io.github.sonofmagic.javachanges.core.ReleaseTextUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

final class MavenPublishWorktree implements AutoCloseable {
    private final Path gitRoot;
    private final Path checkout;
    private final Path project;

    private MavenPublishWorktree(Path gitRoot, Path checkout, Path project) {
        this.gitRoot = gitRoot;
        this.checkout = checkout;
        this.project = project;
    }

    static MavenPublishWorktree create(Path project, Path checkout, boolean dirty)
        throws IOException, InterruptedException {
        Path canonicalProject = project.toRealPath();
        String root = ReleaseProcessUtils.gitTextAllowEmpty(canonicalProject, "rev-parse", "--show-toplevel").trim();
        Path gitRoot = canonicalProject.getFileSystem().getPath(root).toRealPath();
        MavenPublishWorktree worktree = new MavenPublishWorktree(gitRoot, checkout,
            checkout.resolve(gitRoot.relativize(canonicalProject)));
        ReleaseProcessUtils.gitTextAllowEmpty(gitRoot, "worktree", "add", "--detach", checkout.toString(), "HEAD");
        if (dirty) {
            try {
                worktree.copyChanges();
            } catch (IOException | InterruptedException | RuntimeException exception) {
                try {
                    worktree.close();
                } catch (IOException cleanupFailure) {
                    exception.addSuppressed(cleanupFailure);
                }
                throw exception;
            }
        }
        return worktree;
    }

    Path projectDirectory() {
        return project;
    }

    private void copyChanges() throws IOException, InterruptedException {
        String files = ReleaseProcessUtils.gitTextAllowEmpty(gitRoot, "-c", "core.quotepath=false",
            "ls-files", "-z", "--cached", "--others", "--exclude-standard");
        for (String file : files.split("\0")) {
            if (file.isEmpty()) {
                continue;
            }
            Path source = gitRoot.resolve(file);
            Path destination = checkout.resolve(file);
            if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            if (Files.exists(source, LinkOption.NOFOLLOW_LINKS)) {
                Files.createDirectories(destination.getParent());
                Files.copy(source, destination, LinkOption.NOFOLLOW_LINKS, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.COPY_ATTRIBUTES);
            } else {
                Files.deleteIfExists(destination);
            }
        }
    }

    static int runMaven(Path directory, List<String> args, OutputFormat format) throws IOException, InterruptedException {
        if (format == OutputFormat.TEXT) {
            return ReleaseProcessUtils.runCommand(args, directory);
        }
        CommandResult result = ReleaseProcessUtils.runCapture(directory, args);
        if (result.exitCode != 0) {
            System.err.print(ReleaseTextUtils.redactSensitiveText(result.stdoutText() + result.stderrText()));
        }
        return result.exitCode;
    }

    @Override
    public void close() throws IOException {
        try {
            ReleaseProcessUtils.gitTextAllowEmpty(gitRoot, "worktree", "remove", "--force", checkout.toString());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while removing temporary Maven worktree " + checkout, exception);
        }
    }
}
