package airhacks.zs3.version.control;

import airhacks.zs3.Origin;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Resolves the application version without external dependencies. Intended to
 * be copied into java-cli-app projects as a source snippet rather than consumed
 * as a library.
 *
 * <p>Sources are tried in order, the first hit wins:
 * <ol>
 *   <li>{@code Implementation-Version} of the JAR manifest — the packaged case</li>
 *   <li>{@code version.txt} at the classpath root — resources bundled into the JAR or on the classpath</li>
 *   <li>{@code version.txt} in the current working directory — running from sources during development</li>
 * </ol>
 */
@Origin(url = "https://github.com/AdamBien/zversion", version = "d35b050")
public interface Version {

    String versionFile = "version.txt";
    Path versionPath = Path.of(versionFile);

    /**
     * Resolves the version using the lookup order described on {@link Version}.
     *
     * @return the stripped version string from the first available source
     * @throws IllegalStateException if no source provides a version, or a
     *         source exists but cannot be read
     */
    public static String current() {
        var fromManifest = Version.class.getPackage().getImplementationVersion();
        if (fromManifest != null) {
            return fromManifest.strip();
        }
        try (var in = Version.class.getClassLoader().getResourceAsStream(versionFile)) {
            if (in != null) {
                return new String(in.readAllBytes()).strip();
            }
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read " + versionPath + " from classpath", e);
        }
        return fromFilesystem();
    }

    /**
     * Last-resort lookup, resolved relative to the working directory — the
     * result depends on where the application is launched from.
     */
    static String fromFilesystem() {
        try {
            return Files.readString(versionPath).strip();
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read " + versionPath, e);
        }
    }
}
