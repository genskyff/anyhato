import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;

final Path metadata = Path.of("gradle/verification-metadata.xml");

record Component(int start, int end, Map<String, String> hashes) {}

Map<String, Component> read(String xml) throws Exception {
    var parser = XMLInputFactory.newFactory();
    parser.setProperty(XMLInputFactory.SUPPORT_DTD, false);
    parser.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
    var reader = parser.createXMLStreamReader(new StringReader(xml));
    var components = new LinkedHashMap<String, Component>();
    Map<String, String> hashes = null;
    String id = null, artifact = null;
    int start = 0;
    while (reader.hasNext()) {
        int event = reader.next();
        if (event == XMLStreamConstants.START_ELEMENT) {
            switch (reader.getLocalName()) {
                case "component" -> {
                    id = String.join(":", reader.getAttributeValue(null, "group"),
                            reader.getAttributeValue(null, "name"), reader.getAttributeValue(null, "version"));
                    start = reader.getLocation().getLineNumber() - 1;
                    hashes = new HashMap<>();
                }
                case "artifact" -> artifact = reader.getAttributeValue(null, "name");
                case "sha256" -> {
                    var value = reader.getAttributeValue(null, "value");
                    if (hashes.put(artifact, value) != null) {
                        throw new IOException("Duplicate checksum for " + id + "/" + artifact);
                    }
                }
            }
        } else if (event == XMLStreamConstants.END_ELEMENT && reader.getLocalName().equals("component")) {
            var component = new Component(start, reader.getLocation().getLineNumber(), hashes);
            if (hashes.isEmpty() || components.put(id, component) != null) {
                throw new IOException("Expected one SHA-256 component per version: " + id);
            }
        }
    }
    reader.close();
    if (components.isEmpty()) throw new IOException("Empty verification metadata");
    return components;
}

String prune(String original, String generated) throws Exception {
    var current = read(original);
    var used = read(generated);
    for (var entry : used.entrySet()) {
        var trusted = current.get(entry.getKey());
        if (trusted == null || !trusted.hashes.entrySet().containsAll(entry.getValue().hashes.entrySet())) {
            throw new IOException("New or changed checksums for " + entry.getKey() + ". Review dependency changes first.");
        }
    }

    // Other hosts can need different artifacts of the same version, such as AAPT2 binaries
    var lines = original.split("(?<=\n)");
    int removed = 0;
    for (var entry : current.entrySet()) {
        if (used.containsKey(entry.getKey())) continue;
        var component = entry.getValue();
        Arrays.fill(lines, component.start, component.end, "");
        removed += component.hashes.size();
        IO.println("Unused: " + entry.getKey());
    }
    var candidate = String.join("", lines);
    if (!read(candidate).keySet().equals(used.keySet())) throw new IOException("Unexpected XML layout");
    IO.println("Unused checksums: " + removed);
    return candidate;
}

void copyProject(Path work) throws Exception {
    var git = new ProcessBuilder("git", "ls-files", "-z", "--cached", "--others", "--exclude-standard")
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
    var files = new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    if (git.waitFor() != 0) throw new IOException("Could not list project files");
    for (var name : files.split("\0")) {
        var file = Path.of(name);
        if (file.equals(metadata) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
        var target = work.resolve(file).normalize();
        if (!target.startsWith(work)) throw new IOException("Invalid project path: " + file);
        Files.createDirectories(target.getParent());
        Files.copy(file, target);
    }
}

void build(Path work, String[] tasks, String... options) throws Exception {
    var command = new ArrayList<>(List.of(ProcessHandle.current().info().command().orElseThrow(),
            "-jar", "gradle/wrapper/gradle-wrapper.jar", "--no-configuration-cache",
            "--no-watch-fs", "--refresh-dependencies"));
    Collections.addAll(command, tasks);
    Collections.addAll(command, options);
    var gradle = new ProcessBuilder(command).directory(work.toFile()).inheritIO().start();
    if (gradle.waitFor() != 0) throw new IOException("Gradle failed. Verification metadata unchanged.");
}

void main(String[] tasks) throws Exception {
    var root = Path.of("").toRealPath();
    var cache = Files.createDirectories(root.resolve(".gradle"));
    if (!cache.equals(cache.toRealPath()) || !root.resolve(metadata).equals(metadata.toRealPath())) {
        throw new IOException("Expected project-local Gradle files");
    }
    var original = Files.readString(metadata);
    var work = Files.createTempDirectory(cache, "deps-clean-");
    try {
        // Locked builds skip some parent POMs and versions resolved by deps-lock
        var scan = work.resolve("scan");
        copyProject(scan);
        build(scan, tasks, "--write-locks", "--write-verification-metadata", "sha256");
        var candidate = prune(original, Files.readString(scan.resolve(metadata)));

        // A separate copy verifies the candidate with the project's original locks
        var check = work.resolve("check");
        copyProject(check);
        var file = check.resolve(metadata);
        Files.writeString(file, candidate);
        build(check, tasks, "--dependency-verification", "strict");
        if (!original.equals(Files.readString(metadata)) || !candidate.equals(Files.readString(file))) {
            throw new IOException("Verification metadata changed during cleanup");
        }
        if (!candidate.equals(original)) {
            Files.move(file, metadata, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
    } finally {
        if (!work.equals(work.toRealPath())) throw new IOException("Temporary directory changed");
        try (var tree = Files.walk(work)) {
            for (var path : tree.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }
}
