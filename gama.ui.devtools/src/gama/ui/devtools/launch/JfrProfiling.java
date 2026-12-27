/*******************************************************************************************************
 *
 * JfrProfiling.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and simulation platform
 * (v.2025-03).
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.launch;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;

import gama.ui.devtools.GamaDevToolsActivator;
import gama.ui.devtools.launch.GamaLaunches.Flavor;
import gama.ui.devtools.util.ResourceUtils;

/**
 * Shared JFR recording support. Owns the preference keys and the argument building used by {@link JfrProfilingDialog},
 * and the one-shot profiling flow used by the Run... &gt; Profile GUI / Profile Headless commands: apply the configured
 * settings to a launch configuration, launch it, then remove them again and open the recording folder in the operating
 * system.
 */
public final class JfrProfiling {

	/** The JVM flag managed by the profiling features. */
	public static final String FLAG = "-XX:StartFlightRecording";

	/** The workspace folder that receives the recordings. */
	public static final String FOLDER_NAME = "GAMA Profiling";

	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	/** Preference keys remembering the last dialog settings across openings. */
	public static final String PREF_DURATION = "jfr.duration";
	public static final String PREF_DELAY = "jfr.delay";
	public static final String PREF_MAXSIZE = "jfr.maxsize";
	public static final String PREF_DUMP_ON_EXIT = "jfr.dumpOnExit";

	private JfrProfiling() {}

	public static org.osgi.service.prefs.Preferences prefs() {
		return org.eclipse.core.runtime.preferences.InstanceScope.INSTANCE.getNode(GamaDevToolsActivator.PLUGIN_ID);
	}

	/**
	 * Rebuilds the VM argument from the option values, using the JDK's profile settings repository; a null or blank
	 * filename is omitted.
	 */
	public static String buildArgument(final String duration, final String delay, final String maxsize,
			final String filename, final boolean dumpOnExit) {
		List<String> options = new ArrayList<>();
		options.add("settings=profile");
		add(options, "delay", delay);
		add(options, "duration", duration);
		add(options, "maxsize", maxsize);
		add(options, "filename", filename);
		if (dumpOnExit) { options.add("dumponexit=true"); }
		return FLAG + "=" + String.join(",", options);
	}

	private static void add(final List<String> options, final String name, final String value) {
		if (value != null && !value.strip().isEmpty()) { options.add(name + "=" + value.strip()); }
	}

	/** The workspace project that receives the recordings, created and opened when missing. */
	public static IProject profilingFolder() throws CoreException {
		IWorkspace workspace = ResourcesPlugin.getWorkspace();
		IProject project = workspace.getRoot().getProject(FOLDER_NAME);
		if (!project.exists()) {
			IProjectDescription description = workspace.newProjectDescription(FOLDER_NAME);
			description.setLocation(workspace.getRoot().getLocation().append(FOLDER_NAME));
			project.create(description, null);
		}
		if (!project.isOpen()) { project.open(null); }
		return project;
	}

	/** The recording file name for a flavor, e.g. GAMA-JFR-GUI-2026-12-27_16-36-25.jfr. */
	public static String recordingFileName(final Flavor flavor) {
		return "GAMA-JFR-" + flavor.name() + "-" + LocalDateTime.now().format(STAMP) + ".jfr";
	}

	/**
	 * Installs the given recording argument in a saved working copy of the configuration, with the filename option set
	 * to the given path and any recording already present replaced; the other VM arguments are preserved.
	 */
	public static ILaunchConfiguration installRecording(final ILaunchConfiguration config, final String argument,
			final String filename) throws CoreException {
		var copy = config.getWorkingCopy();
		String current = copy.getAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "");
		List<String> args = new ArrayList<>(Arrays.asList(DebugPlugin.parseArguments(current)));
		args.removeIf(arg -> arg.startsWith(FLAG));
		args.add(withFilename(argument, filename));
		copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS,
				DebugPlugin.renderArguments(args.toArray(String[]::new), null));
		return copy.doSave();
	}

	/** Sets (or replaces) the filename option of a StartFlightRecording argument. */
	private static String withFilename(final String argument, final String filename) {
		String options = argument.startsWith(FLAG) ? argument.substring(FLAG.length()) : "";
		if (options.startsWith("=")) { options = options.substring(1); }
		List<String> kept = new ArrayList<>();
		for (String option : options.split(",")) {
			if (!option.isBlank() && !option.strip().startsWith("filename=")) { kept.add(option.strip()); }
		}
		kept.add("filename=" + filename);
		return FLAG + "=" + String.join(",", kept);
	}

	/** Restores the VM arguments saved before a profiling launch. */
	public static void restoreVmArguments(final ILaunchConfiguration config, final String vmArguments)
			throws CoreException {
		var copy = config.getWorkingCopy();
		copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, vmArguments);
		copy.doSave();
	}

	/** Opens a resource's location in the operating system file browser. */
	public static void openInOs(final IResource resource) {
		try {
			String path = resource.getLocation().toOSString();
			String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
			ProcessBuilder builder;
			if (os.contains("mac") || os.contains("darwin")) {
				builder = new ProcessBuilder("open", path);
			} else if (os.contains("win")) {
				builder = new ProcessBuilder("explorer.exe", path.replace('/', '\\'));
			} else {
				builder = new ProcessBuilder("xdg-open", path);
			}
			builder.start();
		} catch (IOException e) {
			ResourceUtils.log(e);
		}
	}
}