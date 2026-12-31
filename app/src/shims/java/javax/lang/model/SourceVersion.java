package javax.lang.model;

/**
 * Minimal Android compatibility shim for Eclipse JDT ECJ.
 *
 * Android does not ship the Java SE javax.lang.model API. ECJ 3.42.0's
 * batch FileSystem only probes RELEASE_12 to detect a modular JRE.
 * Android has no JRT/module image, so intentionally expose releases only
 * through Java 8; ECJ then uses its classic classpath implementation.
 */
public enum SourceVersion {
    RELEASE_0,
    RELEASE_1,
    RELEASE_2,
    RELEASE_3,
    RELEASE_4,
    RELEASE_5,
    RELEASE_6,
    RELEASE_7,
    RELEASE_8
}
