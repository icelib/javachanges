package io.github.sonofmagic.javachanges.core.changeset;

import io.github.sonofmagic.javachanges.core.ReleaseLevel;

import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Changeset {
    public final Path path;
    public final String fileName;
    public final ReleaseLevel release;
    public final String type;
    public final List<String> modules;
    public final String summary;
    public final String body;
    private final Map<String, ReleaseLevel> moduleLevels;

    public Changeset(Path path, String fileName, ReleaseLevel release, String type,
                     List<String> modules, String summary, String body) {
        this(path, fileName, release, type, modules, summary, body, Collections.<String, ReleaseLevel>emptyMap());
    }

    Changeset(Path path, String fileName, ReleaseLevel release, String type, List<String> modules,
              String summary, String body, Map<String, ReleaseLevel> moduleLevels) {
        this.path = path;
        this.fileName = fileName;
        this.release = release;
        this.type = type;
        this.modules = modules;
        this.summary = summary;
        this.body = body;
        this.moduleLevels = Collections.unmodifiableMap(new LinkedHashMap<String, ReleaseLevel>(moduleLevels));
    }

    public ReleaseLevel levelFor(String module) {
        return moduleLevels.getOrDefault(module, release);
    }
}
