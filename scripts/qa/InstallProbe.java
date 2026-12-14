package qa;

import java.awt.Frame;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

/** Start the test from the host class loader before any assistant is installed. */
public final class InstallProbe {
    public static void premain(String checkerJar, Instrumentation instrumentation) {
        Thread worker = new Thread(() -> {
            Path out = Path.of(System.getProperty("qa.result"));
            try {
                for (int i = 0; i < 60 && Frame.getFrames().length == 0; i++) Thread.sleep(1000);
                Thread.sleep(8000);
                Class<?> lookup = null;
                for (Class<?> type : instrumentation.getAllLoadedClasses()) {
                    if (type.getName().equals("org.openide.util.Lookup")) {
                        lookup = type;
                        break;
                    }
                }
                if (lookup == null) throw new IllegalStateException("Gephi did not start");
                Object registry = lookup.getMethod("getDefault").invoke(null);
                ClassLoader host = (ClassLoader) lookup.getMethod("lookup", Class.class).invoke(registry, ClassLoader.class);
                try (var loader = new URLClassLoader(new URL[]{Path.of(checkerJar).toUri().toURL()}, host)) {
                    String result = (String) loader.loadClass("qa.InstallCheck").getMethod("run").invoke(null);
                    Files.writeString(out.resolve("pass"), result + "\n");
                }
            } catch (Throwable failure) {
                try {
                    var trace = new StringWriter();
                    failure.printStackTrace(new PrintWriter(trace));
                    Files.writeString(out.resolve("fail"), trace.toString());
                } catch (Exception ignored) {
                    // The launcher also detects a missing result.
                }
            }
        }, "installer-probe");
        worker.setDaemon(true);
        worker.start();
    }
}
