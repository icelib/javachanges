package io.github.sonofmagic.javachanges.core;

public final class JavaChangesVersion {
    static final String FALLBACK_RELEASED_VERSION = "1.7.0";

    private JavaChangesVersion() {
    }

    public static boolean supportsSkipUnrelatedTags(String version) {
        if (version == null) {
            return false;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
            .compile("^([0-9]+)\\.([0-9]+)\\.([0-9]+)(?:[-+].+)?$").matcher(version);
        if (!matcher.matches()) {
            return false;
        }
        try {
            long major = Long.parseLong(matcher.group(1));
            long minor = Long.parseLong(matcher.group(2));
            return major > 1 || (major == 1 && minor >= 18);
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    public static String releasedVersion(String explicitVersion) {
        String explicit = ReleaseTextUtils.trimToNull(explicitVersion);
        if (explicit != null) {
            return explicit;
        }
        String implementationVersion =
            ReleaseTextUtils.trimToNull(JavaChangesCli.class.getPackage().getImplementationVersion());
        if (implementationVersion != null) {
            return implementationVersion.endsWith("-SNAPSHOT")
                ? implementationVersion.substring(0, implementationVersion.length() - "-SNAPSHOT".length())
                : implementationVersion;
        }
        return FALLBACK_RELEASED_VERSION;
    }
}
