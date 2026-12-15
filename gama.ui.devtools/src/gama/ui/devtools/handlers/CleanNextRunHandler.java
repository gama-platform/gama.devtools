/*******************************************************************************************************
 *
 * CleanNextRunHandler.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and simulation
 * platform (v.2025-03).
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.ui.handlers.HandlerUtil;
import org.osgi.service.prefs.BackingStoreException;
import org.osgi.service.prefs.Preferences;

import gama.ui.devtools.GamaDevToolsActivator;
import gama.ui.devtools.launch.GamaLaunchDialog;
import gama.ui.devtools.launch.GamaLaunches;

/**
 * Handler for "Clean next run..." command. Sets a flag to launch GAMA with a fresh workspace
 * to clear stale preferences. The flag is stored in workspace preferences and cleared after use.
 */
public final class CleanNextRunHandler extends AbstractHandler {

	@Override
	public Object execute(final ExecutionEvent event) {
		var shell = HandlerUtil.getActiveWorkbenchWindow(event).getShell();
		
		// Store the flag in workspace preferences
		Preferences prefs = InstanceScope.INSTANCE.getNode(GamaDevToolsActivator.PLUGIN_ID);
		prefs.putBoolean("cleanNextRun", true);
		
		try {
			prefs.flush();
		} catch (BackingStoreException e) {
			// Log the error but continue - the flag will be checked on next launch
			gama.ui.devtools.util.ResourceUtils.log(e);
		}
		
		// Open the launch configuration dialog so user can configure and launch
		new GamaLaunchDialog(shell, GamaLaunches.Flavor.GUI).open();
		
		return null;
	}
}
