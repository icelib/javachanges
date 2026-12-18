package io.github.sonofmagic.javachanges.core;

import com.fasterxml.jackson.databind.JsonNode;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Command(name = "sync-snapshot", mixinStandardHelpOptions = true,
    description = "Remove consumed release changesets and plan files from a snapshot branch.")
final class SyncSnapshotCommand extends AbstractCliCommand {
    @Option(names = "--release-plan-file", description = "Applied release-plan manifest.",
        defaultValue = ".changesets/release-plan.json")
    private String releasePlanFile;

    @Option(names = "--tag", description = "Release tag used when no release-plan manifest is available.")
    private String tag;

    @Option(names = {"--apply", "--execute"}, arity = "0..1", fallbackValue = "true", defaultValue = "false",
        description = "Remove consumed changesets and release-plan files without changing the snapshot version file.")
    private boolean apply;

    @Override
    public Integer call() throws Exception {
        Path repoRoot = repoRoot();
        Path planPath = resolvePlanPath(repoRoot);
        JsonNode plan = Files.exists(planPath)
            ? ReleaseJsonUtils.readTree(new String(Files.readAllBytes(planPath), StandardCharsets.UTF_8))
            : null;
        String releaseVersion = text(plan, "releaseVersion");
        if (releaseVersion == null && ReleaseTextUtils.trimToNull(tag) != null) {
            releaseVersion = ReleaseModuleUtils.releaseVersionFromTag(tag);
        }
        if (releaseVersion == null) {
            throw new IllegalStateException("A release plan manifest or --tag is required.");
        }
        String nextSnapshotVersion = text(plan, "nextSnapshotVersion");
        if (nextSnapshotVersion == null) {
            nextSnapshotVersion = releaseVersion + "-SNAPSHOT";
        }
        List<String> changesets = changesets(plan);

        out().println("Release version: " + releaseVersion);
        out().println("Next snapshot: " + nextSnapshotVersion);
        out().println("Consumed changesets: " + changesets.size());
        if (!apply) {
            out().println("Dry-run only. Re-run with --apply true to update the snapshot branch.");
            return success();
        }

        for (String changeset : changesets) {
            Files.deleteIfExists(repoRoot.resolve(ChangesetPaths.DIR).resolve(changeset).normalize());
        }
        Path changesetsDir = repoRoot.resolve(ChangesetPaths.DIR);
        Files.deleteIfExists(changesetsDir.resolve(ChangesetPaths.RELEASE_PLAN_JSON));
        Files.deleteIfExists(changesetsDir.resolve(ChangesetPaths.RELEASE_PLAN_MD));
        out().println("Kept snapshot version file unchanged. Snapshot publishing resolves " + nextSnapshotVersion + ".");
        return success();
    }

    private Path resolvePlanPath(Path repoRoot) {
        Path candidate = PathsSupport.resolve(repoRoot, releasePlanFile);
        return candidate.normalize();
    }

    private static String text(JsonNode root, String name) {
        if (root == null || root.get(name) == null || root.get(name).isNull()) {
            return null;
        }
        return ReleaseTextUtils.trimToNull(root.get(name).asText());
    }

    private static List<String> changesets(JsonNode root) {
        List<String> result = new ArrayList<String>();
        if (root == null || root.get("changesets") == null || !root.get("changesets").isArray()) {
            return result;
        }
        for (JsonNode item : root.get("changesets")) {
            String file = text(item, "file");
            if (file != null && !".".equals(file) && !"..".equals(file)
                && !file.contains("/") && !file.contains("\\")) {
                result.add(file);
            }
        }
        return result;
    }

    private static final class PathsSupport {
        private PathsSupport() {
        }

        private static Path resolve(Path repoRoot, String path) {
            Path candidate = java.nio.file.Paths.get(path);
            return candidate.isAbsolute() ? candidate : repoRoot.resolve(candidate);
        }
    }
}
