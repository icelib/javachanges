package io.github.sonofmagic.javachanges.maven;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

import java.util.ArrayList;
import java.util.List;

@Mojo(name = "sync-snapshot", defaultPhase = LifecyclePhase.NONE, threadSafe = true, requiresProject = true)
public final class JavaChangesSyncSnapshotMojo extends AbstractJavaChangesMojo {

    @Parameter(property = "javachanges.releasePlanFile", defaultValue = ".changesets/release-plan.json")
    private String releasePlanFile;

    @Parameter(property = "javachanges.tag")
    private String tag;

    @Parameter(property = "javachanges.apply", defaultValue = "false")
    private boolean apply;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        List<String> args = new ArrayList<String>();
        JavaChangesMavenPluginSupport.addOption(args, "--release-plan-file", releasePlanFile);
        JavaChangesMavenPluginSupport.addOption(args, "--tag", tag);
        JavaChangesMavenPluginSupport.addFlag(args, "--apply", apply);
        executeStructuredGoal("sync-snapshot", "sync-snapshot", args.toArray(new String[0]));
    }
}
