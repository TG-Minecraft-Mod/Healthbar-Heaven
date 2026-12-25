import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.stream.*;
import java.util.zip.*;
import javax.tools.*;
import net.fabricmc.mappingio.MappingReader;
import net.fabricmc.mappingio.format.MappingFormat;
import net.fabricmc.mappingio.tree.*;
import net.fabricmc.tinyremapper.*;
import net.fabricmc.tinyremapper.extension.mixin.MixinExtension;

/**
 * Builds every jar. The game folder holds one source with "//#if MC>=1.20" marks. It is compiled once per part of
 * the version range, against that Minecraft version, and all parts go into one jar per loader.
 * Arguments: project folder, cache folder, then jar names to build (none means all).
 */
public class Build {
    record Part(String name, String min, String compile) {
    }

    static final List<Part> PARTS = List.of(
        new Part("v1144", "1.14", "1.14.4"),
        new Part("v1152", "1.15", "1.15.2"),
        new Part("v1165", "1.16", "1.16.5"),
        new Part("v1182", "1.17", "1.18.2"),
        new Part("v1192", "1.19", "1.19.2"),
        new Part("v1194", "1.19.3", "1.19.4"),
        new Part("v1201", "1.20", "1.20.1"),
        new Part("v1206", "1.20.2", "1.20.6"),
        new Part("v1211", "1.21", "1.21.1"),
        new Part("v1215", "1.21.2", "1.21.5"),
        new Part("v1218", "1.21.6", "1.21.8"),
        new Part("v12110", "1.21.9", "1.21.10"),
        new Part("v12111", "1.21.11", "1.21.11"),
        new Part("v2612", "26.1", "26.1.2"),
        new Part("v262", "26.2", "26.2"),
        new Part("v263", "26.3", "26.3"),
        new Part("v2641", "26.4", "26.4.1"));

    static final String VERSION = "0.1.1";
    static final String BASE = "dev/guardians/healthbarheaven/";
    static final String[] LIBS = {
        "https://maven.fabricmc.net/|net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7",
        "https://maven.fabricmc.net/|net.fabricmc:fabric-loader:0.18.4",
        "https://repo1.maven.org/maven2/|org.joml:joml:1.10.8",
        "https://repo1.maven.org/maven2/|org.lwjgl:lwjgl:3.3.3",
        "https://repo1.maven.org/maven2/|org.lwjgl:lwjgl-opengl:3.3.3",
        "https://repo1.maven.org/maven2/|org.jspecify:jspecify:1.0.0",
        "https://repo1.maven.org/maven2/|it.unimi.dsi:fastutil:8.5.12",
        "https://repo1.maven.org/maven2/|com.google.guava:guava:33.3.1-jre",
        "https://repo1.maven.org/maven2/|org.slf4j:slf4j-api:2.0.16",
        "https://libraries.minecraft.net/|com.mojang:brigadier:1.3.10",
        "https://libraries.minecraft.net/|com.mojang:datafixerupper:8.0.16",
        "https://libraries.minecraft.net/|com.mojang:authlib:6.0.58",
    };

    static Path project, cache, work;
    static List<Path> libs = new ArrayList<>();
    static final Map<String, Map<String, byte[]>> named = new ConcurrentHashMap<>();
    static Map<String, byte[]> core;
    static volatile String manifest;

    public static void main(String[] a) throws Exception {
        project = Path.of(a[0]).toAbsolutePath();
        cache = Path.of(a[1]).toAbsolutePath();
        work = cache.resolve("build");
        Set<String> want = new TreeSet<>(Arrays.asList(a).subList(2, a.length));
        for (String l : LIBS) {
            String[] s = l.split("\\|"), g = s[1].split(":");
            libs.add(file("libs/" + g[1] + "-" + g[2] + ".jar", s[0] + g[0].replace('.', '/') + "/" + g[1] + "/" + g[2] + "/" + g[1] + "-" + g[2] + ".jar"));
        }
        try (Stream<Path> s = Files.list(cache.resolve("libs"))) {
            s.filter(p -> p.getFileName().toString().startsWith("asm")).forEach(libs::add);
        }
        core = compile("core", sources(project.resolve("core/java"), null, null), libs, true);

        Map<String, Callable<Void>> jars = new LinkedHashMap<>();
        jars.put("fabric-new", () -> fabric("mc26.1-26.4.1", parts("26.1", "27"), true));
        jars.put("fabric-old", () -> fabric("mc1.14-1.21.11", parts("1.14", "26.1"), false));
        jars.put("neoforge", () -> neoforge(parts("1.20.2", "27")));
        jars.put("forge-new", () -> forge("mc1.20.6-26.4.1", parts("1.20.2", "27"), "[1.20.6,26.5)", 50, null));
        jars.put("forge-mid", () -> forge("mc1.17.1-1.20.4", parts("1.17", "1.21"), "[1.17.1,1.20.5)", 37, "mojang"));
        jars.put("forge-1.16.5", () -> forge("mc1.16.5", parts("1.16", "1.17"), "[1.16.5]", 36, "mcp"));
        jars.put("forge-1.12.2", Build::forge1122);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        Map<String, Future<Void>> running = new LinkedHashMap<>();
        for (Map.Entry<String, Callable<Void>> e : jars.entrySet()) {
            if (want.isEmpty() || want.contains(e.getKey())) running.put(e.getKey(), pool.submit(e.getValue()));
        }
        pool.shutdown();
        boolean ok = true;
        for (Map.Entry<String, Future<Void>> e : running.entrySet()) {
            try {
                e.getValue().get();
            } catch (ExecutionException x) {
                ok = false;
                System.out.println("FAILED " + e.getKey() + ": " + x.getCause());
                if (!(x.getCause() instanceof IllegalStateException)) x.getCause().printStackTrace(System.out);
            }
        }
        System.exit(ok ? 0 : 1);
    }

    // ---------------------------------------------------------------- versions

    static int compare(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    /** Parts that begin at or after {@code from} and before {@code to}. */
    static List<Part> parts(String from, String to) {
        return PARTS.stream().filter(p -> compare(p.min, from) >= 0 && compare(p.min, to) < 0).toList();
    }

    // ---------------------------------------------------------------- source marks

    static final Pattern TEST = Pattern.compile("MC\\s*(>=|<=|<|>|==)\\s*([\\d.]+)");

    static boolean holds(String condition, String mc) {
        for (String part : condition.split("&&")) {
            Matcher m = TEST.matcher(part.trim());
            if (!m.matches()) throw new IllegalArgumentException(condition);
            int c = compare(mc, m.group(2));
            boolean ok = switch (m.group(1)) {
                case ">=" -> c >= 0;
                case "<=" -> c <= 0;
                case "<" -> c < 0;
                case ">" -> c > 0;
                default -> c == 0;
            };
            if (!ok) return false;
        }
        return true;
    }

    /** Lines that do not belong to this version become empty, so error messages keep their line numbers. */
    static String select(String text, String mc, String name) {
        Deque<Boolean> open = new ArrayDeque<>();
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            String t = line.trim();
            if (t.startsWith("//#if ")) {
                open.push(holds(t.substring(6), mc));
                line = "";
            } else if (t.equals("//#endif")) {
                open.pop();
                line = "";
            } else if (open.contains(false)) {
                line = "";
            }
            out.append(line).append('\n');
        }
        if (!open.isEmpty()) throw new IllegalStateException("Missing //#endif in " + name);
        return out.toString();
    }

    static Map<String, String> sources(Path dir, String mc, String part) throws IOException {
        Map<String, String> list = new TreeMap<>();
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                String name = dir.relativize(p).toString().replace('\\', '/');
                String text = Files.readString(p);
                if (mc != null) text = select(text, mc, name);
                if (part != null) {
                    text = text.replace("healthbarheaven.mc", "healthbarheaven." + part).replace("mixin.mc", "mixin." + part);
                    name = name.replace("/mc/", "/" + part + "/");
                }
                if (!text.isBlank()) list.put(name, text);
            }
        }
        return list;
    }

    // ---------------------------------------------------------------- compiling

    static Map<String, byte[]> compile(String label, Map<String, String> src, List<Path> classpath, boolean java8) throws IOException {
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        Map<String, ByteArrayOutputStream> out = new TreeMap<>();
        DiagnosticCollector<JavaFileObject> messages = new DiagnosticCollector<>();
        StandardJavaFileManager std = javac.getStandardFileManager(messages, null, StandardCharsets.UTF_8);
        JavaFileManager files = new ForwardingJavaFileManager<JavaFileManager>(std) {
            @Override
            public JavaFileObject getJavaFileForOutput(Location l, String name, JavaFileObject.Kind kind, FileObject near) {
                return new SimpleJavaFileObject(URI.create("mem:///" + name.replace('.', '/') + ".class"), kind) {
                    @Override
                    public OutputStream openOutputStream() {
                        ByteArrayOutputStream b = new ByteArrayOutputStream();
                        out.put(name.replace('.', '/') + ".class", b);
                        return b;
                    }
                };
            }
        };
        List<JavaFileObject> units = new ArrayList<>();
        src.forEach((name, text) -> units.add(new SimpleJavaFileObject(URI.create("mem:///" + name), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignore) {
                return text;
            }
        }));
        List<String> options = new ArrayList<>(java8 ? List.of("--release", "8") : List.of("-source", "8", "-target", "8"));
        options.addAll(List.of("-proc:none", "-nowarn", "-Xlint:none", "-g:source,lines", "-cp",
            classpath.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator))));
        boolean ok = javac.getTask(null, files, messages, options, null, units).call();
        if (!ok) {
            StringBuilder s = new StringBuilder("compile " + label);
            for (Diagnostic<?> d : messages.getDiagnostics()) {
                if (d.getKind() == Diagnostic.Kind.ERROR) {
                    s.append("\n  ").append(d.getSource() == null ? "" : ((FileObject) d.getSource()).getName()).append(':')
                        .append(d.getLineNumber()).append(' ').append(d.getMessage(Locale.ROOT).replace("\n", " "));
                }
            }
            throw new IllegalStateException(s.toString());
        }
        Map<String, byte[]> done = new TreeMap<>();
        out.forEach((k, v) -> done.put(k, v.toByteArray()));
        return done;
    }

    static Path folder(String name, Map<String, byte[]> files) throws IOException {
        Path jar = work.resolve(name + ".jar");
        Files.createDirectories(work);
        write(jar, files);
        return jar;
    }

    /** One part, compiled against Minecraft's own names. */
    static Map<String, byte[]> part(Part p) throws Exception {
        Map<String, byte[]> done;
        synchronized (p.name.intern()) {
            done = named.get(p.name);
            if (done == null) {
                List<Path> cp = new ArrayList<>(libs);
                cp.add(folder("core-" + p.name, core));
                cp.add(minecraft(p.compile));
                done = compile(p.name, sources(project.resolve("game/java"), p.compile, p.name), cp, compare(p.compile, "1.17") < 0);
                named.put(p.name, done);
                System.out.println("compiled " + p.name);
            }
        }
        return done;
    }

    static Map<String, byte[]> loader(String name, String mc, Map<String, byte[]>... more) throws Exception {
        List<Path> cp = new ArrayList<>(libs);
        cp.add(folder("core-" + name, core));
        cp.add(folder("stubs-" + name, compile("stubs", sources(project.resolve("stubs/java"), null, null), List.of(minecraft(mc)), false)));
        cp.add(minecraft(mc));
        Map<String, String> src = sources(project.resolve(name + "/java"), null, null);
        if (name.contains("forge")) src.putAll(sources(project.resolve("forge-common/java"), null, null));
        return compile(name, src, cp, true);
    }

    // ---------------------------------------------------------------- jars

    static Map<String, byte[]> base(List<Part> parts) throws IOException {
        Map<String, byte[]> jar = new TreeMap<>(core);
        StringBuilder s = new StringBuilder();
        for (Part p : parts) s.append(p.name).append('=').append(p.min).append('\n');
        jar.put("healthbar_heaven.parts", bytes(s.toString()));
        jar.put("healthbar_heaven.mixins.json", bytes("""
            {
              "required": true,
              "minVersion": "0.8",
              "package": "dev.guardians.healthbarheaven.mixin",
              "plugin": "dev.guardians.healthbarheaven.core.MixinPlugin",
              "compatibilityLevel": "JAVA_8",
              "client": [],
              "injectors": { "defaultRequire": 1 }
            }
            """));
        jar.put("LICENSE_healthbar_heaven.txt", Files.readAllBytes(project.resolve("LICENSE")));
        jar.put("assets/healthbar_heaven/icon.png", Files.readAllBytes(project.resolve("resources/icon.png")));
        return jar;
    }

    static void add(Map<String, byte[]> jar, Map<String, byte[]> classes, boolean loaderHud) {
        classes.forEach((k, v) -> {
            if (loaderHud || !k.endsWith("/LoaderHudMixin.class")) jar.put(k, v);
        });
    }

    static Void fabric(String range, List<Part> parts, boolean modern) throws Exception {
        Map<String, byte[]> jar = base(parts);
        each(parts, p -> {
            Map<String, byte[]> c = part(p);
            if (!modern) c = remap(c, p.compile, "intermediary", List.of());
            synchronized (jar) {
                add(jar, c, false);
            }
        });
        String folder = modern ? "fabric" : "fabric-old";
        Map<String, byte[]> entry = loader(folder, modern ? "26.1.2" : "1.21.1");
        add(jar, modern ? entry : remap(entry, "1.21.1", "intermediary", List.of(work.resolve("stubs-" + folder + ".jar"))), false);
        resources(jar, folder, Map.of("VERSION", VERSION));
        finish("healthbar_heaven-fabric-quilt-" + VERSION + "-" + range + ".jar", jar, Map.of());
        return null;
    }

    static Void neoforge(List<Part> parts) throws Exception {
        Map<String, byte[]> jar = base(parts);
        each(parts, p -> {
            Map<String, byte[]> c = part(p);
            synchronized (jar) {
                add(jar, c, true);
            }
        });
        add(jar, loader("neoforge", "1.21.1"), true);
        resources(jar, "neoforge", Map.of("VERSION", VERSION));
        finish("healthbar_heaven-neoforge-" + VERSION + "-mc1.20.2-26.4.1.jar", jar, Map.of("MixinConfigs", "healthbar_heaven.mixins.json"));
        return null;
    }

    static Void forge(String range, List<Part> parts, String versions, int loaderVersion, String srg) throws Exception {
        Map<String, byte[]> jar = base(parts);
        each(parts, p -> {
            Map<String, byte[]> c = part(p);
            if (srg != null) c = remap(c, p.compile, srg, List.of());
            synchronized (jar) {
                add(jar, c, true);
            }
        });
        add(jar, loader("forge", "1.21.1"), true);
        resources(jar, "forge", Map.of("VERSION", VERSION, "MINECRAFT", versions, "LOADER", "[" + loaderVersion + ",)"));
        finish("healthbar_heaven-forge-" + VERSION + "-" + range + ".jar", jar, Map.of("MixinConfigs", "healthbar_heaven.mixins.json"));
        return null;
    }

    /** Forge 1.12.2 is so different that it has its own small source, written with the MCP names of that time. */
    static Void forge1122() throws Exception {
        String mc = "1.12.2", fg = "1.12.2-14.23.5.2864";
        MemoryMappingTree srg = Names.mcp(mc);
        Map<String, String> readable = Names.readable(file("maps/mcp_stable-39-1.12.zip",
            "https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_stable/39-1.12/mcp_stable-39-1.12.zip"));
        Path game = cache.resolve("named/1.12.2-mcp.jar");
        remapJar(client(mc), game, Names.old(srg, readable, false), List.of());
        Path forge = cache.resolve("named/1.12.2-forge.jar");
        remapJar(file("libs112/forge.jar", "https://maven.minecraftforge.net/net/minecraftforge/forge/" + fg + "/forge-" + fg + "-universal.jar"),
            forge, Names.old(srg, readable, false), List.of(client(mc)));
        List<Path> cp = new ArrayList<>(List.of(folder("core-1.12.2", core), game, forge,
            file("libs112/lwjgl.jar", "https://repo1.maven.org/maven2/org/lwjgl/lwjgl/lwjgl/2.9.3/lwjgl-2.9.3.jar"),
            file("libs112/guava.jar", "https://repo1.maven.org/maven2/com/google/guava/guava/21.0/guava-21.0.jar"),
            file("libs112/authlib.jar", "https://libraries.minecraft.net/com/mojang/authlib/1.5.25/authlib-1.5.25.jar"),
            file("libs112/jsr305.jar", "https://repo1.maven.org/maven2/com/google/code/findbugs/jsr305/3.0.1/jsr305-3.0.1.jar")));
        Map<String, String> src = sources(project.resolve("forge-1.12.2/java"), null, null);
        src.replaceAll((k, v) -> v.replace("@VERSION@", VERSION));
        Path in = folder("in-1.12.2", compile("forge-1.12.2", src, cp, true)), out = work.resolve("out-1.12.2.jar");
        Files.deleteIfExists(out);
        remapJar(in, out, Names.old(srg, readable, true), cp);
        Map<String, byte[]> jar = new TreeMap<>(core);
        jar.keySet().removeIf(k -> k.contains("MixinPlugin"));
        try (ZipFile z = new ZipFile(out.toFile())) {
            for (ZipEntry e : Collections.list(z.entries())) if (e.getName().endsWith(".class")) jar.put(e.getName(), z.getInputStream(e).readAllBytes());
        }
        jar.put("healthbar_heaven.parts", bytes("v1122=1.12\n"));
        jar.put("LICENSE_healthbar_heaven.txt", Files.readAllBytes(project.resolve("LICENSE")));
        jar.put("assets/healthbar_heaven/icon.png", Files.readAllBytes(project.resolve("resources/icon.png")));
        resources(jar, "forge-1.12.2", Map.of("VERSION", VERSION));
        finish("healthbar_heaven-forge-" + VERSION + "-mc1.12.2.jar", jar, Map.of());
        return null;
    }

    static void remapJar(Path in, Path out, IMappingProvider names, List<Path> classpath) throws Exception {
        if (Files.exists(out)) return;
        Files.createDirectories(out.getParent());
        TinyRemapper r = TinyRemapper.newRemapper().withMappings(names).ignoreConflicts(true).ignoreFieldDesc(true).build();
        Path tmp = out.resolveSibling("tmp-" + out.getFileName());
        Files.deleteIfExists(tmp);
        try (OutputConsumerPath o = new OutputConsumerPath.Builder(tmp).build()) {
            for (Path p : classpath) r.readClassPath(p);
            r.readInputs(in);
            r.apply(o);
        } finally {
            r.finish();
        }
        Files.move(tmp, out);
    }

    static void resources(Map<String, byte[]> jar, String loader, Map<String, String> values) throws IOException {
        Path dir = project.resolve(loader + "/resources");
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                String text = Files.readString(p);
                for (Map.Entry<String, String> e : values.entrySet()) text = text.replace("${" + e.getKey() + "}", e.getValue());
                jar.put(dir.relativize(p).toString().replace('\\', '/'), bytes(text));
            }
        }
    }

    static void finish(String name, Map<String, byte[]> jar, Map<String, String> manifest) throws IOException {
        StringBuilder m = new StringBuilder("Manifest-Version: 1.0\r\nImplementation-Title: Healthbar Heaven\r\nImplementation-Version: " + VERSION + "\r\n");
        manifest.forEach((k, v) -> m.append(k).append(": ").append(v).append("\r\n"));
        Map<String, byte[]> all = new LinkedHashMap<>();
        all.put("META-INF/MANIFEST.MF", bytes(m + "\r\n"));
        all.putAll(jar);
        Path out = project.resolve("jars/" + name);
        Files.createDirectories(out.getParent());
        write(out, all);
        System.out.println("built " + name + " (" + Files.size(out) / 1024 + " KB)");
    }

    static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** Fixed times, so the same source always gives the same jar. */
    static void write(Path jar, Map<String, byte[]> files) throws IOException {
        Path tmp = jar.resolveSibling(jar.getFileName() + ".part");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(tmp))) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                ZipEntry n = new ZipEntry(e.getKey());
                n.setTimeLocal(java.time.LocalDateTime.of(2026, 12, 24, 0, 0));
                z.putNextEntry(n);
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        Files.move(tmp, jar, StandardCopyOption.REPLACE_EXISTING);
    }

    interface Work<T> {
        void run(T t) throws Exception;
    }

    static <T> void each(List<T> list, Work<T> job) throws Exception {
        List<Callable<Void>> jobs = new ArrayList<>();
        for (T t : list) jobs.add(() -> {
            job.run(t);
            return null;
        });
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            StringBuilder errors = new StringBuilder();
            for (Future<Void> f : pool.invokeAll(jobs)) {
                try {
                    f.get();
                } catch (ExecutionException e) {
                    if (!(e.getCause() instanceof IllegalStateException)) e.getCause().printStackTrace(System.out);
                    errors.append(e.getCause()).append('\n');
                }
            }
            if (errors.length() > 0) throw new IllegalStateException(errors.toString());
        }
    }

    // ---------------------------------------------------------------- names

    static final Map<String, IMappingProvider> MAPS = new ConcurrentHashMap<>();

    /** Changes Minecraft's own names to the ones a loader uses in the running game, also inside the mixin notes. */
    static Map<String, byte[]> remap(Map<String, byte[]> classes, String mc, String to, List<Path> classpath) throws Exception {
        IMappingProvider names = Names.get(mc, to);
        Path in = work.resolve("in-" + mc + "-" + to + "-" + classes.hashCode() + ".jar");
        write(in, classes);
        TinyRemapper r = TinyRemapper.newRemapper(new net.fabricmc.tinyremapper.api.TrLogger() {
            @Override
            public void log(Level level, String message) {
                if (level.ordinal() >= Level.WARN.ordinal()) System.out.println("  [" + mc + " " + to + "] " + message);
            }
        }).withMappings(names).extension(new MixinExtension()).build();
        Map<String, byte[]> out = new ConcurrentHashMap<>();
        try {
            r.readClassPath(minecraft(mc));
            r.readClassPath(work.resolve("core-" + PARTS.stream().filter(p -> p.compile.equals(mc)).findFirst().get().name + ".jar"));
            for (Path p : classpath) r.readClassPath(p);
            for (Path p : libs) r.readClassPath(p);
            r.readInputs(in);
            r.apply((name, b) -> out.put(name + ".class", b));
        } finally {
            r.finish();
            Files.deleteIfExists(in);
        }
        return new TreeMap<>(out);
    }

    // ---------------------------------------------------------------- downloads

    static byte[] get(String url) throws Exception {
        for (int i = 0; ; i++) {
            try (InputStream in = URI.create(url).toURL().openStream()) {
                return in.readAllBytes();
            } catch (IOException e) {
                if (i == 3) throw e;
                Thread.sleep(1500);
            }
        }
    }

    static Path file(String name, String url) throws Exception {
        Path p = cache.resolve(name);
        synchronized (name.intern()) {
            if (!Files.exists(p)) {
                Files.createDirectories(p.getParent());
                Path t = p.resolveSibling(p.getFileName() + ".part");
                Files.write(t, get(url));
                Files.move(t, p);
            }
        }
        return p;
    }

    static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    static String version(String v) throws Exception {
        Path p = cache.resolve("json/" + v + ".json");
        if (!Files.exists(p)) {
            if (manifest == null) manifest = new String(get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"));
            file("json/" + v + ".json", find(manifest, "\"id\": ?\"" + Pattern.quote(v) + "\"[^}]*?\"url\": ?\"([^\"]+)\""));
        }
        return Files.readString(p);
    }

    static Path client(String v) throws Exception {
        return file("obf/" + v + ".jar", find(version(v), "\"client\": ?\\{[^}]*?\"url\": ?\"([^\"]+)\""));
    }

    static MemoryMappingTree mojang(String v) throws Exception {
        Path pg = file("maps/" + v + "-moj.txt", find(version(v), "\"client_mappings\": ?\\{[^}]*?\"url\": ?\"([^\"]+)\""));
        MemoryMappingTree t = new MemoryMappingTree();
        MappingReader.read(pg, MappingFormat.PROGUARD_FILE, t);
        t.setSrcNamespace("named");
        t.setDstNamespaces(List.of("official"));
        return t;
    }

    /** The client jar with Mojang's names. From 26.1 on it already has them. */
    static Path minecraft(String v) throws Exception {
        if (compare(v, "26.1") >= 0) return client(v);
        Path out = cache.resolve("named/" + v + ".jar");
        synchronized (("named" + v).intern()) {
            if (Files.exists(out)) return out;
            Files.createDirectories(out.getParent());
            MemoryMappingTree t = mojang(v);
            TinyRemapper r = TinyRemapper.newRemapper().withMappings(Names.direct(t, "official", "named"))
                .ignoreConflicts(true).fixPackageAccess(true).build();
            Path tmp = out.resolveSibling("tmp-" + v + ".jar");
            Files.deleteIfExists(tmp);
            try (OutputConsumerPath o = new OutputConsumerPath.Builder(tmp).build()) {
                r.readInputs(client(v));
                r.apply(o);
            } finally {
                r.finish();
            }
            Files.move(tmp, out);
        }
        return out;
    }

    static final class Names {
        static IMappingProvider direct(MappingTree tree, String from, String to) {
            return acc -> {
                int f = tree.getNamespaceId(from), t = tree.getNamespaceId(to);
                for (MappingTree.ClassMapping c : tree.getClasses()) {
                    String cn = c.getName(f);
                    if (cn == null) continue;
                    if (c.getName(t) != null) acc.acceptClass(cn, c.getName(t));
                    for (MappingTree.MethodMapping m : c.getMethods()) {
                        if (m.getName(f) != null && m.getName(t) != null) acc.acceptMethod(new IMappingProvider.Member(cn, m.getName(f), m.getDesc(f)), m.getName(t));
                    }
                    for (MappingTree.FieldMapping m : c.getFields()) {
                        if (m.getName(f) != null && m.getName(t) != null) acc.acceptField(new IMappingProvider.Member(cn, m.getName(f), m.getDesc(f)), m.getName(t));
                    }
                }
            };
        }

        /** Obfuscated names to the ones in Forge's running game. */
        static MemoryMappingTree mcp(String mc) throws Exception {
            MemoryMappingTree t = new MemoryMappingTree();
            Path zip = file("maps/" + mc + "-mcp.zip", "https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/" + mc + "/mcp_config-" + mc + ".zip");
            try (ZipFile z = new ZipFile(zip.toFile()); Reader r = new InputStreamReader(z.getInputStream(z.getEntry("config/joined.tsrg")), StandardCharsets.UTF_8)) {
                String text = new BufferedReader(r).lines().collect(Collectors.joining("\n"));
                MappingReader.read(new StringReader(text), text.startsWith("tsrg2") ? MappingFormat.TSRG_2_FILE : MappingFormat.TSRG_FILE, t);
            }
            return t;
        }

        /** "func_123_a" and "field_123_b" to the readable names people wrote code with. */
        static Map<String, String> readable(Path zip) throws IOException {
            Map<String, String> names = new HashMap<>();
            try (ZipFile z = new ZipFile(zip.toFile())) {
                for (String f : List.of("fields.csv", "methods.csv")) {
                    new BufferedReader(new InputStreamReader(z.getInputStream(z.getEntry(f)), StandardCharsets.UTF_8)).lines().skip(1)
                        .map(l -> l.split(",")).forEach(p -> names.put(p[0], p[1]));
                }
            }
            return names;
        }

        /** Obfuscated to readable, or ({@code back}) readable to the names in the running game. */
        static IMappingProvider old(MappingTree srg, Map<String, String> readable, boolean back) {
            return acc -> {
                for (MappingTree.ClassMapping c : srg.getClasses()) {
                    String to = c.getDstName(0) == null ? c.getSrcName() : c.getDstName(0), owner = back ? to : c.getSrcName();
                    if (!back) acc.acceptClass(owner, to);
                    for (MappingTree.MethodMapping m : c.getMethods()) {
                        if (m.getDstName(0) == null) continue;
                        String name = readable.getOrDefault(m.getDstName(0), m.getDstName(0));
                        acc.acceptMethod(back ? new IMappingProvider.Member(owner, name, m.getDstDesc(0))
                            : new IMappingProvider.Member(owner, m.getSrcName(), m.getSrcDesc()), back ? m.getDstName(0) : name);
                    }
                    for (MappingTree.FieldMapping m : c.getFields()) {
                        if (m.getDstName(0) == null) continue;
                        String name = readable.getOrDefault(m.getDstName(0), m.getDstName(0));
                        acc.acceptField(new IMappingProvider.Member(owner, back ? name : m.getSrcName(), ""), back ? m.getDstName(0) : name);
                    }
                }
            };
        }

        /** Mojang's names to intermediary (Fabric), "mojang" (Forge 1.17-1.20.4) or "mcp" (Forge 1.16.5). */
        static IMappingProvider get(String mc, String to) throws Exception {
            MemoryMappingTree moj = mojang(mc);
            MemoryMappingTree found = new MemoryMappingTree();
            if (to.equals("intermediary")) {
                Path jar = file("maps/" + mc + "-int.jar", "https://maven.fabricmc.net/net/fabricmc/intermediary/" + mc + "/intermediary-" + mc + "-v2.jar");
                try (ZipFile z = new ZipFile(jar.toFile()); Reader r = new InputStreamReader(z.getInputStream(z.getEntry("mappings/mappings.tiny")), StandardCharsets.UTF_8)) {
                    MappingReader.read(r, MappingFormat.TINY_2_FILE, found);
                }
            } else {
                found = mcp(mc);

            }
            MemoryMappingTree other = found;
            boolean keepClasses = to.equals("mojang");
            return acc -> {
                int off = moj.getNamespaceId("official");
                for (MappingTree.ClassMapping c : moj.getClasses()) {
                    String name = c.getSrcName();
                    MappingTree.ClassMapping o = other.getClass(c.getName(off));
                    if (o == null) continue;
                    if (!keepClasses && o.getDstName(0) != null) acc.acceptClass(name, o.getDstName(0));
                    for (MappingTree.MethodMapping m : c.getMethods()) {
                        MappingTree.MethodMapping n = o.getMethod(m.getName(off), m.getDesc(off));
                        if (n != null && n.getDstName(0) != null) acc.acceptMethod(new IMappingProvider.Member(name, m.getSrcName(), m.getSrcDesc()), n.getDstName(0));
                    }
                    for (MappingTree.FieldMapping m : c.getFields()) {
                        MappingTree.FieldMapping n = o.getField(m.getName(off), null);
                        if (n != null && n.getDstName(0) != null) acc.acceptField(new IMappingProvider.Member(name, m.getSrcName(), m.getSrcDesc()), n.getDstName(0));
                    }
                }
            };
        }
    }
}