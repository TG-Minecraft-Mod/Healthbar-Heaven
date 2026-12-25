import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/**
 * Checks a finished jar against real Minecraft jars: every class, method and field that the matching part uses,
 * and every place its mixins change, must exist there.
 * Arguments: jar, then "version=minecraft.jar" for each version.
 */
public class LinkCheck {
    static final String MIXIN = "Lorg/spongepowered/asm/mixin/";

    static Map<String, ClassNode> read(Path jar, boolean code) throws IOException {
        Map<String, ClassNode> all = new HashMap<>();
        try (ZipFile z = new ZipFile(jar.toFile())) {
            for (ZipEntry e : Collections.list(z.entries())) {
                if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
                ClassNode n = new ClassNode();
                try (InputStream in = z.getInputStream(e)) {
                    new ClassReader(in.readAllBytes()).accept(n, code ? 0 : ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
                all.put(n.name, n);
            }
        }
        return all;
    }

    static boolean game(String c) {
        return c.startsWith("net/minecraft/") || c.startsWith("com/mojang/blaze3d/") || c.startsWith("com/mojang/math/");
    }

    static String has(Map<String, ClassNode> mc, String owner, String name, String desc, boolean method) {
        Deque<String> todo = new ArrayDeque<>(List.of(owner));
        while (!todo.isEmpty()) {
            String c = todo.poll();
            ClassNode n = mc.get(c);
            if (n == null) {
                if (c.equals(owner)) return "no class " + owner;
                if (c.equals("java/lang/Object")) {
                    for (var m : Object.class.getDeclaredMethods()) if (method && m.getName().equals(name)) return null;
                }
                // A library class above it could hold the member, but none of ours are of that kind.
                continue;
            }
            if (method) {
                for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return null;
            } else {
                for (FieldNode f : n.fields) if (f.name.equals(name) && f.desc.equals(desc)) return null;
            }
            if (n.superName != null) todo.add(n.superName);
            todo.addAll(n.interfaces);
        }
        return "no " + owner + "." + name + desc;
    }

    static void type(Map<String, ClassNode> mc, Set<String> bad, String at, Type t) {
        if (t.getSort() == Type.ARRAY) type(mc, bad, at, t.getElementType());
        else if (t.getSort() == Type.METHOD) {
            type(mc, bad, at, t.getReturnType());
            for (Type a : t.getArgumentTypes()) type(mc, bad, at, a);
        } else if (t.getSort() == Type.OBJECT && game(t.getInternalName()) && !mc.containsKey(t.getInternalName())) bad.add(at + ": no class " + t.getInternalName());
    }

    static Object value(AnnotationNode a, String key) {
        if (a.values != null) for (int i = 0; i < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        return null;
    }

    static List<AnnotationNode> notes(List<AnnotationNode> a, List<AnnotationNode> b) {
        List<AnnotationNode> l = new ArrayList<>();
        if (a != null) l.addAll(a);
        if (b != null) l.addAll(b);
        return l;
    }

    static int check(Map<String, ClassNode> mine, String part, Map<String, ClassNode> mc, Set<String> bad) {
        int uses = 0;
        for (ClassNode c : mine.values()) {
            boolean ours = c.name.contains("/" + part + "/") || c.name.contains("/fabric/");
            if (!ours) continue;
            String at = c.name.substring(c.name.lastIndexOf('/') + 1);
            List<ClassNode> targets = new ArrayList<>();
            for (AnnotationNode a : notes(c.visibleAnnotations, c.invisibleAnnotations)) {
                if (!a.desc.equals(MIXIN + "Mixin;")) continue;
                List<String> names = new ArrayList<>();
                if (value(a, "value") instanceof List<?> l) for (Object o : l) names.add(((Type) o).getInternalName());
                boolean optional = notes(c.visibleAnnotations, c.invisibleAnnotations).stream().anyMatch(n -> n.desc.equals(MIXIN + "Pseudo;"));
                for (String n : names) {
                    if (mc.containsKey(n)) targets.add(mc.get(n));
                    else if (!optional) bad.add(at + ": no mixin target " + n);
                }
            }
            if (c.superName != null && game(c.superName) && !mc.containsKey(c.superName)) bad.add(at + ": no class " + c.superName);
            for (FieldNode f : c.fields) {
                type(mc, bad, at, Type.getType(f.desc));
                for (AnnotationNode a : notes(f.visibleAnnotations, f.invisibleAnnotations)) {
                    if (!a.desc.equals(MIXIN + "Shadow;")) continue;
                    for (ClassNode t : targets) {
                        uses++;
                        if (t.fields.stream().noneMatch(x -> x.name.equals(f.name) && x.desc.equals(f.desc))) bad.add(at + ": no shadow " + t.name + "." + f.name + " " + f.desc);
                    }
                }
            }
            for (MethodNode m : c.methods) {
                type(mc, bad, at, Type.getMethodType(m.desc));
                for (AnnotationNode a : notes(m.visibleAnnotations, m.invisibleAnnotations)) {
                    if (a.desc.equals(MIXIN + "injection/Inject;")) {
                        for (Object o : (List<?>) value(a, "method")) {
                            String s = o.toString();
                            if (s.startsWith("L")) s = s.substring(s.indexOf(';') + 1);
                            int p = s.indexOf('(');
                            String name = p < 0 ? s : s.substring(0, p), desc = p < 0 ? null : s.substring(p);
                            String handler = m.desc.substring(0, m.desc.indexOf("Lorg/spongepowered"));
                            for (ClassNode t : targets) {
                                uses++;
                                List<MethodNode> hit = t.methods.stream().filter(x -> x.name.equals(name) && (desc == null || x.desc.equals(desc))).toList();
                                if (hit.size() != 1) bad.add(at + ": " + hit.size() + " methods " + t.name + "." + s);
                                else if (!hit.get(0).desc.startsWith(handler) && !handler.equals("(")) bad.add(at + ": other arguments in " + t.name + "." + name + hit.get(0).desc);
                            }
                        }
                    }
                    if (a.desc.equals(MIXIN + "gen/Invoker;")) for (ClassNode t : targets) {
                        uses++;
                        String name = String.valueOf(value(a, "value"));
                        if (t.methods.stream().noneMatch(x -> x.name.equals(name) && x.desc.equals(m.desc))) bad.add(at + ": no invoker target " + t.name + "." + name + m.desc);
                    }
                    if (a.desc.equals(MIXIN + "gen/Accessor;")) for (ClassNode t : targets) {
                        uses++;
                        String name = String.valueOf(value(a, "value"));
                        if (t.fields.stream().noneMatch(x -> x.name.equals(name) && x.desc.equals(Type.getReturnType(m.desc).getDescriptor()))) bad.add(at + ": no accessor target " + t.name + "." + name);
                    }
                }
                for (AbstractInsnNode i : m.instructions) {
                    String e = null;
                    if (i instanceof MethodInsnNode x && (game(x.owner))) {
                        uses++;
                        e = has(mc, x.owner, x.name, x.desc, true);
                    } else if (i instanceof MethodInsnNode x && x.owner.startsWith("dev/guardians/") && mine.get(x.owner) != null
                        && has(mine, x.owner, x.name, x.desc, true) != null) {
                        // Inherited from a Minecraft class, for example Screen.
                        uses++;
                        e = inherited(mine, mc, x.owner, x.name, x.desc, true);
                    } else if (i instanceof FieldInsnNode x && game(x.owner)) {
                        uses++;
                        e = has(mc, x.owner, x.name, x.desc, false);
                    } else if (i instanceof FieldInsnNode x && x.owner.startsWith("dev/guardians/") && has(mine, x.owner, x.name, x.desc, false) != null) {
                        uses++;
                        e = inherited(mine, mc, x.owner, x.name, x.desc, false);
                    } else if (i instanceof TypeInsnNode x) {
                        type(mc, bad, at, Type.getObjectType(x.desc));
                    }
                    if (e != null) bad.add(at + "." + m.name + ": " + e);
                }
            }
            // Methods that replace one of Minecraft's: the shared menu needs all of these to be called.
            if (at.equals("MenuScreen")) uses += overrides(c, mc, bad);
        }
        return uses;
    }

    static String inherited(Map<String, ClassNode> mine, Map<String, ClassNode> mc, String owner, String name, String desc, boolean method) {
        ClassNode n = mine.get(owner);
        while (n != null && mine.containsKey(n.superName)) n = mine.get(n.superName);
        return n == null || !game(n.superName) ? null : has(mc, n.superName, name, desc, method);
    }

    /** Every public method of the screen that is not from our own interface must replace one in Minecraft. */
    static int overrides(ClassNode c, Map<String, ClassNode> mc, Set<String> bad) {
        int n = 0;
        for (MethodNode m : c.methods) {
            if ((m.access & Opcodes.ACC_PUBLIC) == 0 || m.name.startsWith("<") || m.name.equals("close") || m.name.equals("clickSound")) continue;
            n++;
            String e = has(mc, c.superName, m.name, m.desc, true);
            if (e != null) bad.add("MenuScreen does not replace anything: " + e);
        }
        return n;
    }

    public static void main(String[] a) throws Exception {
        Path jar = Path.of(a[0]);
        Map<String, ClassNode> mine = read(jar, true);
        List<String[]> parts = new ArrayList<>();
        try (ZipFile z = new ZipFile(jar.toFile())) {
            for (String l : new String(z.getInputStream(z.getEntry("healthbar_heaven.parts")).readAllBytes()).split("\n")) if (!l.isBlank()) parts.add(l.split("="));
        }
        boolean ok = true;
        for (int i = 1; i < a.length; i++) {
            String[] v = a[i].split("=", 2);
            String part = parts.get(0)[0];
            for (String[] p : parts) if (Build.compare(v[0], p[1]) >= 0) part = p[0];
            Set<String> bad = new TreeSet<>();
            int uses = check(mine, part, read(Path.of(v[1]), false), bad);
            System.out.println((bad.isEmpty() ? "ok   " : "BAD  ") + v[0] + " " + part + " (" + uses + " links)");
            for (String b : bad) System.out.println("       " + b);
            ok &= bad.isEmpty();
        }
        System.exit(ok ? 0 : 1);
    }
}