import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Run 'java Build.java test' with a JDK 25 installation.
 * Minecraft 26.3 ships named classes, so compilation needs no remapping step.
 * Only the mod's own classes, resources and license enter the output jar.
 */
public final class Build {
    private static final Path ROOT = Path.of("").toAbsolutePath();
    private static final Path BUILD = ROOT.resolve("build");
    private static final Path CACHE = BUILD.resolve("cache");
    private static final String SEP = File.pathSeparator;
    private static final String MOD = "infinity-inventory-2.1.0+26.3.jar";

    private static String hash(Path file) throws Exception {
        var sha = MessageDigest.getInstance("SHA-256");
        try (var in = new java.security.DigestInputStream(Files.newInputStream(file), sha)) {
            in.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    private static void execute(Path directory, String... args) throws Exception {
        int status;
        if (args[0].equals("javac") || args[0].equals("jar")) {
            var tool = java.util.spi.ToolProvider.findFirst(args[0]).orElseThrow();
            status = tool.run(System.out, System.err, Arrays.copyOfRange(args, 1, args.length));
        } else {
            status = new ProcessBuilder(args).directory(directory.toFile()).inheritIO().start().waitFor();
        }
        if (status != 0) throw new IOException(args[0] + " failed with status " + status);
    }

    private static Path download(String url, String sha) throws Exception {
        String name = url.substring(url.lastIndexOf('/') + 1);
        Path out = CACHE.resolve(name);
        if (!Files.isRegularFile(out) || !hash(out).equalsIgnoreCase(sha)) {
            Path tmp = Files.createTempFile(CACHE, "fetch", ".part");
            try {
                System.out.println("Downloading " + name);
                var connection = java.net.URI.create(url).toURL().openConnection();
                connection.setConnectTimeout(20_000);
                connection.setReadTimeout(60_000);
                try (var input = connection.getInputStream()) {
                    Files.copy(input, tmp, StandardCopyOption.REPLACE_EXISTING);
                }
                if (!hash(tmp).equalsIgnoreCase(sha)) throw new IOException("Checksum mismatch for " + name);
                Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(tmp); }
        }
        return out;
    }

    private static String jdk(String name) {
        return Path.of(System.getProperty("java.home"), "bin", name + (SEP.equals(";") ? ".exe" : "")).toString();
    }

    private static void compile(String dir, Path output, String classpath) throws Exception {
        var cmd = new ArrayList<>(List.of("javac", "--release", "25", "-proc:none", "-encoding", "UTF-8",
                "-cp", classpath, "-d", output.toString()));
        try (Stream<Path> src = Files.walk(Path.of(dir))) {
            src.filter(p -> p.toString().endsWith(".java")).sorted().map(Path::toString).forEach(cmd::add);
        }
        execute(ROOT, cmd.toArray(String[]::new));
    }

    // Optional offline gameplay harness. The mods are loaded by Knot from the
    // temporary mods directory, never placed on the normal client classpath.
    private static void compat(Path temp, Path artifact, Path client, String libraries, Path printer) throws Exception {
        Path dir = Files.createDirectory(temp.resolve("compat"));
        Path mods = Files.createDirectory(dir.resolve("mods"));
        Path tests = Files.createDirectory(dir.resolve("tests"));
        Files.copy(artifact, mods.resolve(MOD));
        // Optional IPN layout test. Only copy the three integration dependencies.
        String ipn = System.getProperty("ipnMods");
        if (ipn != null) {
            try (var files = Files.list(Path.of(ipn))) {
                var jars = files.filter(p -> p.getFileName().toString()
                        .matches("(InventoryProfilesNext|libIPN|fabric-language-kotlin)-.*[.]jar")).toList();
                if (jars.size() != 3) throw new IOException("Expected IPN, libIPN and Fabric Language Kotlin");
                for (Path jar : jars) Files.copy(jar, mods.resolve(jar.getFileName()));
            }
        }
        String cp = client + libraries;
        String compileMods = SEP + artifact + SEP + printer;
        for (String line : Files.readAllLines(ROOT.resolve("src/compat/compat.lock"))) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] entry = line.split(" +", 3);
            Path jar = download(entry[2], entry[1]);
            if (entry[0].equals("lib")) cp += SEP + jar;
            else {
                Files.copy(jar, mods.resolve(jar.getFileName()));
                compileMods += SEP + jar;
            }
        }
        compile("src/compat/java", tests, cp + compileMods);
        for (boolean print : new boolean[] {false, true}) {
            if (print) Files.copy(printer, mods.resolve(printer.getFileName()));
            execute(dir, jdk("java"), "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
                    "-Xmx2500m", "-cp", tests + SEP + cp, "Launch", Boolean.toString(print));
        }
    }

    public static void main(String[] args) throws Exception {
        if (Runtime.version().feature() < 25) throw new IllegalStateException("Use JDK 25");
        Files.createDirectories(CACHE);
        Path client = null, bundle = null, printer = null;
        var deps = new ArrayList<Path>();
        for (String line : Files.readAllLines(ROOT.resolve("dependencies.lock"))) {
            if (line.isBlank() || line.startsWith("#")) continue;
            var entry = line.split(" +", 2);
            Path file = download(entry[1], entry[0]);
            switch (file.getFileName().toString()) {
                case "client.jar" -> client = file;
                case "server.jar" -> bundle = file;
                case "litematica-printer-26.3-3.2.3.jar" -> printer = file;
                default -> deps.add(file);
            }
        }
        Path temp = Files.createTempDirectory(BUILD, "compile-");
        Path libs = Files.createDirectory(temp.resolve("libs"));
        for (Path dep : deps) Files.copy(dep, libs.resolve(dep.getFileName()));
        Path server = temp.resolve("game.jar");
        try (var jar = new JarFile(Objects.requireNonNull(bundle).toFile())) {
            for (var entry : Collections.list(jar.entries())) {
                String n = entry.getName();
                if (!n.endsWith(".jar")) continue;
                Path dst;
                if (n.startsWith("META-INF/libraries/")) dst = libs.resolve(n.substring(n.lastIndexOf('/') + 1));
                else if (n.startsWith("META-INF/versions/")) dst = server;
                else continue;
                try (var in = jar.getInputStream(entry)) { Files.copy(in, dst); }
            }
        }
        String libraryPath;
        try (Stream<Path> all = Files.list(libs)) {
            libraryPath = SEP + String.join(SEP, all.sorted().map(Path::toString).toList());
        }
        Path classes = Files.createDirectory(temp.resolve("classes"));
        // Compile-only. Neither Printer nor MixinExtras is shipped in the artifact.
        Path extras = temp.resolve("extras.jar");
        try (var loader = new JarFile(libs.resolve("fabric-loader-0.20.1.jar").toFile());
             var in = loader.getInputStream(loader.getJarEntry("META-INF/jars/mixinextras-fabric-0.5.5.jar"))) {
            Files.copy(in, extras);
        }
        compile("src/main/java", classes, Objects.requireNonNull(client) + libraryPath + SEP + extras + SEP + printer);
        Path artifact = BUILD.resolve(MOD);
        execute(ROOT, "jar", "--create", "--date=2026-12-17T00:00:00Z", "--file", artifact.toString(),
                "-C", classes.toString(), ".", "-C", "src/main/resources", ".", "LICENSE");
        System.out.println("Built " + artifact + " SHA256 " + hash(artifact));
        if (Arrays.asList(args).contains("test")) {
            Path tests = Files.createDirectory(temp.resolve("tests"));
            compile("src/test/java", tests, classes + SEP + client + libraryPath);
            Files.copy(artifact, Files.createDirectory(temp.resolve("mods")).resolve(MOD));
            execute(temp, jdk("java"), "-Xmx2G", "-cp", tests + SEP + server + libraryPath, "runner.Launch");
            execute(temp, jdk("java"), "-Xmx2G", "-cp", tests + SEP + client + libraryPath, "runner.Launch", "client");
        }
        if (Arrays.asList(args).contains("compat")) compat(temp, artifact, client, libraryPath, printer);
        // This temporary directory is isolated to this build, including the test world.
        try (var files = Files.walk(temp)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }
}
