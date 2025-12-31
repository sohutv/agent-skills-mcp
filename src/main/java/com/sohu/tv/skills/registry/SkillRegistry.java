package com.sohu.tv.skills.registry;

import com.sohu.tv.skills.domain.Skill;
import com.sohu.tv.skills.domain.SkillMetadata;
import com.sohu.tv.skills.exception.SkillError;
import com.sohu.tv.skills.exception.SkillValidationError;
import com.sohu.tv.skills.util.SkillUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

@Slf4j
public class SkillRegistry {

    private static final String SKILL_MARKDOWN = "SKILL.md";

    private final Path root;

    private final Map<String, Skill> skillsBySlug = new HashMap<>();

    private final Map<String, Skill> skillsByName = new HashMap<>();

    public SkillRegistry(Path root) {
        this.root = root;
    }

    public Collection<Skill> getSkills() {
        return Collections.unmodifiableCollection(skillsBySlug.values());
    }

    public void load() {
        if (!Files.exists(root) || !Files.isDirectory(root)) {
            throw new SkillError("Skills root " + root + " does not exist or is not a directory.");
        }

        log.info("Discovering skills in {}", root);
        skillsBySlug.clear();
        skillsByName.clear();

        scanDirectory(root.toAbsolutePath());

        log.info("Loaded {} skills", skillsBySlug.size());
    }

    private void scanDirectory(Path directory) {
        Path skillMdPath = directory.resolve(SKILL_MARKDOWN);
        if (Files.isRegularFile(skillMdPath)) {
            registerDirSkill(directory, skillMdPath);
            return;
        }

        List<Path> entries;
        try (Stream<Path> stream = Files.list(directory)) {
            entries = stream.sorted().toList();
        } catch (IOException e) {
            log.warn("Cannot read directory {}: {}", directory, e.getMessage());
            return;
        }

        for (Path entry : entries) {
            if (Files.isDirectory(entry)) {
                scanDirectory(entry);
            }
        }

        for (Path entry : entries) {
            if (Files.isRegularFile(entry)) {
                String lowerName = entry.getFileName().toString().toLowerCase();
                if (lowerName.endsWith(".zip") || lowerName.endsWith(".skill")) {
                    tryRegisterZipSkill(entry);
                }
            }
        }
    }

    private void registerDirSkill(Path directory, Path skillMd) {
        try {
            Map.Entry<SkillMetadata, String> parsed = SkillUtils.parseSkillMd(skillMd);
            SkillMetadata metadata = parsed.getKey();

            String slug = SkillUtils.slugify(metadata.getName());
            if (skillsBySlug.containsKey(slug)) {
                log.error("Duplicate skill slug '{}'; skipping {}", slug, directory);
                return;
            }

            if (skillsByName.containsKey(metadata.getName())) {
                log.warn("Duplicate skill name '{}' found in {}; only first occurrence is kept", metadata.getName(), directory);
                return;
            }

            List<Path> resources = collectResources(directory);

            Skill skill = new Skill(
                    slug,
                    directory.toAbsolutePath(),
                    skillMd.toAbsolutePath(),
                    metadata,
                    resources,
                    null,
                    ""
            );

            if (!directory.getFileName().toString().equals(slug)) {
                log.debug("Skill directory name '{}' does not match slug '{}'", directory.getFileName(), slug);
            }

            skillsBySlug.put(slug, skill);
            skillsByName.put(metadata.getName(), skill);

        } catch (SkillValidationError | IOException e) {
            log.warn("Skipping invalid skill at {}: {}", directory, e.getMessage());
        }
    }

    private void tryRegisterZipSkill(Path zipPath) {
        try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
            Set<String> members = zipFile.stream()
                    .filter(entry -> !entry.isDirectory())
                    .map(ZipEntry::getName)
                    .collect(Collectors.toSet());

            String skillMdPath = null;
            String zipRootPrefix = "";

            if (members.contains(SKILL_MARKDOWN)) {
                skillMdPath = SKILL_MARKDOWN;
            } else {
                Set<String> topLevelDirs = new HashSet<>();
                zipFile.stream().forEach(entry -> {
                    String name = entry.getName();
                    if (name.contains("/")) {
                        topLevelDirs.add(name.split("/", 2)[0]);
                    }
                });

                if (topLevelDirs.size() == 1) {
                    String topDir = topLevelDirs.iterator().next();
                    String candidate = topDir + "/" + SKILL_MARKDOWN;
                    if (members.contains(candidate)) {
                        skillMdPath = candidate;
                        zipRootPrefix = topDir + "/";
                    }
                }
            }

            if (skillMdPath == null) {
                log.debug("Zip {} missing SKILL.md at root or in single top-level directory; skipping", zipPath);
                return;
            }

            ZipEntry mdEntry = zipFile.getEntry(skillMdPath);
            String skillMdText = new String(zipFile.getInputStream(mdEntry).readAllBytes(), StandardCharsets.UTF_8);

            Map.Entry<SkillMetadata, String> parsed = SkillUtils.parseSkillMdContent(skillMdText, zipPath + " SKILL.md");
            SkillMetadata metadata = parsed.getKey();

            String slug = SkillUtils.slugify(metadata.getName());
            if (skillsBySlug.containsKey(slug)) {
                log.warn("Duplicate skill slug '{}'; skipping zip {}", slug, zipPath);
                return;
            }

            if (skillsByName.containsKey(metadata.getName())) {
                log.warn("Duplicate skill name '{}' found in zip {}; skipping", metadata.getName(), zipPath);
                return;
            }

            Skill skill = new Skill(
                    slug,
                    zipPath.getParent().toAbsolutePath(),
                    zipPath.toAbsolutePath(),
                    metadata,
                    Collections.emptyList(),
                    zipPath.toAbsolutePath(),
                    zipRootPrefix
            );

            skillsBySlug.put(slug, skill);
            skillsByName.put(metadata.getName(), skill);
            log.debug("Registered zip-based skill '{}' from {} (root_prefix='{}')", slug, zipPath, zipRootPrefix);

        } catch (IOException | SkillValidationError e) {
            log.warn("Invalid or corrupt zip file or skill metadata: {}: {}", zipPath, e.getMessage());
        }
    }

    private List<Path> collectResources(Path directory) {
        Path root = directory.toAbsolutePath();
        Path skillMdPath = root.resolve(SKILL_MARKDOWN);
        List<Path> files = new ArrayList<>();

        try (Stream<Path> stream = Files.walk(root)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> !path.equals(skillMdPath))
                    .sorted()
                    .forEach(files::add);
        } catch (IOException e) {
            log.warn("Error collecting resources in {}: {}", directory, e.getMessage());
        }
        return files;
    }

    public Skill get(String slug) {
        Skill skill = skillsBySlug.get(slug);
        if (skill == null) {
            throw new SkillError("Unknown skill '" + slug + "'");
        }
        return skill;
    }
}
