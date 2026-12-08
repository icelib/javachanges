package io.github.sonofmagic.javachanges.core;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.github.sonofmagic.javachanges.core.PomModelSupport.directChild;
import static io.github.sonofmagic.javachanges.core.PomModelSupport.directChildren;

/** The statically declared Maven modules and their explicitly pinned reactor coordinates. */
public final class MavenReactor {
    private static final Pattern LITERAL_VERSION = Pattern.compile("[0-9]+\\.[0-9]+\\.[0-9]+(?:[-.][A-Za-z0-9._-]+)?");
    private static final Pattern PROPERTY_REFERENCE = Pattern.compile("\\$\\{([A-Za-z0-9_.-]+)\\}");

    private final Path root;
    private final Map<String, Module> modules = new LinkedHashMap<String, Module>();

    private MavenReactor(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    public static MavenReactor load(Path root) throws IOException {
        MavenReactor reactor = new MavenReactor(root);
        if (!Files.isRegularFile(reactor.root.resolve("pom.xml"))) {
            throw new IllegalArgumentException("Independent versioning requires a Maven repository with a root pom.xml.");
        }
        reactor.readModule(reactor.root.resolve("pom.xml"), new HashSet<Path>());
        for (Module module : reactor.modules()) {
            reactor.readReferences(module);
        }
        return reactor;
    }

    public List<Module> modules() {
        return Collections.unmodifiableList(new ArrayList<Module>(modules.values()));
    }

    public Module requireModule(String artifactId) {
        Module module = modules.get(artifactId);
        if (module == null) {
            throw new IllegalArgumentException("Unknown Maven module " + artifactId + ". Available modules: " + modules.keySet());
        }
        return module;
    }

    public void writeVersions(Map<String, String> versions) throws IOException {
        for (Map.Entry<String, String> entry : versions.entrySet()) {
            Module module = requireModule(entry.getKey());
            module.versionElement.setTextContent(entry.getValue());
            PomModelSupport.write(root.resolve(module.pom), module.document, false);
        }
    }

    public List<Module> publishOrder(Map<String, String> versions) {
        Set<String> visiting = new HashSet<String>();
        Set<Module> ordered = new LinkedHashSet<Module>();
        for (String target : versions.keySet()) {
            visit(requireModule(target), versions, visiting, ordered);
        }
        return new ArrayList<Module>(ordered);
    }

    public void preparePublish(Map<String, String> versions) throws IOException {
        for (String artifactId : versions.keySet()) {
            Module module = requireModule(artifactId);
            for (Reference reference : module.references) {
                String selectedVersion = versions.get(reference.upstream.artifactId);
                if (selectedVersion != null && reference.pinnedVersion.equals(reference.upstream.version)
                    && !selectedVersion.equals(reference.pinnedVersion)) {
                    // Rewrite the reference in the publish copy without changing the shared property.
                    reference.version.setTextContent(selectedVersion);
                }
                if (reference.parent) {
                    Element relativePath = directChild(reference.element, "relativePath");
                    if (relativePath == null) {
                        relativePath = module.document.createElementNS(reference.element.getNamespaceURI(), "relativePath");
                        reference.element.appendChild(relativePath);
                    }
                    relativePath.setTextContent("");
                }
            }
        }
        writeVersions(versions);
    }

    private void readModule(Path pom, Set<Path> visited) throws IOException {
        if (!pom.startsWith(root) || !Files.isRegularFile(pom) || !pom.toRealPath().startsWith(root.toRealPath())) {
            throw new IllegalArgumentException("Maven module POM must be inside the repository: " + pom);
        }
        if (!visited.add(pom.toRealPath())) {
            throw new IllegalArgumentException("Maven module POM appears more than once: " + pom);
        }
        Document document = PomModelSupport.parse(pom);
        Element project = document.getDocumentElement();
        Element parent = directChild(project, "parent");
        String artifactId = elementText(project, "artifactId");
        String groupId = ReleaseTextUtils.firstNonBlank(elementText(project, "groupId"), elementText(parent, "groupId"));
        Element versionElement = directChild(project, "version");
        String version = elementText(project, "version");
        if (artifactId == null || !artifactId.matches("[A-Za-z0-9_.-]+")
            || groupId == null || !groupId.matches("[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("Independent Maven modules require literal groupId and artifactId: " + pom);
        }
        if (!isLiteralVersion(version)) {
            throw new IllegalArgumentException("Independent Maven modules require an explicit literal version in " + pom
                + ". Set the project <version> and pin parent and dependency versions before enabling independent versioning.");
        }
        Module module = new Module(artifactId, groupId, version, root.relativize(pom), document, versionElement);
        if (modules.putIfAbsent(artifactId, module) != null) {
            throw new IllegalArgumentException("Independent Maven modules require unique artifactIds: " + artifactId);
        }
        Element children = directChild(project, "modules");
        if (children != null) {
            for (Element child : directChildren(children, "module")) {
                Path childPath = pom.getParent().resolve(child.getTextContent().trim()).normalize();
                readModule(Files.isDirectory(childPath) ? childPath.resolve("pom.xml") : childPath, visited);
            }
        }
    }

    private void readReferences(Module module) {
        Element project = module.document.getDocumentElement();
        addReference(module, directChild(project, "parent"), true, true);
        readDependencies(module, project);
        Element profiles = directChild(project, "profiles");
        if (profiles != null) {
            for (Element profile : directChildren(profiles, "profile")) {
                readDependencies(module, profile);
            }
        }
    }

    private void readDependencies(Module module, Element model) {
        Element dependencies = directChild(model, "dependencies");
        if (dependencies != null) {
            for (Element dependency : directChildren(dependencies, "dependency")) {
                addReference(module, dependency, false, true);
            }
        }
        Element management = directChild(model, "dependencyManagement");
        Element managed = management == null ? null : directChild(management, "dependencies");
        if (managed != null) {
            for (Element dependency : directChildren(managed, "dependency")) {
                addReference(module, dependency, false, "import".equals(elementText(dependency, "scope")));
            }
        }
    }

    private void addReference(Module owner, Element element, boolean parent, boolean requiresBuild) {
        Module upstream = modules.get(elementText(element, "artifactId"));
        if (upstream == null || !upstream.groupId.equals(elementText(element, "groupId"))) {
            return;
        }
        Element version = directChild(element, "version");
        String pinned = elementText(element, "version");
        if (!parent && pinned != null) {
            Matcher property = PROPERTY_REFERENCE.matcher(pinned);
            if (property.matches()) {
                pinned = dependencyVersionProperty(owner, property.group(1));
            }
        }
        if (!isLiteralVersion(pinned)) {
            throw new IllegalArgumentException("Pin the version of " + upstream.artifactId + " in " + owner.pom
                + " before enabling independent Maven versioning.");
        }
        owner.references.add(new Reference(upstream, element, version, pinned, parent, requiresBuild));
    }

    private static String dependencyVersionProperty(Module owner, String name) {
        if (name.startsWith("project.") || name.startsWith("pom.") || name.startsWith("env.")
            || name.equals("basedir") || name.equals("baseUri")) {
            return null;
        }
        Element project = owner.document.getDocumentElement();
        Element profiles = directChild(project, "profiles");
        if (profiles != null) {
            for (Element profile : directChildren(profiles, "profile")) {
                Element properties = directChild(profile, "properties");
                if (properties != null && directChild(properties, name) != null) {
                    return null;
                }
            }
        }
        return elementText(directChild(project, "properties"), name);
    }

    private static boolean isLiteralVersion(String version) {
        return version != null && LITERAL_VERSION.matcher(version).matches();
    }

    private void visit(Module module, Map<String, String> versions, Set<String> visiting, Set<Module> ordered) {
        if (ordered.contains(module)) {
            return;
        }
        if (!visiting.add(module.artifactId)) {
            throw new IllegalArgumentException("Circular Maven publish dependencies involving " + module.artifactId);
        }
        for (Reference reference : module.references) {
            if (reference.requiresBuild && versions.containsKey(reference.upstream.artifactId)
                && reference.pinnedVersion.equals(reference.upstream.version)) {
                visit(reference.upstream, versions, visiting, ordered);
            }
        }
        visiting.remove(module.artifactId);
        ordered.add(module);
    }

    private static String elementText(Element parent, String name) {
        Element child = parent == null ? null : directChild(parent, name);
        return child == null ? null : ReleaseTextUtils.trimToNull(child.getTextContent());
    }

    public static final class Module {
        public final String artifactId;
        public final String version;
        public final Path pom;
        private final String groupId;
        private final Document document;
        private final Element versionElement;
        private final List<Reference> references = new ArrayList<Reference>();

        private Module(String artifactId, String groupId, String version, Path pom, Document document, Element versionElement) {
            this.artifactId = artifactId;
            this.groupId = groupId;
            this.version = version;
            this.pom = pom;
            this.document = document;
            this.versionElement = versionElement;
        }
    }

    private static final class Reference {
        private final Module upstream;
        private final Element element;
        private final Element version;
        private final String pinnedVersion;
        private final boolean parent;
        private final boolean requiresBuild;

        private Reference(Module upstream, Element element, Element version, String pinnedVersion,
                          boolean parent, boolean requiresBuild) {
            this.upstream = upstream;
            this.element = element;
            this.version = version;
            this.pinnedVersion = pinnedVersion;
            this.parent = parent;
            this.requiresBuild = requiresBuild;
        }
    }
}
