package com.sohu.tv.skills.domain;

import lombok.Getter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

@Getter
public class Skill {

    private static final Pattern FRONT_MATTER_PATTERN = Pattern.compile("^---\\s*\\n(.*?)\\n---\\s*\\n(.*)", Pattern.DOTALL);

    private static final String SKILL_MARKDOWN = "SKILL.md";

    private final String slug;

    private final Path directory;

    private final Path instructionsPath;

    private final SkillMetadata metadata;

    private final List<Path> resources;

    private final Path zipPath;

    private final String zipRootPrefix;

    private final Set<String> zipMembers;

    public Skill(String slug, Path directory, Path instructionsPath, SkillMetadata metadata, List<Path> resources, Path zipPath, String zipRootPrefix) {
        this.slug = slug;
        this.directory = directory;
        this.instructionsPath = instructionsPath;
        this.metadata = metadata;
        this.resources = resources != null ? List.copyOf(resources) : Collections.emptyList();
        this.zipPath = zipPath;
        this.zipRootPrefix = zipRootPrefix != null ? zipRootPrefix : "";
        this.zipMembers = initializeZipMembers();
    }

    private Set<String> initializeZipMembers() {
        if (zipPath == null) {
            return null;
        }
        try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
            Set<String> members = new HashSet<>();
            zipFile.stream()
                    .filter(entry -> !entry.isDirectory())
                    .map(ZipEntry::getName)
                    .forEach(name -> {
                        if (!zipRootPrefix.isEmpty() && name.startsWith(zipRootPrefix)) {
                            members.add(name.substring(zipRootPrefix.length()));
                        } else if (zipRootPrefix.isEmpty()) {
                            members.add(name);
                        }
                    });
            return Collections.unmodifiableSet(members);
        } catch (IOException e) {
            // Log warning or handle exception appropriately
            return Collections.emptySet();
        }
    }

    public boolean isZip() {
        return zipPath != null;
    }

    public byte[] openBytes(String relPath) throws IOException {
        if (isZip()) {
            try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
                String zipMemberPath = zipRootPrefix + relPath;
                ZipEntry entry = zipFile.getEntry(zipMemberPath);
                if (entry == null) {
                    throw new IOException("Entry not found in zip: " + zipMemberPath);
                }
                return zipFile.getInputStream(entry).readAllBytes();
            }
        } else {
            return Files.readAllBytes(directory.resolve(relPath));
        }
    }

    public boolean exists(String relPath) {
        if (isZip()) {
            return zipMembers != null && zipMembers.contains(relPath);
        } else {
            return Files.exists(directory.resolve(relPath));
        }
    }

    public Iterator<String> iterResourcePaths() {
        if (isZip()) {
            return zipMembers.stream()
                    .filter(name -> !name.equals(SKILL_MARKDOWN))
                    .filter(name -> !name.contains("__MACOSX/") && !name.endsWith(".DS_Store"))
                    .sorted()
                    .iterator();
        } else {
            try (Stream<Path> stream = Files.walk(directory)) {
                return stream
                        .filter(Files::isRegularFile)
                        .filter(path -> !path.equals(instructionsPath))
                        .map(path -> directory.relativize(path).toString().replace('\\', '/'))
                        .sorted()
                        .collect(Collectors.toList())
                        .iterator();
            } catch (IOException e) {
                return Collections.emptyIterator();
            }
        }
    }

    public String readBody() throws IOException {
        String text;
        if (isZip()) {
            byte[] data = openBytes(SKILL_MARKDOWN);
            text = new String(data, StandardCharsets.UTF_8);
        } else {
            text = Files.readString(instructionsPath, StandardCharsets.UTF_8);
        }

        Matcher match = FRONT_MATTER_PATTERN.matcher(text);
        if (match.find()) {
            return match.group(2).stripLeading();
        }
        throw new IOException("Skill " + slug + " is missing YAML front matter and cannot be served.");
    }

}
