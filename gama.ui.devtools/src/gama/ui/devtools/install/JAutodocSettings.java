/*******************************************************************************************************
 *
 * JAutodocSettings.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and
 * simulation platform.
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.install;

import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;

import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.ui.IStartup;
import org.osgi.service.prefs.BackingStoreException;

import gama.ui.devtools.GamaDevToolsActivator;
import gama.ui.devtools.preferences.JavaHeaderSettings;

/**
 * Configures JAutodoc (required by the devtools feature) with the bundled GAMA settings. JAutodoc's preferences
 * are written directly in its instance-scope node, so this class does not depend on JAutodoc's code.
 */
public final class JAutodocSettings implements IStartup {

	public static final String FILE = "JAutodoc Preferences for Gama.epf";
	private static final String NODE = "net.sf.jautodoc";
	private static final String PROPERTIES = "properties";
	private static final String VERSION_PROPERTY = "gama_version";
	/** Values last written by devtools, to tell settings still managed by devtools from the user's own. */
	private static final String APPLIED_NODE = "jautodoc";

	/**
	 * Brings the workspace in line with the bundled settings, keeping the ones the user has customized. Running it at
	 * each startup lets workspaces receive later changes of the bundled file.
	 */
	@Override
	public void earlyStartup() {
		if (Platform.getBundle(NODE) == null) return;
		try {
			apply(false);
		} catch (Exception e) {
			var plugin = GamaDevToolsActivator.getInstance();
			if (plugin != null) plugin.getLog().error("Cannot apply the GAMA settings to JAutodoc", e);
		}
	}

	/**
	 * Applies the bundled settings. With {@code overwrite}, they replace the user's values. Otherwise, a key is only
	 * updated while it is at JAutodoc's default or still holds the value devtools last wrote. In both cases, keys
	 * devtools wrote that the bundled file no longer contains are reset to JAutodoc's defaults if unchanged.
	 */
	public static void apply(final boolean overwrite) throws Exception {
		var service = Platform.getPreferencesService();
		var node = InstanceScope.INSTANCE.getNode(NODE);
		var applied = InstanceScope.INSTANCE.getNode(GamaDevToolsActivator.PLUGIN_ID).node(APPLIED_NODE);
		boolean changed = false;
		try (InputStream input = WorkspaceSetup.resource(FILE)) {
			var bundled = service.readPreferences(input);
			String path = InstanceScope.SCOPE + "/" + NODE;
			if (!bundled.nodeExists(path)) throw new java.io.IOException("No JAutodoc settings in " + FILE);
			var source = bundled.node(path);
			var keys = new HashSet<>(Arrays.asList(source.keys()));
			for (String key : keys) {
				String value = source.get(key, "");
				String current = node.get(key, null);
				if (value.equals(current)) {
					if (!value.equals(applied.get(key, null))) applied.put(key, value);
					continue;
				}
				if (overwrite || current == null || current.equals(applied.get(key, null))) {
					node.put(key, value);
					applied.put(key, value);
					changed = true;
				}
			}
			for (String key : applied.keys()) {
				if (keys.contains(key)) continue;
				if (applied.get(key, "").equals(node.get(key, null))) {
					node.remove(key);
					changed = true;
				}
				applied.remove(key);
			}
		}
		if (overwrite || node.get(PROPERTIES + "." + VERSION_PROPERTY, null) == null) {
			putVersion(node, JavaHeaderSettings.version());
			changed = true;
		}
		if (changed) node.flush();
		applied.flush();
	}

	/** Keeps the {@code ${gama_version}} header variable in line with the version used for GAMA headers. */
	public static void setGamaVersion(final String version) {
		var node = InstanceScope.INSTANCE.getNode(NODE);
		putVersion(node, version);
		try {
			node.flush();
		} catch (BackingStoreException e) {
			var plugin = GamaDevToolsActivator.getInstance();
			if (plugin != null) plugin.getLog().error("Cannot save the GAMA version in JAutodoc's settings", e);
		}
	}

	private static void putVersion(final org.eclipse.core.runtime.preferences.IEclipsePreferences node,
			final String version) {
		// JAutodoc lists its template properties as "a,b," and stores each value under "properties.<name>".
		String names = node.get(PROPERTIES, "");
		if (Arrays.stream(names.split(",")).noneMatch(VERSION_PROPERTY::equals)) {
			node.put(PROPERTIES, names + (names.isEmpty() || names.endsWith(",") ? "" : ",") + VERSION_PROPERTY + ",");
		}
		node.put(PROPERTIES + "." + VERSION_PROPERTY, version);
	}
}
