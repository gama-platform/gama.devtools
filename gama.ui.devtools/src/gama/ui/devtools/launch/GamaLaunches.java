/*******************************************************************************************************
 *
 * GamaLaunches.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and simulation
 * platform (v.2025-03).
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.launch;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.debug.core.DebugPlugin;
import org.osgi.service.prefs.Preferences;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchConfigurationWorkingCopy;
import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;
import org.eclipse.jdt.launching.IVMInstall;
import org.eclipse.jdt.launching.IVMInstall2;
import org.eclipse.jdt.launching.JavaRuntime;
import org.eclipse.pde.core.plugin.PluginRegistry;
import org.eclipse.pde.launching.IPDELauncherConstants;
import org.eclipse.pde.launching.PDESourcePathProvider;

import gama.ui.devtools.GamaDevToolsActivator;
import gama.ui.devtools.util.GamaProjects;
import gama.ui.devtools.util.ResourceUtils;

/** Creates defaults once, and keeps explicit mappings to user-selected configurations. */
public final class GamaLaunches {

	public enum Flavor {
		GUI("GUI", "gama.product", "gama.ui.application"),
		HEADLESS("Headless", "gama.headless.product", "gama.headless"),
		TESTS("Tests", "gama.headless.product", "gama.headless");

		public final String label;
		final String productFile;
		final String bundle;

		Flavor(final String label, final String productFile, final String bundle) {
			this.label = label;
			this.productFile = productFile;
			this.bundle = bundle;
		}
	}

	private static final String GENERATED = GamaDevToolsActivator.PLUGIN_ID + ".generatedFlavor";

	private GamaLaunches() {}

	/** The product of a flavor, with the workspace features it reaches and the plug-ins they list for this platform. */
	private record ProductContents(ProductLaunchSpec spec, Set<String> features, Set<String> missingFeatures,
			Set<String> plugins) {}

	private static ProductContents productContents(final Flavor flavor) throws CoreException {
		var root = GamaProjects.root();
		IFile product = root.getProject("gama.product").getFile(flavor.productFile);
		if (!product.isAccessible()) return null;
		try (var input = product.getContents()) {
			var spec = ProductLaunchSpec.read(input, Platform.getOS());
			List<String> features = new ArrayList<>(spec.features());
			Set<String> visited = new LinkedHashSet<>();
			Set<String> missingFeatures = new LinkedHashSet<>();
			Set<String> plugins = new LinkedHashSet<>();
			for (int i = 0; i < features.size(); i++) {
				String feature = features.get(i);
				if (!visited.add(feature)) continue;
				IFile file = root.getProject(feature).getFile("feature.xml");
				if (!file.isAccessible()) {
					missingFeatures.add(feature);
					continue;
				}
				var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
				factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
				factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
				factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
				try (var featureInput = file.getContents()) {
					var document = factory.newDocumentBuilder().parse(featureInput);
					for (String tag : List.of("plugin", "includes")) {
						var entries = document.getElementsByTagName(tag);
						for (int j = 0; j < entries.getLength(); j++) {
							var entry = (org.w3c.dom.Element) entries.item(j);
							String id = entry.getAttribute("id");
							if (id.isBlank() || !matchesPlatform(entry)) continue;
							if (tag.equals("includes")) features.add(id);
							else plugins.add(id);
						}
					}
				}
			}
			return new ProductContents(spec, visited, missingFeatures, plugins);
		} catch (java.io.IOException | javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException
				| IllegalArgumentException e) {
			throw new CoreException(ResourceUtils.error("Cannot inspect GAMA product requirements.", e));
		}
	}

	private static boolean matchesPlatform(final org.w3c.dom.Element entry) {
		return matches(entry.getAttribute("os"), Platform.getOS()) && matches(entry.getAttribute("ws"), Platform.getWS())
				&& matches(entry.getAttribute("arch"), Platform.getOSArch());
	}

	private static boolean matches(final String filter, final String value) {
		if (filter.isBlank()) return true;
		for (String candidate : filter.split(",")) { if (candidate.strip().equals(value)) return true; }
		return false;
	}

	private static boolean isGamaId(final String id) {
		return id.startsWith("gama.") || id.startsWith("gaml.");
	}

	public static Set<String> missingProjects(final Flavor flavor) throws CoreException {
		Set<String> missing = new LinkedHashSet<>();
		var contents = productContents(flavor);
		if (contents == null) {
			missing.add("gama.product");
			return missing;
		}
		for (String feature : contents.missingFeatures()) {
			if (contents.spec().features().contains(feature) || isGamaId(feature)) missing.add(feature);
		}
		for (String id : contents.plugins()) {
			if (!isGamaId(id)) continue;
			var model = PluginRegistry.findModel(id);
			if (model == null || model.getUnderlyingResource() == null
					|| !model.getUnderlyingResource().getProject().isOpen()) missing.add(id);
		}
		for (String id : List.of(flavor.bundle, "gama.core", "gama.api")) {
			var model = PluginRegistry.findModel(id);
			if (model == null || model.getUnderlyingResource() == null
					|| !model.getUnderlyingResource().getProject().isOpen()) missing.add(id);
		}
		return missing;
	}

	public static List<ILaunchConfiguration> configurations() throws CoreException {
		var manager = DebugPlugin.getDefault().getLaunchManager();
		return List.of(manager.getLaunchConfigurations(manager.getLaunchConfigurationType(
				IPDELauncherConstants.ECLIPSE_APPLICATION_LAUNCH_CONFIGURATION_TYPE)));
	}

	/** Uses the launched identity, not a configuration's name, generated tag, or user mapping. */
	public static boolean isGui(final ILaunchConfiguration config) throws CoreException {
		if (config == null || !IPDELauncherConstants.ECLIPSE_APPLICATION_LAUNCH_CONFIGURATION_TYPE
				.equals(config.getType().getIdentifier())) return false;
		String product = config.getAttribute(IPDELauncherConstants.USE_PRODUCT, false)
				? config.getAttribute(IPDELauncherConstants.PRODUCT, "") : "";
		String application = product.isEmpty() ? config.getAttribute(IPDELauncherConstants.APPLICATION, "") : null;
		String[] args = DebugPlugin.parseArguments(
				config.getAttribute(IJavaLaunchConfigurationConstants.ATTR_PROGRAM_ARGUMENTS, ""));
		for (int i = 0; i < args.length; i++) {
			if ("-vmargs".equals(args[i])) break;
			if ("-application".equals(args[i]) || "-product".equals(args[i])) {
				String option = args[i];
				if (++i == args.length || args[i].startsWith("-")) return false;
				if ("-application".equals(option)) application = args[i];
				else product = args[i];
			}
		}
		if (application != null) return isGuiApplication(application);
		return "gama.ui.application.product".equals(product);
	}

	private static boolean isGuiApplication(final String application) {
		return "gama.ui.application.GamaApplication".equals(application)
				|| "gama.export.DocumentApplication".equals(application);
	}

	public static ILaunchConfiguration mapped(final Flavor flavor) throws CoreException {
		String memento = GamaDevToolsActivator.getInstance().getPreferenceStore().getString("launch." + flavor.name());
		if (!memento.isEmpty()) {
			ILaunchConfiguration config = DebugPlugin.getDefault().getLaunchManager().getLaunchConfiguration(memento);
			if (config.exists()) { return config; }
		}
		for (ILaunchConfiguration config : configurations()) {
			if (flavor.name().equals(config.getAttribute(GENERATED, ""))) { return config; }
		}
		return null;
	}

	public static void map(final Flavor flavor, final ILaunchConfiguration config) throws CoreException {
		GamaDevToolsActivator.getInstance().getPreferenceStore().setValue("launch." + flavor.name(), config.getMemento());
	}

	public static void validateFeatureInclusion() throws CoreException {
		ILaunchConfiguration config = mapped(Flavor.GUI);
		if (config != null && !config.getAttribute(IPDELauncherConstants.USE_CUSTOM_FEATURES, false)) {
			throw error("The mapped GUI launch uses a plug-in selection. Restore a feature-based GUI configuration "
					+ "under GAMA > Run GAMA > Configure... before including source features.");
		}
	}

	public static void includeFeatures(final Set<String> features) throws CoreException {
		validateFeatureInclusion();
		ILaunchConfiguration config = mapped(Flavor.GUI);
		if (config == null) return;
		var copy = config.getWorkingCopy();
		Set<String> selected = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.SELECTED_FEATURES, Set.<String>of()));
		Set<String> roots = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.ROOT_FEATURES, Set.<String>of()));
		for (String feature : features) selected.add(feature + ":" + IPDELauncherConstants.LOCATION_DEFAULT);
		roots.addAll(features);
		copy.setAttribute(IPDELauncherConstants.SELECTED_FEATURES, selected);
		copy.setAttribute(IPDELauncherConstants.ROOT_FEATURES, roots);
		copy.setAttribute(IPDELauncherConstants.AUTOMATIC_INCLUDE_REQUIREMENTS, true);
		copy.doSave();
	}

	public static List<IVMInstall> jdks() {
		List<IVMInstall> result = new ArrayList<>();
		for (var type : JavaRuntime.getVMInstallTypes()) {
			for (IVMInstall vm : type.getVMInstalls()) {
				if (isJdk25(vm)) { result.add(vm); }
			}
		}
		return result;
	}

	private static boolean isJdk25(final IVMInstall vm) {
		if (!(vm instanceof IVMInstall2 versioned)) { return false; }
		String version = versioned.getJavaVersion();
		return version != null && version.matches("25(?:[.+\\-].*)?")
				&& (new java.io.File(vm.getInstallLocation(), "bin/javac").isFile()
						|| new java.io.File(vm.getInstallLocation(), "bin/javac.exe").isFile());
	}

	public static ILaunchConfiguration create(final Flavor flavor, final IVMInstall vm) throws CoreException {
		if (!isJdk25(vm)) { throw error("Choose a JDK 25 under Preferences > Java > Installed JREs."); }
		IFile file = GamaProjects.root().getFile(IPath.fromPortableString("/gama.product/" + flavor.productFile));
		if (!file.isAccessible()) { throw error("Import and open gama.product, including " + flavor.productFile + "."); }
		ProductLaunchSpec spec;
		try (InputStream input = file.getContents()) {
			spec = ProductLaunchSpec.read(input, Platform.getOS());
		} catch (CoreException e) {
			throw e;
		} catch (java.io.IOException | javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException
				| IllegalArgumentException e) {
			throw new CoreException(ResourceUtils.error("Cannot read " + file.getFullPath(), e));
		}
		requireBundle(flavor.bundle);
		requireBundle("gama.core");
		requireBundle("gama.api");
		for (String id : spec.features()) {
			if (!GamaProjects.root().getProject(id).getFile("feature.xml").isAccessible()) {
				throw error("Import and open the feature project " + id + ", required by " + file.getName() + ".");
			}
		}
		var manager = DebugPlugin.getDefault().getLaunchManager();
		var type = manager.getLaunchConfigurationType(IPDELauncherConstants.ECLIPSE_APPLICATION_LAUNCH_CONFIGURATION_TYPE);
		// Restoring defaults creates a fresh configuration and leaves the old one available.
		ILaunchConfigurationWorkingCopy copy = type.newInstance(null,
				manager.generateLaunchConfigurationName("GAMA - " + flavor.label));
		copy.setAttribute(GENERATED, flavor.name());
		copy.setAttribute(IPDELauncherConstants.USE_PRODUCT, true);
		copy.setAttribute(IPDELauncherConstants.PRODUCT, spec.product());
		copy.setAttribute(IPDELauncherConstants.APPLICATION, spec.application());
		copy.setAttribute(IPDELauncherConstants.PRODUCT_FILE, file.getFullPath().toPortableString());
		copy.setAttribute(IPDELauncherConstants.USE_DEFAULT, false);
		copy.setAttribute(IPDELauncherConstants.AUTOMATIC_ADD, false);
		copy.setAttribute(IPDELauncherConstants.USE_CUSTOM_FEATURES, true);
		Set<String> features = new LinkedHashSet<>();
		for (String id : spec.features()) { features.add(id + ":" + IPDELauncherConstants.LOCATION_DEFAULT); }
		copy.setAttribute(IPDELauncherConstants.SELECTED_FEATURES, features);
		copy.setAttribute(IPDELauncherConstants.ROOT_FEATURES, new LinkedHashSet<>(spec.features()));
		copy.setAttribute(IPDELauncherConstants.AUTOMATIC_INCLUDE_REQUIREMENTS, true);
		copy.setAttribute(IPDELauncherConstants.AUTOMATIC_VALIDATE, true);
		copy.setAttribute(IPDELauncherConstants.INCLUDE_OPTIONAL, false);
		Set<String> startups = new LinkedHashSet<>();
		for (var startup : spec.startups()) {
			var model = PluginRegistry.findModel(startup.id());
			if (model == null) {
				throw error("The product startup bundle " + startup.id()
						+ " is unavailable. Import its project or resolve the GAMA target platform.");
			}
			startups.add(startupEntry(startup, model.getPluginBase().getVersion()));
		}
		copy.setAttribute(IPDELauncherConstants.ADDITIONAL_PLUGINS, startups);
		
		// Check if we should use a clean workspace (to clear stale preferences)
		String runtime;
		boolean cleanLaunch = false;
		try {
			Preferences cleanPrefs = InstanceScope.INSTANCE.getNode(GamaDevToolsActivator.PLUGIN_ID);
			cleanLaunch = cleanPrefs.getBoolean("cleanNextRun", false);
			if (cleanLaunch) {
				// Use a unique temporary workspace with timestamp to ensure freshness
				long timestamp = System.currentTimeMillis();
				runtime = "${workspace_loc}/../gama-clean-" + timestamp;
				// Clear the flag after reading it
				cleanPrefs.putBoolean("cleanNextRun", false);
				cleanPrefs.flush();
			} else {
				runtime = "${workspace_loc}/../gama-runtime-" + flavor.name().toLowerCase(java.util.Locale.ROOT);
			}
		} catch (Exception e) {
			// If there's an error reading preferences, fall back to normal runtime
			runtime = "${workspace_loc}/../gama-runtime-" + flavor.name().toLowerCase(java.util.Locale.ROOT);
		}
		
		copy.setAttribute(IPDELauncherConstants.LOCATION, runtime);
		copy.setAttribute(IPDELauncherConstants.DOCLEAR, cleanLaunch);
		copy.setAttribute(IPDELauncherConstants.ASKCLEAR, false);
		copy.setAttribute(IPDELauncherConstants.CONFIG_USE_DEFAULT_AREA, true);
		copy.setAttribute(IPDELauncherConstants.CONFIG_GENERATE_DEFAULT, true);
		copy.setAttribute(IPDELauncherConstants.CONFIG_CLEAR_AREA, true);
		if (flavor != Flavor.GUI) {
			copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_WORKING_DIRECTORY, runtime);
		}
		copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_JRE_CONTAINER_PATH,
				JavaRuntime.newJREContainerPath(vm).toPortableString());
		copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_SOURCE_PATH_PROVIDER, PDESourcePathProvider.ID);
		String vmArguments = spec.vmArguments();
		for (var property : spec.properties().entrySet()) {
			vmArguments += "\n" + DebugPlugin.renderArguments(
					new String[] { "-D" + property.getKey() + "=" + property.getValue() }, null);
		}
		copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, vmArguments);
		List<String> args = new ArrayList<>(Arrays.asList(DebugPlugin.parseArguments(spec.programArguments())));
		if (flavor != Flavor.GUI) {
			for (int i = 0; i < args.size();) {
				if (args.get(i).equals("-data")) {
					args.remove(i);
					if (i < args.size()) { args.remove(i); }
				} else { i++; }
			}
		}
		String program = DebugPlugin.renderArguments(args.toArray(String[]::new), null);
		program += " -consoleLog";
		if (flavor != Flavor.GUI) { program += " -nosplash"; }
		if (flavor == Flavor.TESTS) { program += " -test"; }
		copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_PROGRAM_ARGUMENTS, program);
		copy.setMappedResources(new org.eclipse.core.resources.IResource[] { file });
		ILaunchConfiguration config = copy.doSave();
		map(flavor, config);
		return config;
	}

	/**
	 * Adds to a feature- or plug-in-based configuration what the flavor's product requires and it lacks: product
	 * features, the plug-ins they list for this platform, and the product's startup bundles. Configurations launching
	 * all plug-ins are left unchanged. Returns the saved configuration and logs what was added.
	 */
	public static ILaunchConfiguration ensureProductContents(final ILaunchConfiguration config, final Flavor flavor)
			throws CoreException {
		if (config.getAttribute(IPDELauncherConstants.USE_DEFAULT, true)) return config;
		var contents = productContents(flavor);
		if (contents == null) return config;
		var copy = config.getWorkingCopy();
		List<String> added = new ArrayList<>();
		if (config.getAttribute(IPDELauncherConstants.USE_CUSTOM_FEATURES, false)) {
			Set<String> selected = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.SELECTED_FEATURES, Set.<String>of()));
			Set<String> roots = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.ROOT_FEATURES, Set.<String>of()));
			Set<String> present = new LinkedHashSet<>();
			for (String entry : selected) present.add(entry.substring(0, entry.indexOf(':') < 0 ? entry.length() : entry.indexOf(':')));
			for (String feature : contents.spec().features()) {
				if (present.contains(feature)) continue;
				selected.add(feature + ":" + IPDELauncherConstants.LOCATION_DEFAULT);
				roots.add(feature);
				added.add(feature);
			}
			copy.setAttribute(IPDELauncherConstants.SELECTED_FEATURES, selected);
			copy.setAttribute(IPDELauncherConstants.ROOT_FEATURES, roots);
			Set<String> additional = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.ADDITIONAL_PLUGINS, Set.<String>of()));
			Set<String> additionalIds = new LinkedHashSet<>();
			for (String entry : additional) additionalIds.add(entry.split(":", 2)[0]);
			for (var startup : contents.spec().startups()) {
				if (additionalIds.contains(startup.id())) continue;
				var model = PluginRegistry.findModel(startup.id());
				if (model == null) continue;
				additional.add(startupEntry(startup, model.getPluginBase().getVersion()));
				added.add(startup.id());
			}
			copy.setAttribute(IPDELauncherConstants.ADDITIONAL_PLUGINS, additional);
		} else {
			boolean automaticAdd = config.getAttribute(IPDELauncherConstants.AUTOMATIC_ADD, true);
			Set<String> workspace = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.SELECTED_WORKSPACE_BUNDLES, Set.<String>of()));
			Set<String> deselected = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.DESELECTED_WORKSPACE_BUNDLES, Set.<String>of()));
			Set<String> target = new LinkedHashSet<>(config.getAttribute(IPDELauncherConstants.SELECTED_TARGET_BUNDLES, Set.<String>of()));
			Set<String> present = new LinkedHashSet<>();
			for (String entry : target) present.add(bundleId(entry));
			for (String entry : workspace) present.add(bundleId(entry));
			Set<String> excluded = new LinkedHashSet<>();
			for (String entry : deselected) excluded.add(bundleId(entry));
			Map<String, String> startLevels = new LinkedHashMap<>();
			for (var startup : contents.spec().startups()) {
				startLevels.put(startup.id(), (startup.level().isBlank() || startup.level().equals("0") ? "default"
						: startup.level()) + ":" + startup.autoStart());
			}
			Set<String> required = new LinkedHashSet<>(contents.plugins());
			required.addAll(startLevels.keySet());
			for (String id : required) {
				var model = PluginRegistry.findModel(id);
				if (model == null) continue;
				boolean inWorkspace = model.getUnderlyingResource() != null;
				if (inWorkspace && automaticAdd ? !excluded.contains(id) : present.contains(id)) continue;
				String level = startLevels.getOrDefault(id, "default:default");
				if (inWorkspace) {
					deselected.removeIf(entry -> bundleId(entry).equals(id));
					if (!automaticAdd) workspace.add(id + "@" + level);
				} else {
					target.add(id + "*" + model.getPluginBase().getVersion() + "@" + level);
				}
				added.add(id);
			}
			copy.setAttribute(IPDELauncherConstants.SELECTED_WORKSPACE_BUNDLES, workspace);
			copy.setAttribute(IPDELauncherConstants.DESELECTED_WORKSPACE_BUNDLES, deselected);
			copy.setAttribute(IPDELauncherConstants.SELECTED_TARGET_BUNDLES, target);
			if (!added.isEmpty()) copy.setAttribute(IPDELauncherConstants.AUTOMATIC_INCLUDE_REQUIREMENTS, true);
		}
		if (added.isEmpty()) return config;
		ILaunchConfiguration saved = copy.doSave();
		GamaDevToolsActivator.getInstance().getLog().log(new org.eclipse.core.runtime.Status(
				org.eclipse.core.runtime.IStatus.INFO, GamaDevToolsActivator.PLUGIN_ID,
				"Added to launch configuration '" + saved.getName() + "', as required by " + flavor.productFile
						+ ": " + String.join(", ", added)));
		return saved;
	}

	private static String bundleId(final String entry) {
		int end = entry.length();
		for (char c : new char[] { '*', '@' }) {
			int index = entry.indexOf(c);
			if (index >= 0 && index < end) end = index;
		}
		return entry.substring(0, end);
	}

	private static String startupEntry(final ProductLaunchSpec.Startup startup, final String version) {
		return String.join(":", startup.id(), version, "default", "true",
				startup.level().isBlank() || startup.level().equals("0") ? "default" : startup.level(),
				Boolean.toString(startup.autoStart()));
	}

	public static void validate(final ILaunchConfiguration config, final Flavor flavor) throws CoreException {
		requireBundle(flavor.bundle);
		requireBundle("gama.core");
		IVMInstall vm = JavaRuntime.computeVMInstall(config);
		if (vm == null || !isJdk25(vm)) {
			throw error("The launch must use a JDK 25 (the products enable Java preview features). "
					+ "Edit its JRE tab in GAMA > Run... > Configure...");
		}
	}

	private static void requireBundle(final String id) throws CoreException {
		var model = PluginRegistry.findModel(id);
		if (model == null || model.getUnderlyingResource() == null
				|| !model.getUnderlyingResource().getProject().isOpen()) {
			throw error("Import and open the workspace plugin " + id + ", and resolve the GAMA target platform.");
		}
	}

	private static CoreException error(final String message) {
		return new CoreException(ResourceUtils.error(message, null));
	}
}
