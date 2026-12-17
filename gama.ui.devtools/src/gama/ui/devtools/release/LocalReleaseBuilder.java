package gama.ui.devtools.release;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.ui.statushandlers.StatusManager;

import gama.ui.devtools.GamaDevToolsActivator;
import gama.ui.devtools.install.DevelopmentEnvironment;
import gama.ui.devtools.install.DevelopmentEnvironment.Level;

/** Builds only a private snapshot, publishing a complete runnable folder without overwriting existing releases. */
public final class LocalReleaseBuilder {

	private static final Set<String> GENERATED = Set.of(".git", ".metadata", "target", "bin");
	private static final Set<String> OS_METADATA_FILES = Set.of(".ds_store", "thumbs.db", "desktop.ini");
	private static final Set<String> OS_METADATA_DIRECTORIES = Set.of(".spotlight-v100", ".trashes", ".fseventsd");

	private LocalReleaseBuilder() {}

	public static Path build(LocalReleasePlan plan, Path state, Path log, BooleanSupplier canceled,
			Consumer<String> progress, Consumer<String> output) throws Exception {
		plan.validate();
		var eclipse = DevelopmentEnvironment.branchReleaseCheck(plan.source().resolve("gama.parent/pom.xml"));
		if (eclipse.isPresent()) {
			var check = eclipse.get();
			if (check.level() == Level.ERROR) throw new IOException(check.detail());
			progress.accept("Warning: " + check.detail() + " Maven will use the branch's Eclipse repository.");
		}
		Files.createDirectories(state);
		Path work = Files.createTempDirectory(state, "release-build-");
		Throwable failure = null;
		try {
			Path maven = ManagedMaven.prepare(state.resolve("maven"), canceled, progress);
			Path snapshot = work.resolve("source");
			progress.accept("Copying GAMA sources (excluding Git data and build outputs)");
			copyTree(plan.source(), snapshot, true, canceled);
			checkCanceled(canceled);
			plan.stageExternalModules(snapshot, canceled);
			boolean reuseProcessor = ProcessorReuse.prepare(plan.source(), snapshot, canceled);
			plan.configureSnapshot(snapshot);
			progress.accept("Applying local release feature and plugin configuration");
			ReleaseContents.apply(snapshot, plan.contents());
			if (reuseProcessor) {
				progress.accept("Reusing verified Eclipse annotation processor classes");
				plan.reuseProcessor(snapshot);
			}
			List<List<String>> commands = plan.commands(maven, snapshot);
			if (reuseProcessor) {
				commands = commands.stream().map(command -> command.stream()
						.filter(argument -> !argument.equals("clean")).toList()).toList();
			}
			for (int i = 0; i < commands.size(); i++) {
				progress.accept("Building " + List.of("gama.annotations", "gama.processor", "gama.parent").get(i)
						+ " for " + plan.target().id());
				run(commands.get(i), snapshot.resolve(List.of("gama.annotations", "gama.processor", "gama.parent").get(i)),
						plan.jdk(), log, canceled, output);
			}
			checkCanceled(canceled);
			progress.accept("Saving release and embedding JDK 25");
			return publish(plan, snapshot, log, canceled);
		} catch (Exception | Error e) {
			failure = e;
			throw e;
		} finally {
			cleanup(work, failure, output);
		}
	}

	static void run(List<String> command, Path directory, Path jdk, Path log, BooleanSupplier canceled,
			Consumer<String> output) throws Exception {
		checkCanceled(canceled);
		ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true);
		builder.environment().put("JAVA_HOME", jdk.toString());
		// Avoid inheriting launcher options that can silently change Maven's JDK or build arguments.
		for (String key : List.of("MAVEN_OPTS", "MAVEN_ARGS", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")) {
			builder.environment().remove(key);
		}
		Process process = builder.start();
		AtomicReference<IOException> readFailure = new AtomicReference<>();
		Thread reader = Thread.ofVirtual().start(() -> {
			try (var input = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
					var writer = Files.newBufferedWriter(log, StandardCharsets.UTF_8,
							java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)) {
				for (String line; (line = input.readLine()) != null;) {
					writer.write(line);
					writer.newLine();
					writer.flush();
					output.accept(line + "\n");
				}
			} catch (IOException e) {
				readFailure.set(e);
				process.destroy();
			}
		});
		try {
			while (!process.waitFor(200, TimeUnit.MILLISECONDS)) {
				checkCanceled(canceled);
			}
			reader.join();
			checkCanceled(canceled);
			if (readFailure.get() != null) throw new IOException("Cannot read the Maven build output.", readFailure.get());
			if (process.exitValue() != 0) throw new IOException("Maven failed in " + directory.getFileName()
					+ " (exit " + process.exitValue() + "). See the GAMA Local Release console or " + log);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new CancellationException("Local release build interrupted.");
		} finally {
			boolean interrupted = Thread.interrupted();
			if (process.isAlive()) {
				var descendants = process.descendants().toList();
				descendants.reversed().forEach(ProcessHandle::destroyForcibly);
				process.destroyForcibly();
				process.onExit().join();
			}
			try {
				reader.join();
			} finally {
				if (interrupted) Thread.currentThread().interrupt();
			}
		}
	}

	static Path publish(LocalReleasePlan plan, Path snapshot, Path log, BooleanSupplier canceled) throws IOException {
		Path product = snapshot.resolve("gama.product/target/products/gama.ui.application.product")
				.resolve(plan.target().directory());
		Path executable = product.resolve(plan.target().mac() ? "Gama.app/Contents/MacOS/Gama"
				: plan.target().windows() ? "Gama.exe" : "Gama");
		if (!Files.isRegularFile(executable)) throw new IOException("The native product was not produced: " + executable);
		Path staging = Files.createTempDirectory(plan.destination(), ".gama-release-");
		Throwable failure = null;
		try {
			copyTree(product, staging, false, canceled);
			// Cocoa loads the JVM as a bundle: copying only Contents/Home breaks the native launcher.
			Path runtime = staging.resolve(plan.target().mac() ? "Gama.app/Contents/jdk" : "jdk");
			Path runtimeSource = plan.target().mac() ? plan.jdk().getParent().getParent() : plan.jdk();
			copyTree(runtimeSource, runtime, false, canceled);
			if (plan.target().mac()) {
				Files.createSymbolicLink(staging.resolve("Gama.app/Contents/MacOS/jdk"), Path.of("../jdk"));
			}
			Path ini = staging.resolve(plan.target().mac() ? "Gama.app/Contents/Eclipse/Gama.ini" : "Gama.ini");
			configureIni(ini, plan.target());
			if (!plan.target().windows()) {
				Path launcher = staging.resolve(product.relativize(executable));
				if (!launcher.toFile().setExecutable(true, false)) throw new IOException("Cannot make the GAMA launcher executable.");
				Path headless = staging.resolve(plan.target().mac() ? "Gama.app/Contents/headless/gama-headless.sh"
						: "headless/gama-headless.sh");
				if (Files.exists(headless) && !headless.toFile().setExecutable(true, false)) {
					throw new IOException("Cannot make the headless launcher executable.");
				}
			}
			Files.copy(log, staging.resolve(plan.target().mac() ? "Gama.app/Contents/build.log" : "build.log"));
			checkCanceled(canceled);
			Path destination = plan.releasePath();
			Path backup = null;
			if (Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
				if (!plan.replaceExisting()) {
					throw new IOException("A release already exists at " + destination
							+ ". Choose another destination or confirm that it can be replaced.");
				}
				backup = destination.resolveSibling("." + destination.getFileName() + ".backup-" + UUID.randomUUID());
				Files.move(destination, backup);
			}
			try {
				Files.move(plan.target().mac() ? staging.resolve("Gama.app") : staging, destination);
			} catch (IOException | RuntimeException e) {
				if (backup != null && !Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
					try {
						Files.move(backup, destination);
					} catch (IOException restoreFailure) {
						e.addSuppressed(new IOException("The previous release could not be restored from " + backup,
								restoreFailure));
					}
				}
				throw e;
			}
			if (backup != null) {
				try {
					deleteTree(backup);
				} catch (IOException e) {
					throw new IOException("The new release was saved, but the replaced release could not be erased at "
							+ backup, e);
				}
			}
			return destination;
		} catch (IOException | RuntimeException | Error e) {
			failure = e;
			throw e;
		} finally {
			cleanup(staging, failure, message -> {});
		}
	}

	static void configureIni(Path ini, LocalReleasePlan.Target target) throws IOException {
		List<String> lines = new ArrayList<>(Files.readAllLines(ini));
		int vmargs = lines.indexOf("-vmargs");
		if (vmargs < 0) throw new IOException("The GAMA launcher configuration has no -vmargs: " + ini);
		for (int i = 0; i < vmargs; i++) {
			if (lines.get(i).equals("-vm")) {
				if (i + 1 >= vmargs) throw new IOException("Invalid -vm in " + ini);
				lines.remove(i);
				lines.remove(i);
				vmargs -= 2;
				i--;
			}
		}
		lines.addAll(0, List.of("-vm", target.mac() ? "./jdk/Contents/Home/bin/java"
				: target.windows() ? "./jdk/bin/javaw.exe" : "./jdk/bin/java"));
		Files.write(ini, lines);
	}

	static void copyTree(Path source, Path target, boolean sourcesOnly, BooleanSupplier canceled) throws IOException {
		Path realSource = source.toRealPath();
		if (target.toAbsolutePath().normalize().startsWith(realSource)) {
			throw new IOException("Cannot copy a directory into itself: " + target);
		}
		Files.walkFileTree(realSource, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE,
				new SimpleFileVisitor<>() {
					@Override public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
						checkCanceled(canceled);
						if (directory.equals(realSource)) {
							Files.createDirectories(target);
							return FileVisitResult.CONTINUE;
						}
						String name = directory.getFileName().toString();
						if (isOsMetadataDirectory(name) || sourcesOnly && GENERATED.contains(name)) {
							return FileVisitResult.SKIP_SUBTREE;
						}
						Path destination = target.resolve(realSource.relativize(directory));
						try {
							Files.createDirectory(destination);
						} catch (FileAlreadyExistsException e) {
							throw copyCollision(directory, destination, e);
						}
						return FileVisitResult.CONTINUE;
					}

					@Override public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
						checkCanceled(canceled);
						String name = file.getFileName().toString();
						if (isOsMetadataFile(name) || sourcesOnly && GENERATED.contains(name)) return FileVisitResult.CONTINUE;
						// Dereference links so the snapshot and bundled JDK never depend on the original installation.
						Path destination = target.resolve(realSource.relativize(file));
						try {
							Files.copy(file, destination, StandardCopyOption.COPY_ATTRIBUTES);
						} catch (FileAlreadyExistsException e) {
							throw copyCollision(file, destination, e);
						}
						return FileVisitResult.CONTINUE;
					}

					@Override public FileVisitResult visitFileFailed(Path file, IOException error) throws IOException {
						checkCanceled(canceled);
						if (!file.equals(realSource)) {
							String name = file.getFileName().toString();
							if (isOsMetadataFile(name) || isOsMetadataDirectory(name)) {
								return FileVisitResult.CONTINUE;
							}
						}
						throw error;
					}
				});
	}

	static boolean isOsMetadataFile(String name) {
		return name.startsWith("._") || OS_METADATA_FILES.contains(name.toLowerCase(Locale.ROOT));
	}

	static boolean isOsMetadataDirectory(String name) {
		return OS_METADATA_DIRECTORIES.contains(name.toLowerCase(Locale.ROOT));
	}

	private static IOException copyCollision(Path source, Path destination, FileAlreadyExistsException cause) {
		return new IOException("Cannot copy " + source + ": destination already exists at " + destination
				+ ". Check for conflicting names in the release inputs.", cause);
	}

	static void deleteTree(Path directory) throws IOException {
		for (int attempt = 0; ; attempt++) {
			try {
				deleteTreeOnce(directory);
				return;
			} catch (DirectoryNotEmptyException e) {
				if (attempt >= 3) throw e;
			}
		}
	}

	private static void cleanup(Path directory, Throwable failure, Consumer<String> output) {
		try {
			deleteTree(directory);
		} catch (IOException e) {
			if (failure != null) failure.addSuppressed(e);
			String message = "Could not remove temporary release build files at " + directory
					+ ". You can remove this temporary directory after the build has finished.";
			output.accept("\nWarning: " + message + "\n");
			StatusManager.getManager().handle(
					new Status(IStatus.WARNING, GamaDevToolsActivator.PLUGIN_ID, message, e), StatusManager.LOG);
		}
	}

	private static void deleteTreeOnce(Path directory) throws IOException {
		if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) return;
		Files.walkFileTree(directory, new SimpleFileVisitor<>() {
			@Override public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				Files.deleteIfExists(file);
				return FileVisitResult.CONTINUE;
			}
			@Override public FileVisitResult visitFileFailed(Path file, IOException error) throws IOException {
				if (!(error instanceof NoSuchFileException)) throw error;
				return FileVisitResult.CONTINUE;
			}
			@Override public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
				if (error != null && !(error instanceof NoSuchFileException)) throw error;
				Files.deleteIfExists(dir);
				return FileVisitResult.CONTINUE;
			}
		});
	}

	static void checkCanceled(BooleanSupplier canceled) {
		if (canceled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
			throw new CancellationException("Local release build canceled.");
		}
	}
}
