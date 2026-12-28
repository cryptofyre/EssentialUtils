package org.cryptofyre.essentialUtils.updater;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateCheckerTest {

    @Test
    void comparesSemverBeforeBuildNumbers() {
        assertTrue(UpdateChecker.isNewerVersion("1.0.0-build.50", "2.0.0-build.1"));
        assertFalse(UpdateChecker.isNewerVersion("2.0.0-build.1", "1.0.0-build.50"));
        assertTrue(UpdateChecker.isNewerVersion("1.0.0-build.42", "1.0.0-build.43"));
        assertFalse(UpdateChecker.isNewerVersion("1.0.0-build.42", "1.0.0-build.42"));
        assertTrue(UpdateChecker.isNewerVersion("1.0.0-dev", "1.0.0-build.1"));
        assertTrue(UpdateChecker.isNewerVersion("1.0.0", "1.0.1"));
        assertTrue(UpdateChecker.isNewerVersion("1.0.0", "1.0.0-build.1"));
        assertFalse(UpdateChecker.isNewerVersion("1.2.0", "1.1.9"));
    }

    @Test
    void rejectsPathTraversalAndUnsafeVersions() {
        assertTrue(UpdateChecker.isSafeVersion("1.0.0-build.42"));
        assertTrue(UpdateChecker.isSafeVersion("2.1.0_rc1"));
        assertFalse(UpdateChecker.isSafeVersion("../../evil"));
        assertFalse(UpdateChecker.isSafeVersion("1.0.0/../other"));
        assertFalse(UpdateChecker.isSafeVersion("1.0.0/evil"));
        assertFalse(UpdateChecker.isSafeVersion("1.0.0\\evil"));
        assertFalse(UpdateChecker.isSafeVersion(""));
        assertFalse(UpdateChecker.isSafeVersion(null));
    }

    @Test
    void validatesGitHubHttpsDownloadUrlsOnly() {
        assertTrue(UpdateChecker.isAllowedDownloadUrl("https://github.com/cryptofyre/EssentialUtils/releases/download/v1.0.0/EssentialUtils-1.0.0.jar"));
        assertTrue(UpdateChecker.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/12345"));
        assertFalse(UpdateChecker.isAllowedDownloadUrl("http://github.com/cryptofyre/EssentialUtils/releases/download/v1.0.0/file.jar"));
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://evil.example.com/EssentialUtils-1.0.0.jar"));
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://github.com.evil.com/file.jar"));
        assertFalse(UpdateChecker.isAllowedDownloadUrl("file:///etc/passwd"));
        assertFalse(UpdateChecker.isAllowedDownloadUrl(""));
    }

    @Test
    void validatesOwnerAndRepoIdentifiers() {
        assertTrue(UpdateChecker.isSafeIdentifier("cryptofyre"));
        assertTrue(UpdateChecker.isSafeIdentifier("EssentialUtils"));
        assertFalse(UpdateChecker.isSafeIdentifier("../other"));
        assertFalse(UpdateChecker.isSafeIdentifier("owner/repo"));
        assertFalse(UpdateChecker.isSafeIdentifier(".."));
        assertFalse(UpdateChecker.isSafeIdentifier(""));
    }
}
