package io.github.sonofmagic.javachanges.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MavenReactorTest {
    @TempDir
    Path root;

    @Test
    void usesLocalVersionPropertyForOrderAndRewritesOnlyMatchingPublishReferences() throws Exception {
        writeReactor("1.0.0", "");
        MavenReactor reactor = MavenReactor.load(root);
        Map<String, String> targets = new LinkedHashMap<>();
        targets.put("consumer", "1.1.0-ci-SNAPSHOT");
        targets.put("library", "1.1.0-ci-SNAPSHOT");
        targets.put("legacy", "2.1.0-ci-SNAPSHOT");

        assertEquals(Arrays.asList("library", "consumer", "legacy"), reactor.publishOrder(targets)
            .stream().map(module -> module.artifactId).collect(Collectors.toList()));

        reactor.writeVersions(targets);
        assertTrue(readConsumer().contains("<version>${library.version}</version>"));
        reactor.preparePublish(targets);

        String staged = readConsumer();
        assertTrue(staged.contains("<library.version>1.0.0</library.version>"));
        assertTrue(staged.contains("<artifactId>library</artifactId>\n        <version>1.1.0-ci-SNAPSHOT</version>"));
        assertTrue(staged.contains("<artifactId>legacy</artifactId>\n            <version>${library.version}</version>"));
    }

    @Test
    void keepsVersionPropertyInReleasePom() throws Exception {
        writeReactor("1.0.0", "");

        MavenReactor.load(root).preparePublish(Collections.singletonMap("consumer", "1.0.0"));

        assertTrue(readConsumer().contains("<version>${library.version}</version>"));
    }

    @Test
    void rejectsPropertyWhoseValueIsAnExpression() throws Exception {
        writeReactor("${other.version}", "");

        assertThrows(IllegalArgumentException.class, () -> MavenReactor.load(root));
    }

    @Test
    void rejectsDependencyPropertyOverriddenByAProfile() throws Exception {
        writeReactor("1.0.0", "<profiles><profile><id>override</id>"
            + "<properties><library.version>2.0.0</library.version></properties></profile></profiles>");

        assertThrows(IllegalArgumentException.class, () -> MavenReactor.load(root));
    }

    private void writeReactor(String propertyValue, String profiles) throws Exception {
        writePom("", "root", "1.0.0", "<packaging>pom</packaging><modules>"
            + "<module>consumer</module><module>library</module><module>legacy</module></modules>");
        writePom("library", "library", "1.0.0", "");
        writePom("legacy", "legacy", "2.0.0", "");
        writePom("consumer", "consumer", "1.0.0", "<properties><library.version>" + propertyValue
            + "</library.version></properties>\n"
            + "<dependencies><dependency><groupId>example</groupId><artifactId>library</artifactId>\n"
            + "        <version>${library.version}</version></dependency></dependencies>\n"
            + "<dependencyManagement><dependencies><dependency><groupId>example</groupId><artifactId>legacy</artifactId>\n"
            + "            <version>${library.version}</version></dependency></dependencies></dependencyManagement>\n"
            + profiles);
    }

    private void writePom(String directory, String artifactId, String version, String configuration) throws Exception {
        Path path = root.resolve(directory);
        Files.createDirectories(path);
        String pom = "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><modelVersion>4.0.0</modelVersion>"
            + "<groupId>example</groupId><artifactId>" + artifactId + "</artifactId>"
            + "<version>" + version + "</version>" + configuration + "</project>";
        Files.write(path.resolve("pom.xml"), pom.getBytes(StandardCharsets.UTF_8));
    }

    private String readConsumer() throws Exception {
        return new String(Files.readAllBytes(root.resolve("consumer/pom.xml")), StandardCharsets.UTF_8);
    }
}
