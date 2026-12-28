# Contributing to EssentialUtils

Thank you for your interest in contributing to EssentialUtils! This document provides guidelines and instructions for contributing.

## Table of Contents

- [Code of Conduct](#code-of-conduct)
- [How to Contribute](#how-to-contribute)
- [Reporting Issues](#reporting-issues)
- [Pull Request Process](#pull-request-process)
- [Development Setup](#development-setup)
- [Code Style Guidelines](#code-style-guidelines)
- [Testing](#testing)

---

## Code of Conduct

Please be respectful and constructive in all interactions. We welcome contributors of all experience levels.

---

## How to Contribute

### Types of Contributions

- **Bug fixes** - Fix issues with existing features
- **New features** - Add new functionality (please discuss first)
- **Documentation** - Improve README, wiki, or code comments
- **Performance** - Optimize existing code
- **Tests** - Add or improve test coverage

### Before You Start

1. Check [existing issues](https://github.com/cryptofyre/EssentialUtils/issues) to see if your idea/bug is already discussed
2. For new features, open an issue first to discuss the implementation
3. For bug fixes, reference the issue number in your PR

---

## Reporting Issues

### Bug Reports

When reporting a bug, please include:

- **Server version**: Paper/Folia version (e.g., Paper 26.4.1 / Folia 26.3)
- **Plugin version**: EssentialUtils version from `/version EssentialUtils`
- **Description**: Clear description of the issue
- **Steps to reproduce**: How to trigger the bug
- **Expected behavior**: What should happen
- **Actual behavior**: What actually happens
- **Logs**: Relevant console errors (use pastebin for long logs)

---

## Pull Request Process

1. Fork and clone the repository
2. Create a branch (`feature/...` or `fix/...`)
3. Make focused, atomic commits following the code style guidelines
4. Build and run tests:

```bash
./gradlew clean build
```

5. Open a PR against `master` linking any related issues

### PR Requirements

- [ ] Code compiles cleanly with zero deprecation/unchecked warnings
- [ ] All unit tests pass (`./gradlew test`)
- [ ] Follows existing code style
- [ ] Folia-compatible (no unsafe thread access or cross-region mutations)
- [ ] Config changes include defaults and safe bounds
- [ ] New features are documented

---

## Development Setup

### Requirements

- **JDK 25** or later (Gradle will auto-provision JDK 25 via Foojay if needed)
- **Gradle 9.9+** (wrapper included)
- **IDE**: IntelliJ IDEA recommended

### Building & Testing

```bash
# Build and run unit tests
./gradlew clean build

# Output JAR location
build/libs/EssentialUtils-<version>.jar

# Local dev servers
./gradlew runServer   # Paper 26.4.1
./gradlew runFolia    # Folia 26.3
```

---

## Code Style Guidelines

### General

- **Java 25**: Use modern Java and Paper API conventions (`Tag`, Data Component API, Adventure 5, `HttpClient`)
- **Indentation**: 4 spaces (no tabs)
- **Line length**: 120 characters max
- **Braces**: K&R style (opening brace on same line)

### Folia Compatibility

**Critical**: All code must be Folia-compatible.

- Use `player.getScheduler()` for per-player tasks and messages
- Use `Bukkit.getRegionScheduler()` for block/chunk/ticket operations at a location
- Use `Bukkit.getAsyncScheduler()` for file and network I/O
- Guard block scans with `BlockUtil.isAccessible(world, x, z)`
- Use `ThreadLocalRandom.current()` and concurrent collections for shared state
- Never schedule tasks inside `onDisable()` / `shutdown()`

---

## Testing

Unit tests use **JUnit 5** under `src/test/java/`. Keep pure logic testable without requiring a booted Bukkit server.

Before submitting a PR, verify:

- [ ] `./gradlew clean build` passes with zero warnings
- [ ] Paper (`./gradlew runServer`) and Folia (`./gradlew runFolia`) load cleanly when making runtime changes
- [ ] Config reload (`/eutils reload`) and module toggles work live
- [ ] Permissions (`essentialutils.*`) are enforced
